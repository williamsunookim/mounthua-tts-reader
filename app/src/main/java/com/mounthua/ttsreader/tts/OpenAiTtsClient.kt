package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.SegmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File

/**
 * OpenAI LLM TTS client (`POST /v1/audio/speech` with `gpt-4o-mini-tts`).
 * Uses fixed per-character voice ID + immutable Korean voice anchor instructions + persistent WAV vault
 * so repeated playback is 100% deterministic.
 */
class OpenAiTtsClient(
    private val cache: AudioCacheManager,
    private val httpClient: OkHttpClient = GeminiDialogueAnalyzer.defaultHttpClient()
) {

    suspend fun synthesizeToWav(
        bearerToken: String,
        model: String,
        segment: DialogueSegment,
        profile: CharacterProfile,
        lockVoiceConsistency: Boolean = true,
        forceRegenerate: Boolean = false
    ): File = withContext(Dispatchers.IO) {
        require(bearerToken.isNotBlank()) { "OpenAI / ChatGPT 인증 토큰이 없습니다." }

        val spokenText = GeminiTtsClient.cleanTextForSpeech(segment.text)
        require(spokenText.isNotBlank()) { "읽을 텍스트가 비어 있습니다." }

        val instructions = buildInstructions(segment, profile, lockVoiceConsistency)
        val cacheKey = "openai|$model|${profile.openaiVoice}|$instructions|$spokenText"

        if (forceRegenerate) {
            cache.remove(cacheKey)
        } else {
            cache.getExisting(cacheKey)?.let { return@withContext it }
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("voice", profile.openaiVoice.ifBlank { "alloy" })
            put("input", spokenText)
            put("response_format", "wav")
            if (instructions.isNotBlank()) {
                put("instructions", instructions)
            }
        }

        val request = Request.Builder()
            .url(SPEECH_URL)
            .header("Authorization", "Bearer $bearerToken")
            .post(payload.toString().toRequestBody(GeminiDialogueAnalyzer.JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                val msg = runCatching {
                    JSONObject(errBody).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault(errBody.take(160))
                throw IllegalStateException("OpenAI TTS 오류 (${response.code}): ${msg.ifBlank { errBody.take(160) }}")
            }
            val wavBytes = response.body?.bytes()
                ?: throw IllegalStateException("OpenAI TTS 응답 오디오가 비어 있습니다.")
            if (wavBytes.size <= 44) {
                throw IllegalStateException("OpenAI TTS WAV 데이터가 손상되었습니다.")
            }
            cache.putBytes(cacheKey, wavBytes)
        }
    }

    private fun buildInstructions(
        segment: DialogueSegment,
        profile: CharacterProfile,
        lockVoiceConsistency: Boolean
    ): String {
        val anchor = profile.actingPrompt.ifBlank { profile.personality }
        val normalizedEmotion = GeminiTtsClient.normalizeEmotion(segment.emotion)
        return buildString {
            append("한국어 무협 오디오북 성우. ")
            if (anchor.isNotBlank()) {
                append("고정 음색: ").append(anchor).append(" ")
            }
            append("감정: ").append(normalizedEmotion).append(".")
            if (!lockVoiceConsistency && segment.actingNote.isNotBlank()) {
                append(" 보조 연출: ").append(segment.actingNote).append(".")
            }
            if (segment.segmentType == SegmentType.THOUGHT) {
                append(" 속마음이므로 낮고 은밀하게 발화.")
            }
        }
    }

    companion object {
        const val SPEECH_URL = "https://api.openai.com/v1/audio/speech"

        val openAiVoices = listOf(
            "onyx" to "중저음 · 내레이션/장로",
            "ash" to "거칠고 능청 · 청년 무인",
            "echo" to "단정하고 침착 · 사형",
            "sage" to "차갑고 절제 · 냉미녀",
            "coral" to "발랄하고 또렷 · 소녀/여성",
            "ballad" to "열정적이고 호쾌 · 열혈 청년",
            "verse" to "부드럽고 성실 · 청년/책사",
            "alloy" to "맑고 균형 잡힌 톤",
            "nova" to "자연스러운 여성 톤",
            "shimmer" to "밝고 경쾌한 여성 톤"
        )
    }
}
