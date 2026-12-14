package com.mounthua.ttsreader.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import com.mounthua.ttsreader.data.ChatGptAuthSession
import com.mounthua.ttsreader.data.SettingsStore
import com.mounthua.ttsreader.tts.GeminiDialogueAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Official OpenAI "Sign in with ChatGPT" (OAuth 2.0 Authorization Code + PKCE S256)
 * flow with local loopback redirect URI and automatic token refresh.
 */
class ChatGptOAuthManager(
    private val settingsStore: SettingsStore,
    private val httpClient: OkHttpClient = GeminiDialogueAnalyzer.defaultHttpClient()
) {
    private val tokenMutex = Mutex()

    @Volatile
    private var activeServerSocket: ServerSocket? = null

    fun cancelPendingSignIn() {
        runCatching { activeServerSocket?.close() }
        activeServerSocket = null
    }

    /**
     * Opens Chrome Custom Tabs for Sign in with ChatGPT, waits for the loopback callback,
     * exchanges the PKCE code for tokens, and stores the session.
     */
    suspend fun signIn(activityContext: Context): Result<ChatGptAuthSession> = withContext(Dispatchers.IO) {
        cancelPendingSignIn()

        val currentSession = settingsStore.currentChatGptSession
        val customClientId = settingsStore.current.chatGptCustomClientId.trim()
        val initialClientId = when {
            customClientId.isNotBlank() -> customClientId
            currentSession.clientId.isNotBlank() -> currentSession.clientId
            else -> DYNAMIC_CLIENT_ID
        }

        val codeVerifier = generateCodeVerifier()
        val codeChallenge = sha256Base64Url(codeVerifier)
        val state = randomUrlSafe(24)
        val nonce = randomUrlSafe(24)

        val serverSocket = try {
            ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        } catch (e: java.io.IOException) {
            return@withContext Result.failure(e)
        }
        serverSocket.soTimeout = 180_000 // 3 minutes for user login
        activeServerSocket = serverSocket

        try {
            val port = serverSocket.localPort
            val redirectUri = "http://127.0.0.1:$port/callback"

            val authUrl = buildString {
                append(AUTHORIZE_ENDPOINT)
                append("?response_type=code")
                append("&client_id=").append(encode(initialClientId))
                append("&redirect_uri=").append(encode(redirectUri))
                append("&scope=").append(encode(PLAN_USAGE_SCOPES))
                append("&resource=").append(encode(OPENAI_API_RESOURCE))
                append("&code_challenge=").append(encode(codeChallenge))
                append("&code_challenge_method=S256")
                append("&state=").append(encode(state))
                append("&nonce=").append(encode(nonce))
                append("&ext_agent_host_id=").append(encode(currentSession.hostId))
                if (initialClientId == DYNAMIC_CLIENT_ID) {
                    append("&agent_name_hint=").append(encode("MountHuaTtsReader"))
                }
            }

            withContext(Dispatchers.Main) {
                launchBrowser(activityContext, authUrl)
            }

            val callbackParams = awaitLoopbackCallback(serverSocket, state)
            val error = callbackParams["error"]
            if (!error.isNullOrBlank()) {
                val desc = callbackParams["error_description"] ?: error
                return@withContext Result.failure(IllegalStateException("ChatGPT 로그인 취소/오류: $desc"))
            }

            val code = callbackParams["code"]
                ?: return@withContext Result.failure(IllegalStateException("인증 코드가 전달되지 않았습니다."))

            val resolvedClientId = resolveClientId(initialClientId, callbackParams["client_id"])

            val session = exchangeCodeForSession(
                code = code,
                codeVerifier = codeVerifier,
                redirectUri = redirectUri,
                clientId = resolvedClientId,
                hostId = currentSession.hostId
            )

            settingsStore.saveChatGptSession(session)
            Result.success(session)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { serverSocket.close() }
            if (activeServerSocket === serverSocket) {
                activeServerSocket = null
            }
        }
    }

    suspend fun getValidAccessToken(): String = tokenMutex.withLock {
        val session = settingsStore.currentChatGptSession
        if (!session.isSignedIn) {
            throw IllegalStateException("ChatGPT 계정에 로그인되어 있지 않습니다. 설정 탭에서 'ChatGPT로 로그인'을 진행해 주세요.")
        }
        if (!session.isExpired) {
            return@withLock session.accessToken
        }
        if (session.refreshToken.isBlank()) {
            throw IllegalStateException("ChatGPT 로그인 세션이 만료되었습니다. 설정에서 다시 로그인해 주세요.")
        }

        val refreshed = refreshAccessToken(session)
        settingsStore.saveChatGptSession(refreshed)
        refreshed.accessToken
    }

    fun signOut() {
        cancelPendingSignIn()
        settingsStore.clearChatGptSession()
    }

    private fun launchBrowser(context: Context, url: String) {
        val uri = Uri.parse(url)
        try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(context, uri)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    private fun awaitLoopbackCallback(serverSocket: ServerSocket, state: String): Map<String, String> {
        val deadline = System.nanoTime() + 180_000_000_000L
        while (true) {
            val remaining = (deadline - System.nanoTime()) / 1_000_000
            check(remaining > 0) { "로그인 시간이 초과되었습니다. 다시 시도해 주세요." }
            serverSocket.soTimeout = remaining.toInt()
            val client = serverSocket.accept()
            client.use { socket ->
                socket.soTimeout = 3000
                try {
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                    val requestLine = reader.readLine() ?: continue
                    // Drain remaining HTTP headers
                    while (true) {
                        val headerLine = reader.readLine()
                        if (headerLine.isNullOrEmpty()) break
                    }

                    val path = requestLine.split(" ").getOrNull(1).orEmpty()
                    if (!requestLine.startsWith("GET ") || path.substringBefore('?') != "/callback") {
                        val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(notFound.toByteArray(Charsets.UTF_8))
                        socket.getOutputStream().flush()
                        continue
                    }

                    val query = path.substringAfter('?', "")
                    val params = runCatching { parseQueryParams(query) }.getOrNull() ?: continue
                    if (params["state"] != state) {
                        socket.getOutputStream().write("HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n".toByteArray())
                        continue
                    }
                    val success = !params["code"].isNullOrBlank() && params["error"].isNullOrBlank()

                    val html = if (success) {
                        """
                        <!doctype html>
                        <html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                        <title>화산낭독 로그인 확인</title>
                        <style>body{font-family:-apple-system,BlinkMacSystemFont,sans-serif;background:#000;color:#fff;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;text-align:center;padding:24px}.card{background:#1c1c1e;border-radius:20px;padding:32px;max-width:340px}h2{margin:0 0 10px;color:#30d158}p{color:#aeaeb2;line-height:1.5;margin:0}</style>
                        </head><body><div class="card"><h2>인증 코드 수신</h2><p>이 창을 닫고 <strong>화산낭독</strong> 앱에서 연결 결과를 확인해 주세요.</p></div></body></html>
                        """.trimIndent()
                    } else {
                        """
                        <!doctype html>
                        <html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                        <title>로그인 오류</title>
                        <style>body{font-family:-apple-system,BlinkMacSystemFont,sans-serif;background:#000;color:#fff;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;text-align:center;padding:24px}.card{background:#1c1c1e;border-radius:20px;padding:32px;max-width:340px}h2{margin:0 0 10px;color:#ff453a}p{color:#aeaeb2;line-height:1.5;margin:0}</style>
                        </head><body><div class="card"><h2>로그인을 완료하지 못했습니다</h2><p>창을 닫고 화산낭독 앱에서 다시 시도해 주세요.</p></div></body></html>
                        """.trimIndent()
                    }

                    val bodyBytes = html.toByteArray(Charsets.UTF_8)
                    val response = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bodyBytes.size}\r\nConnection: close\r\n\r\n"
                    runCatching {
                        socket.getOutputStream().write(response.toByteArray(Charsets.UTF_8))
                        socket.getOutputStream().write(bodyBytes)
                        socket.getOutputStream().flush()
                    }
                    return params
                } catch (_: java.io.IOException) {
                    // Browsers can open and abandon a speculative loopback connection.
                    continue
                }
            }
        }
    }

    private fun exchangeCodeForSession(
        code: String,
        codeVerifier: String,
        redirectUri: String,
        clientId: String,
        hostId: String
    ): ChatGptAuthSession {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", redirectUri)
            .add("client_id", clientId)
            .add("code_verifier", codeVerifier)
            .add("resource", OPENAI_API_RESOURCE)
            .build()

        val request = Request.Builder()
            .url(TOKEN_ENDPOINT)
            .post(form)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("ChatGPT 토큰 교환 실패 (${response.code}): ${extractOAuthError(bodyStr)}")
            }
            val json = JSONObject(bodyStr)
            val accessToken = json.optString("access_token")
            if (accessToken.isBlank()) {
                throw IllegalStateException("응답에 access_token이 없습니다.")
            }
            val refreshToken = json.optString("refresh_token", "")
            val expiresIn = json.optLong("expires_in", 3600L)
            val issuedClientId = resolveClientId(clientId, json.optString("client_id"))
            requirePlanAccess(json.optString("scope"))
            val (email, name) = parseIdTokenClaims(json.optString("id_token", ""))

            return ChatGptAuthSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn,
                clientId = issuedClientId,
                userEmail = email,
                userName = name,
                hostId = hostId
            )
        }
    }

    private fun refreshAccessToken(session: ChatGptAuthSession): ChatGptAuthSession {
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", session.refreshToken)
            .add("client_id", session.clientId.ifBlank { DYNAMIC_CLIENT_ID })
            .add("resource", OPENAI_API_RESOURCE)
            .build()

        val request = Request.Builder()
            .url(TOKEN_ENDPOINT)
            .post(form)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("ChatGPT 세션 갱신 실패 (${response.code}): 다시 로그인해 주세요.")
            }
            val json = JSONObject(bodyStr)
            val accessToken = json.optString("access_token")
            val refreshToken = json.optString("refresh_token", session.refreshToken).ifBlank { session.refreshToken }
            val expiresIn = json.optLong("expires_in", 3600L)
            val (email, name) = parseIdTokenClaims(json.optString("id_token", ""))

            return session.copy(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn,
                userEmail = email.ifBlank { session.userEmail },
                userName = name.ifBlank { session.userName }
            )
        }
    }

    internal fun parseIdTokenClaims(idToken: String): Pair<String, String> {
        if (idToken.isBlank()) return "" to ""
        return runCatching {
            val parts = idToken.split('.')
            if (parts.size < 2) return "" to ""
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val email = json.optString("email", "")
            val name = json.optString("name", json.optString("preferred_username", ""))
            email to name
        }.getOrDefault("" to "")
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (pair in query.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                result[k] = v
            }
        }
        return result
    }

    private fun extractOAuthError(bodyStr: String): String {
        return runCatching {
            val obj = JSONObject(bodyStr)
            obj.optString("error_description")
                .ifBlank { obj.optString("error") }
                .ifBlank { bodyStr.take(180) }
        }.getOrDefault(bodyStr.take(180))
    }

    private fun generateCodeVerifier(): String = randomUrlSafe(64)

    private fun randomUrlSafe(numBytes: Int): String {
        val bytes = ByteArray(numBytes)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    companion object {
        const val AUTHORIZE_ENDPOINT = "https://auth.openai.com/api/accounts/authorize"
        const val TOKEN_ENDPOINT = "https://auth.openai.com/api/accounts/oauth/token"
        const val DYNAMIC_CLIENT_ID = "dynamic_agent_client"
        const val OPENAI_API_RESOURCE = "https://api.openai.com/v1"
        private const val DIRECT_SCOPE = "chatgpt.tokens.use.direct"
        const val PLAN_USAGE_SCOPES = "openid profile email offline_access resource.invoke $DIRECT_SCOPE"

        internal fun requirePlanAccess(scope: String) {
            check(DIRECT_SCOPE in scope.split(' ')) {
                "ChatGPT 요금제 사용 권한이 없습니다. 다시 로그인해 권한을 승인해 주세요."
            }
        }

        internal fun resolveClientId(requested: String, returned: String?): String {
            val issued = returned?.takeIf { it.isNotBlank() } ?: requested
            check(issued != DYNAMIC_CLIENT_ID) { "ChatGPT에서 앱 등록 ID를 받지 못했습니다." }
            check(requested == DYNAMIC_CLIENT_ID || issued == requested) {
                "기존 ChatGPT 등록 ID와 일치하지 않습니다."
            }
            return issued
        }
    }
}
