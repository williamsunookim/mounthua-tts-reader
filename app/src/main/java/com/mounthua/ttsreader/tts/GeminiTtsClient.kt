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
        profile: CharacterProfile
    ): File = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Gemini API 키가 설정되지 않았습니다." }

        val spokenText = cleanTextForSpeech(segment.text)
        require(spokenText.isNotBlank()) { "읽을 텍스트가 비어 있습니다." }

        val prompt = buildTtsPrompt(segment, profile, spokenText)
        val cacheKey = "gemini|$model|${profile.geminiVoice}|$prompt"
        cache.getExisting(cacheKey)?.let { return@withContext it }

        var lastError: Exception? = null
        // Retry once on 429/503 transient errors
        for (attempt in 0..1) {
            try {
                val pcmBytes = requestAudioPcm(
                    apiKey = apiKey,
                    model = model,
                    voiceName = profile.geminiVoice,
                    prompt = prompt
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

    internal fun buildTtsPrompt(
        segment: DialogueSegment,
        profile: CharacterProfile,
        spokenText: String
    ): String {
        val styleParts = mutableListOf<String>()
        if (profile.actingPrompt.isNotBlank()) {
            styleParts.add(profile.actingPrompt)
        } else if (profile.personality.isNotBlank()) {
            styleParts.add(profile.personality)
        }
        if (segment.emotion.isNotBlank()) {
            styleParts.add("감정: ${segment.emotion}")
        }
        if (segment.actingNote.isNotBlank()) {
            styleParts.add("연출: ${segment.actingNote}")
        }
        if (segment.segmentType == SegmentType.THOUGHT) {
            styleParts.add("속마음이므로 낮고 은밀하게 혼잣말하듯")
        }

        val direction = styleParts.joinToString(". ")
        return if (direction.isBlank()) {
            spokenText
        } else {
            "[$direction] 위의 한국어 성우 연기 톤으로 아래 문장만 자연스럽게 낭독하세요:\n$spokenText"
        }
    }

    private fun requestAudioPcm(
        apiKey: String,
        model: String,
        voiceName: String,
        prompt: String
    ): ByteArray {
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voiceName)
                        })
                    })
                })
            })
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
    }
}

class GeminiRateLimitException(message: String) : Exception(message)
