package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.MountHuaPresets
import com.mounthua.ttsreader.data.SegmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Analyzes ONE single chapter on demand using OpenAI's Responses API (`POST /v1/responses`)
 * with either a "Sign in with ChatGPT" OAuth access token (ChatGPT Plus/Pro plan usage)
 * or an optional OpenAI API key.
 */
class OpenAiDialogueAnalyzer(
    private val httpClient: OkHttpClient = GeminiDialogueAnalyzer.defaultHttpClient()
) {

    suspend fun testConnection(bearerToken: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        if (bearerToken.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("로그인 토큰이 없습니다."))
        }
        try {
            val payload = JSONObject().apply {
                put("model", model)
                put("input", "간단히 'ChatGPT 연결 성공'이라고만 답하세요.")
            }
            val request = Request.Builder()
                .url(RESPONSES_URL)
                .header("Authorization", "Bearer $bearerToken")
                .post(payload.toString().toRequestBody(GeminiDialogueAnalyzer.JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException(formatOpenAiError(response.code, bodyStr))
                    )
                }
                val text = extractOutputText(bodyStr).ifBlank { "ChatGPT 연결 성공" }
                Result.success(text.trim())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun analyzeChapter(
        bearerToken: String,
        model: String,
        segments: List<DialogueSegment>,
        existingCharacters: List<CharacterProfile>,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): AnalysisResult = withContext(Dispatchers.IO) {
        if (bearerToken.isBlank() || segments.isEmpty()) {
            return@withContext AnalysisResult(segments, emptyList())
        }

        val updatedMap = segments.associateBy { it.segmentIndex }.toMutableMap()
        val knownChars = existingCharacters.associateBy { it.name }.toMutableMap()
        val newlyDiscovered = mutableListOf<CharacterProfile>()

        // Large 50-segment chunks minimize API requests (~1-2 requests per chapter for 1,000-chapter novels)
        val chunkSize = 50
        var offset = 0
        while (offset < segments.size) {
            val end = (offset + chunkSize).coerceAtMost(segments.size)
            val contextStart = (offset - 4).coerceAtLeast(0)
            val contextLines = segments.subList(contextStart, offset)
            val targetLines = segments.subList(offset, end)

            val prunedChars = pruneRelevantCharacters(knownChars.values, segments)
            val prompt = GeminiDialogueAnalyzer.buildSharedBatchPrompt(
                knownCharacters = prunedChars,
                contextLines = contextLines,
                targetLines = targetLines
            )

            val jsonText = requestJson(bearerToken, model, prompt)
            GeminiDialogueAnalyzer.parseAndApplyBatchResponseStatic(
                jsonText = jsonText,
                updatedMap = updatedMap,
                knownChars = knownChars,
                newlyDiscovered = newlyDiscovered
            )

            offset = end
            onProgress(offset, segments.size)
        }

        val finalSegments = segments.map { orig -> updatedMap[orig.segmentIndex] ?: orig }
        AnalysisResult(finalSegments, newlyDiscovered)
    }

    private fun requestJson(bearerToken: String, model: String, prompt: String): String {
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.15)
            put("text", JSONObject().apply {
                put("format", JSONObject().apply {
                    put("type", "json_object")
                })
            })
            put("input", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", "당신은 한국 무협 소설(화산귀환) 오디오북 연출가입니다. 반드시 유효한 JSON 객체 하나만 출력하세요.")
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        val request = Request.Builder()
            .url(RESPONSES_URL)
            .header("Authorization", "Bearer $bearerToken")
            .post(payload.toString().toRequestBody(GeminiDialogueAnalyzer.JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(formatOpenAiError(response.code, bodyStr))
            }
            return extractOutputText(bodyStr)
        }
    }

    internal fun extractOutputText(bodyStr: String): String {
        val root = JSONObject(bodyStr)
        val direct = root.optString("output_text", "")
        if (direct.isNotBlank()) return direct

        val output = root.optJSONArray("output") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until output.length()) {
            val item = output.optJSONObject(i) ?: continue
            val content = item.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val part = content.optJSONObject(j) ?: continue
                if (part.has("text")) {
                    sb.append(part.optString("text"))
                }
            }
        }
        return sb.toString()
    }

    private fun formatOpenAiError(code: Int, bodyStr: String): String {
        val errorObj = runCatching { JSONObject(bodyStr).optJSONObject("error") }.getOrNull()
        val errorCode = errorObj?.optString("code").orEmpty()
        val message = errorObj?.optString("message").orEmpty().ifBlank { bodyStr.take(180) }
        return when {
            errorCode == "subscription_sharing_usage_limit_exceeded" ->
                "ChatGPT 앱 주간 사용 한도에 도달했습니다. ChatGPT 설정에서 한도를 조정하거나 잠시 후 다시 시도하세요."
            code == 401 ->
                "ChatGPT 로그인이 만료되었거나 인증에 실패했습니다. 설정에서 다시 로그인해 주세요."
            else -> "ChatGPT 분석 오류 ($code): $message"
        }
    }

    companion object {
        const val RESPONSES_URL = "https://api.openai.com/v1/responses"

        /**
         * For 1,000-chapter novels with 100+ discovered characters, keep prompt lean by sending
         * only characters mentioned in this chapter + core Mount Hua presets (max 22).
         */
        fun pruneRelevantCharacters(
            allCharacters: Collection<CharacterProfile>,
            chapterSegments: List<DialogueSegment>
        ): List<CharacterProfile> {
            val fullText = chapterSegments.joinToString("\n") { it.text }
            val mentioned = allCharacters.filter { ch ->
                ch.name == MountHuaPresets.NARRATOR_NAME ||
                    fullText.contains(ch.name) ||
                    ch.aliases.any { alias -> alias.length >= 2 && fullText.contains(alias) }
            }
            val corePresets = allCharacters.filter { it.isPreset }
            return (mentioned + corePresets)
                .distinctBy { it.name }
                .take(24)
        }
    }
}
