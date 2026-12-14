package com.mounthua.ttsreader.tts

import android.util.Base64
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.SegmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class GeminiTtsClient(
    private val cache: AudioCacheManager,
    private val httpClient: OkHttpClient = GeminiDialogueAnalyzer.defaultHttpClient()
) {

    suspend fun synthesizeToWav(
        apiKey: String,
        model: String,
        segment: DialogueSegment,
        profile: CharacterProfile,
        temperature: Float = 0.15f,
        lockVoiceConsistency: Boolean = true,
        forceRegenerate: Boolean = false
    ): File = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Gemini API 키가 설정되지 않았습니다." }

        val spokenText = cleanTextForSpeech(segment.text)
        require(spokenText.isNotBlank()) { "읽을 텍스트가 비어 있습니다." }

        val prompt = buildTtsPrompt(segment, profile, spokenText, lockVoiceConsistency)
        val effectiveTemp = if (lockVoiceConsistency) temperature.coerceAtMost(0.25f) else temperature
        val seed = if (lockVoiceConsistency) profile.voiceSeed else null
        val cacheKey = buildCacheKey(model, profile, prompt, effectiveTemp, seed)

        if (forceRegenerate) {
            cache.remove(cacheKey)
        } else {
            cache.getExisting(cacheKey)?.let { return@withContext it }
        }

        // If forceRegenerating, nudge seed slightly so the re-take gives a fresh variation
        val requestSeed = if (forceRegenerate && seed != null) {
            seed + ((System.currentTimeMillis() % 997).toInt() + 1)
        } else {
            seed
        }

        var lastError: Exception? = null
        for (attempt in 0..1) {
            try {
                val pcmBytes = requestAudioPcm(
                    apiKey = apiKey,
                    model = model,
                    voiceName = profile.geminiVoice,
                    prompt = prompt,
                    temperature = effectiveTemp,
                    seed = requestSeed
                )
                val wavBytes = WavEncoder.pcmToWav(
                    pcmBytes = pcmBytes,
                    sampleRate = 24000,
                    channels = 1,
                    bitsPerSample = 16
                )
                return@withContext cache.putBytes(cacheKey, wavBytes)
            } catch (e: GeminiRateLimitException) {
                lastError = e
                if (attempt == 0) {
                    delay(1200L)
                }
            } catch (e: Exception) {
                throw e
            }
        }
        throw lastError ?: IllegalStateException("Gemini TTS 합성에 실패했습니다.")
    }

    internal fun buildCacheKey(
        model: String,
        profile: CharacterProfile,
        prompt: String,
        temperature: Float,
        seed: Int?
    ): String = "gemini|$model|${profile.geminiVoice}|${seed ?: "rnd"}|${"%.2f".format(temperature)}|$prompt"

    internal fun buildTtsPrompt(
        segment: DialogueSegment,
        profile: CharacterProfile,
        spokenText: String,
        lockVoiceConsistency: Boolean
    ): String {
        val anchor = profile.actingPrompt.ifBlank { profile.personality }
        val normalizedEmotion = normalizeEmotion(segment.emotion)

        val styleParts = mutableListOf<String>()
        if (anchor.isNotBlank()) {
            styleParts.add("고정 음색: $anchor")
        }
        if (normalizedEmotion.isNotBlank()) {
            styleParts.add("감정: $normalizedEmotion")
        }
        // Only include variable actingNote when consistency lock is relaxed
        if (!lockVoiceConsistency && segment.actingNote.isNotBlank()) {
            styleParts.add("연출: ${segment.actingNote}")
        }
        if (segment.segmentType == SegmentType.THOUGHT) {
            styleParts.add("속마음(낮고 차분한 혼잣말)")
        }

        val direction = styleParts.joinToString(" | ")
        return if (direction.isBlank()) {
            spokenText
        } else {
            "[$direction] 일관된 성우 음색을 유지하며 아래 한국어 문장만 자연스럽게 낭독하세요:\n$spokenText"
        }
    }

    private fun requestAudioPcm(
        apiKey: String,
        model: String,
        voiceName: String,
        prompt: String,
        temperature: Float,
        seed: Int?
    ): ByteArray {
        val genConfig = JSONObject().apply {
            put("temperature", temperature.toDouble())
            if (seed != null) {
                put("seed", seed)
            }
            put("responseModalities", JSONArray().put("AUDIO"))
            put("speechConfig", JSONObject().apply {
                put("voiceConfig", JSONObject().apply {
                    put("prebuiltVoiceConfig", JSONObject().apply {
                        put("voiceName", voiceName)
                    })
                })
            })
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", genConfig)
        }

        val url = "${GeminiDialogueAnalyzer.BASE_URL}/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(GeminiDialogueAnalyzer.JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (response.code == 429 || response.code == 503) {
                throw GeminiRateLimitException("Gemini TTS 요청 한도 초과 (${response.code})")
            }
            if (!response.isSuccessful) {
                val msg = GeminiDialogueAnalyzer.extractErrorMessage(bodyStr)
                throw IllegalStateException("Gemini TTS 오류 (${response.code}): $msg")
            }

            val base64Audio = extractInlineAudioBase64(bodyStr)
                ?: throw IllegalStateException("Gemini 응답에 오디오 데이터가 없습니다.")
            return Base64.decode(base64Audio, Base64.DEFAULT)
        }
    }

    private fun extractInlineAudioBase64(bodyStr: String): String? {
        val root = JSONObject(bodyStr)
        val candidates = root.optJSONArray("candidates") ?: return null
        val first = candidates.optJSONObject(0) ?: return null
        val content = first.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inlineData = part.optJSONObject("inlineData")
                ?: part.optJSONObject("inline_data")
                ?: continue
            val data = inlineData.optString("data")
            if (data.isNotBlank()) return data
        }
        return null
    }

    companion object {
        fun cleanTextForSpeech(raw: String): String {
            return raw.trim()
                .trim('"', '“', '”', '\'', '‘', '’', '「', '」', '『', '』')
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun normalizeEmotion(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return "차분"
            val exact = GeminiDialogueAnalyzer.NORMALIZED_EMOTIONS.firstOrNull { trimmed.contains(it) }
            if (exact != null) return exact
            return when {
                trimmed.contains("웃") || trimmed.contains("장난") || trimmed.contains("비웃") -> "능청"
                trimmed.contains("화") || trimmed.contains("외치") || trimmed.contains("격앙") -> "분노"
                trimmed.contains("차갑") || trimmed.contains("단호") -> "냉정"
                trimmed.contains("놀라") || trimmed.contains("당황") -> "당황"
                trimmed.contains("힘차") || trimmed.contains("기운") -> "호쾌"
                trimmed.contains("속마음") || trimmed.contains("나직") -> "속삭임"
                trimmed.contains("긴장") || trimmed.contains("긴박") -> "긴박"
                trimmed.contains("따뜻") || trimmed.contains("인자") -> "온화"
                else -> "차분"
            }
        }
    }
}

class GeminiRateLimitException(message: String) : Exception(message)
