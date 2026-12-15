package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.CharacterAgeGroup
import com.mounthua.ttsreader.data.CharacterGender
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.MountHuaPresets
import com.mounthua.ttsreader.data.SegmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AnalysisResult(
    val segments: List<DialogueSegment>,
    val newlyDiscoveredCharacters: List<CharacterProfile>,
    val memo: String = ""
)

class GeminiDialogueAnalyzer(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    suspend fun testConnection(apiKey: String, model: String = "gemini-2.5-flash"): Result<String> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("API 키가 비어 있습니다."))
            }
            try {
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", "간단히 '연결 성공'이라고만 답하세요.")))
                    }))
                }
                val url = "$BASE_URL/models/$model:generateContent?key=$apiKey"
                val request = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("HTTP ${response.code}: ${extractErrorMessage(bodyStr)}")
                        )
                    }
                    val text = extractTextFromResponse(bodyStr).ifBlank { "연결 성공" }
                    Result.success(text.trim())
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Analyzes a chapter's segments in batches with Gemini to determine exact speaker,
     * emotion/delivery cue, and newly encountered characters' personalities.
     */
    suspend fun analyzeChapter(
        apiKey: String,
        model: String,
        segments: List<DialogueSegment>,
        existingCharacters: List<CharacterProfile>,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): AnalysisResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || segments.isEmpty()) {
            return@withContext AnalysisResult(segments, emptyList())
        }

        val updatedMap = segments.associateBy { it.segmentIndex }.toMutableMap()
        val knownChars = existingCharacters.associateBy { it.name }.toMutableMap()
        val newlyDiscovered = mutableListOf<CharacterProfile>()

        val chunkSize = 50
        var offset = 0
        while (offset < segments.size) {
            val end = (offset + chunkSize).coerceAtMost(segments.size)
            val contextStart = (offset - 4).coerceAtLeast(0)
            val contextLines = segments.subList(contextStart, offset)
            val targetLines = segments.subList(offset, end)

            val prunedChars = OpenAiDialogueAnalyzer.pruneRelevantCharacters(knownChars.values, segments)
            val prompt = buildSharedBatchPrompt(
                knownCharacters = prunedChars,
                contextLines = contextLines,
                targetLines = targetLines
            )

            val jsonText = requestJson(apiKey, model, prompt)
            parseAndApplyBatchResponse(
                jsonText = jsonText,
                updatedMap = updatedMap,
                knownChars = knownChars,
                newlyDiscovered = newlyDiscovered
            )

            offset = end
            onProgress(offset, segments.size)
        }

        val finalSegments = segments.map { orig ->
            updatedMap[orig.segmentIndex] ?: orig
        }
        AnalysisResult(finalSegments, newlyDiscovered)
    }

    private fun buildBatchPrompt(
        knownCharacters: List<CharacterProfile>,
        contextLines: List<DialogueSegment>,
        targetLines: List<DialogueSegment>
    ): String {
        val charSummary = knownCharacters.joinToString("\n") { ch ->
            val aliasNote = if (ch.aliases.isNotEmpty()) " (별칭: ${ch.aliases.joinToString(", ")})" else ""
            "- ${ch.name}$aliasNote: ${ch.personality}"
        }

        val contextBlock = if (contextLines.isEmpty()) "(없음)" else {
            contextLines.joinToString("\n") { seg ->
                "[참고 ${seg.segmentIndex}][${seg.speakerName}] ${seg.text}"
            }
        }

        val targetBlock = targetLines.joinToString("\n") { seg ->
            val kind = when (seg.segmentType) {
                SegmentType.NARRATION -> "해설"
                SegmentType.DIALOGUE -> "대사"
                SegmentType.THOUGHT -> "속마음"
            }
            "[${seg.segmentIndex}][$kind] ${seg.text}"
        }

        return """
당신은 한국 무협 소설(특히 '화산귀환') 오디오북 연출 디렉터입니다.
아래 [분석 대상 문장들] 각각에 대해 정확한 화자(speaker)와 감정/연기 지시(emotion, actingNote)를 JSON으로 반환하세요.

[규칙]
1. [해설] 문장의 speaker는 반드시 "${MountHuaPresets.NARRATOR_NAME}"로 지정하세요.
2. [대사]와 [속마음]은 문맥상 실제로 말하거나 생각하는 인물의 대표 이름을 speaker에 적으세요.
3. 이미 등록된 인물이면 반드시 아래 [등록 인물 목록]의 대표 이름을 그대로 사용하세요(예: '동룡' 대신 '백천', '화산검협' 대신 '청명').
4. 목록에 없는 새 이름 있는 인물이 등장하면 speaker에 그 이름을 적고, "newCharacters" 배열에 성별(MALE/FEMALE/UNKNOWN), 연령대(YOUNG/ADULT/ELDER), 성격 요약을 추가하세요.
5. 이름이 나오지 않는 엑스트라는 "남자 단역", "여자 단역", "노인 단역" 중 하나를 쓰세요.
6. emotion은 10자 이내의 짧은 한국어 감정 키워드(예: "능청스럽게", "분노하며", "차갑게", "당황하며", "차분하게").
7. actingNote는 TTS 성우가 참고할 한 문장 연기 디렉션(예: "비웃듯 입꼬리를 올리며 가볍게 내뱉듯").

[등록 인물 목록]
$charSummary

[직전 문맥 (출력에 포함하지 마세요)]
$contextBlock

[분석 대상 문장들]
$targetBlock

[출력 JSON 스키마 - 반드시 유효한 JSON 객체 하나만 출력]
{
  "assignments": [
    {"i": 0, "speaker": "나레이터", "emotion": "차분하게", "actingNote": "새벽 산사의 고요함을 살려 천천히"}
  ],
  "newCharacters": [
    {"name": "진금룡", "gender": "MALE", "ageGroup": "YOUNG", "personality": "오만하고 자존심이 강한 종남의 천재 검사"}
  ]
}
        """.trimIndent()
    }

    private fun requestJson(apiKey: String, model: String, prompt: String): String {
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            })
        }

        val url = "$BASE_URL/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Gemini 분석 오류 (${response.code}): ${extractErrorMessage(bodyStr)}")
            }
            return extractTextFromResponse(bodyStr)
        }
    }

    internal fun parseAndApplyBatchResponse(
        jsonText: String,
        updatedMap: MutableMap<Int, DialogueSegment>,
        knownChars: MutableMap<String, CharacterProfile>,
        newlyDiscovered: MutableList<CharacterProfile>
    ) {
        parseAndApplyBatchResponseStatic(jsonText, updatedMap, knownChars, newlyDiscovered)
    }

    companion object {
        internal const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        internal val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        val NORMALIZED_EMOTIONS = listOf(
            "차분", "능청", "분노", "냉정", "당황", "호쾌", "슬픔", "긴박", "온화", "속삭임"
        )

        fun buildSharedBatchPrompt(
            knownCharacters: List<CharacterProfile>,
            contextLines: List<DialogueSegment>,
            targetLines: List<DialogueSegment>
        ): String {
            val charSummary = knownCharacters.joinToString("\n") { ch ->
                val aliasNote = if (ch.aliases.isNotEmpty()) " (별칭: ${ch.aliases.joinToString(", ")})" else ""
                "- ${ch.name}$aliasNote: ${ch.personality}"
            }

            val contextBlock = if (contextLines.isEmpty()) "(없음)" else {
                contextLines.joinToString("\n") { seg ->
                    "[참고 ${seg.segmentIndex}][${seg.speakerName}] ${seg.text}"
                }
            }

            val targetBlock = targetLines.joinToString("\n") { seg ->
                val kind = when (seg.segmentType) {
                    SegmentType.NARRATION -> "해설"
                    SegmentType.DIALOGUE -> "대사"
                    SegmentType.THOUGHT -> "속마음"
                }
                "[${seg.segmentIndex}][$kind] ${seg.text}"
            }

            return """
당신은 한국 무협 소설('화산귀환') 오디오북 연출 디렉터입니다.
아래 [분석 대상 문장들] 각각에 대해 정확한 화자(speaker)와 표준화된 감정(emotion)을 JSON으로 반환하세요.

[규칙]
1. [해설] 문장의 speaker는 반드시 "${MountHuaPresets.NARRATOR_NAME}"로 지정하세요.
2. [대사]와 [속마음]은 문맥상 실제로 말하거나 생각하는 인물의 대표 이름을 speaker에 적으세요.
3. 이미 등록된 인물이면 반드시 아래 [등록 인물 목록]의 대표 이름을 그대로 사용하세요(예: '동룡'→'백천', '화산검협'→'청명').
4. 목록에 없는 새 이름 있는 인물이 등장하면 speaker에 그 이름을 적고, "newCharacters" 배열에 성별(MALE/FEMALE/UNKNOWN), 연령대(YOUNG/ADULT/ELDER), 짧은 성격 요약을 추가하세요.
5. 이름 없는 엑스트라는 "남자 단역", "여자 단역", "노인 단역" 중 하나를 쓰세요.
6. TTS 목소리 일관성을 위해 emotion은 반드시 다음 10개 중 가장 어울리는 1개만 고르세요:
   ${NORMALIZED_EMOTIONS.joinToString(", ")}
7. actingNote는 12자 이내의 아주 짧은 보조 강세 힌트만 적으세요(예: "비웃듯", "낮고 단호히", "소리치며").

[등록 인물 목록]
$charSummary

[직전 문맥 (출력에 포함하지 마세요)]
$contextBlock

[분석 대상 문장들]
$targetBlock

[출력 JSON 스키마 - 유효한 JSON 객체 하나만 출력]
{
  "assignments": [
    {"i": 0, "speaker": "나레이터", "emotion": "차분", "actingNote": "담담하게"}
  ],
  "newCharacters": [
    {"name": "진금룡", "gender": "MALE", "ageGroup": "YOUNG", "personality": "오만하고 자존심이 강한 종남의 천재 검사"}
  ]
}
            """.trimIndent()
        }

        fun parseAndApplyBatchResponseStatic(
            jsonText: String,
            updatedMap: MutableMap<Int, DialogueSegment>,
            knownChars: MutableMap<String, CharacterProfile>,
            newlyDiscovered: MutableList<CharacterProfile>
        ) {
            val cleaned = jsonText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            if (cleaned.isEmpty()) return

            val root = JSONObject(cleaned)

            val newCharsArr = root.optJSONArray("newCharacters")
            if (newCharsArr != null) {
                for (k in 0 until newCharsArr.length()) {
                    val obj = newCharsArr.optJSONObject(k) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isBlank() || knownChars.containsKey(name)) continue
                    val gender = runCatching {
                        CharacterGender.valueOf(obj.optString("gender", "UNKNOWN").uppercase())
                    }.getOrDefault(CharacterGender.UNKNOWN)
                    val ageGroup = runCatching {
                        CharacterAgeGroup.valueOf(obj.optString("ageGroup", "ADULT").uppercase())
                    }.getOrDefault(CharacterAgeGroup.ADULT)
                    val personality = obj.optString("personality", "").trim()

                    val profile = MountHuaPresets.createProfileForNewCharacter(
                        name = name,
                        gender = gender,
                        ageGroup = ageGroup,
                        personality = personality,
                        existingProfiles = knownChars.values
                    )
                    knownChars[name] = profile
                    newlyDiscovered.add(profile)
                }
            }

            val assignments = root.optJSONArray("assignments") ?: return
            for (k in 0 until assignments.length()) {
                val item = assignments.optJSONObject(k) ?: continue
                val idx = item.optInt("i", -1)
                val existing = updatedMap[idx] ?: continue
                val rawSpeaker = item.optString("speaker", existing.speakerName).trim()
                val speaker = if (existing.speakerLocked) existing.speakerName else if (existing.segmentType == SegmentType.NARRATION) {
                    MountHuaPresets.NARRATOR_NAME
                } else {
                    rawSpeaker.ifBlank { existing.speakerName }
                }

                if (speaker != MountHuaPresets.NARRATOR_NAME && !knownChars.containsKey(speaker)) {
                    val fallbackProfile = MountHuaPresets.createProfileForNewCharacter(
                        name = speaker,
                        gender = CharacterGender.UNKNOWN,
                        ageGroup = CharacterAgeGroup.ADULT,
                        personality = "",
                        existingProfiles = knownChars.values
                    )
                    knownChars[speaker] = fallbackProfile
                    newlyDiscovered.add(fallbackProfile)
                }

                val emotion = item.optString("emotion", existing.emotion).trim()
                val actingNote = item.optString("actingNote", existing.actingNote).trim()

                updatedMap[idx] = existing.copy(
                    speakerName = speaker,
                    emotion = emotion,
                    actingNote = actingNote
                )
            }
        }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        internal fun extractTextFromResponse(bodyStr: String): String {
            val root = JSONObject(bodyStr)
            val candidates = root.optJSONArray("candidates") ?: return ""
            val first = candidates.optJSONObject(0) ?: return ""
            val content = first.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                if (p.has("text")) {
                    sb.append(p.optString("text"))
                }
            }
            return sb.toString()
        }

        internal fun extractErrorMessage(bodyStr: String): String {
            return runCatching {
                val root = JSONObject(bodyStr)
                root.optJSONObject("error")?.optString("message").orEmpty()
            }.getOrDefault(bodyStr.take(200))
        }
    }
}
