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

    val lastUsage = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    suspend fun catalog(token: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.openai.com/v1/models")
            .header("Authorization", "Bearer $token").build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error(formatOpenAiError(response.code, body))
            planModels(body).also { check(it.isNotEmpty()) { "이 계정에 표시할 모델이 없습니다." } }
        }
    }

    suspend fun testConnection(bearerToken: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching { respond(bearerToken, model, "Reply with OK only.") }
    }

    suspend fun analyzeChapter(
        bearerToken: String,
        model: String,
        segments: List<DialogueSegment>,
        existingCharacters: List<CharacterProfile>,
        previousScene: String = "",
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): AnalysisResult = withContext(Dispatchers.IO) {
        if (bearerToken.isBlank() || segments.isEmpty()) {
            return@withContext AnalysisResult(segments, emptyList())
        }

        val updatedMap = segments.associateBy { it.segmentIndex }.toMutableMap()
        val knownChars = existingCharacters.associateBy { it.name }.toMutableMap()
        val newlyDiscovered = mutableListOf<CharacterProfile>()

        var memory = previousScene
        var memo = ""
        var repairAvailable = true
        var offset = 0
        while (offset < segments.size) {
            val end = SceneAnalysis.end(segments, offset)
            val batch = segments.subList(offset, end)
            val targets = batch.filter { it.segmentType != SegmentType.NARRATION }
                .mapTo(linkedSetOf()) { it.segmentIndex }
            if (targets.isNotEmpty()) {
                val before = segments.subList(maxOf(0, offset - 6), offset)
                    .map { updatedMap.getValue(it.segmentIndex) }
                val after = segments.subList(end, minOf(segments.size, end + 3))
                fun analyze(lines: List<DialogueSegment>, wanted: Set<Int>): String {
                    val prompt = SceneAnalysis.prompt(lines, before, after, knownChars.values, memory, wanted)
                    val json = requestJson(bearerToken, model, prompt)
                    return SceneAnalysis.apply(json, wanted, updatedMap, knownChars, newlyDiscovered)
                }
                memo = try {
                    analyze(batch, targets)
                } catch (e: SceneAnalysis.Missing) {
                    if (!repairAvailable || e.indices.size > 8) throw e
                    repairAvailable = false
                    val nearby = batch.filterIndexed { i, _ ->
                        (maxOf(i - 1, 0)..minOf(i + 1, batch.lastIndex)).any { batch[it].segmentIndex in e.indices }
                    }
                    analyze(nearby, e.indices)
                    // Repair only sees excerpts, so never carry its summary forward.
                    ""
                }
            } else {
                memo = batch.joinToString(" ") { it.text }.takeLast(90)
            }
            memory = memo
            offset = end
            onProgress(offset, segments.size)
        }
        AnalysisResult(segments.map { updatedMap.getValue(it.segmentIndex) }, newlyDiscovered, memo)
    }

    private fun requestJson(bearerToken: String, model: String, prompt: String): String {
        return respond(bearerToken, model,
            "한국 무협 소설 오디오북 연출가로서 유효한 JSON 객체 하나만 출력하세요.\n$prompt")
    }

    private fun respond(bearerToken: String, model: String, prompt: String): String {
        check(model.isNotBlank()) { "설정에서 분석 모델을 선택해 주세요." }
        val payload = JSONObject().put("model", model).put("store", false).put("stream", true)
            .put("input", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
        val request = Request.Builder()
            .url(RESPONSES_URL)
            .header("Authorization", "Bearer $bearerToken")
            .post(payload.toString().toRequestBody(GeminiDialogueAnalyzer.JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = checkNotNull(response.body)
            if (!response.isSuccessful) error(formatOpenAiError(response.code, body.string()))
            val completed = readCompletion(body.charStream().buffered()) { failure ->
                error(formatOpenAiError(response.code, JSONObject().put("error", failure).toString()))
            }
            val usage = completed.optJSONObject("usage")
            lastUsage.value = if (usage != null && usage.has("total_tokens")) {
                "최근 요청 · $model · 총 ${usage.getLong("total_tokens")} 토큰"
            } else null
            return extractOutputText(completed.toString()).also {
                check(it.isNotBlank()) { "모델의 텍스트 응답이 비어 있습니다." }
            }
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
            errorCode == "subscription_sharing_usage_limit_exceeded" -> {
                lastUsage.value = "앱 또는 플랜 사용 한도에 도달했습니다."
                "ChatGPT 사용량 설정에서 앱 및 플랜 한도를 확인하세요."
            }
            errorCode == "subscription_sharing_usage_unavailable" -> "현재 ChatGPT 플랜을 사용할 수 없습니다. 사용량 설정을 확인하세요."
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
