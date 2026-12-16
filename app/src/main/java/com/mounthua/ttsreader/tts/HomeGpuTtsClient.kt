package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Connects to the user's home GPU PC running `gpu_tts_server/server.py` (Qwen3-TTS CustomVoice)
 * for free, unlimited Korean emotional voice acting over LAN Wi-Fi or Tailscale.
 */
class HomeGpuTtsClient(
    private val cache: AudioCacheManager,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {

    suspend fun testConnection(rawBaseUrl: String, useFish: Boolean): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeUrl(rawBaseUrl)
        if (baseUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("집 GPU 서버 주소를 입력해 주세요. (예: http://192.168.0.10:8088)"))
        }
        runCatching {
            val request = Request.Builder().url("$baseUrl/health").get().build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("HTTP ${response.code}: ${body.take(120)}")
                val json = JSONObject(body)
                val gpu = json.optString("gpu", "GPU")
                if (useFish && !json.optBoolean("fish_ready")) error("PC 서버를 v3으로 업데이트하고 install_fish.bat을 실행하세요.")
                val model = if (useFish) "Fish S2 Pro" else json.optString("model", "Qwen3-TTS").substringAfterLast('/')
                val freeVram = json.optDouble("free_vram_gb", 0.0)
                "연결 성공 · $gpu ($model, 여유 VRAM ${"%.1f".format(freeVram)}GB)"
            }
        }
    }

    fun buildCacheKey(
        rawBaseUrl: String,
        segment: DialogueSegment,
        profile: CharacterProfile,
        lockVoiceConsistency: Boolean = true,
        useFish: Boolean
    ): String? {
        val baseUrl = normalizeUrl(rawBaseUrl)
        val spokenText = GeminiTtsClient.cleanTextForSpeech(segment.text)
        if (baseUrl.isBlank() || spokenText.isBlank()) return null
        val normalizedEmotion = GeminiTtsClient.normalizeEmotion(segment.emotion)
        val anchor = profile.actingPrompt.ifBlank { profile.personality }
        val actingForRequest = direction(anchor, segment, lockVoiceConsistency)
        return "homegpu|v5|$useFish|${profile.gender}|${profile.ageGroup}|$baseUrl|${profile.name}|${profile.voiceSeed}|$normalizedEmotion|$actingForRequest|${segment.segmentType}|$spokenText"
    }

    private fun direction(anchor: String, segment: DialogueSegment, locked: Boolean): String {
        if (segment.segmentType == com.mounthua.ttsreader.data.SegmentType.NARRATION) return anchor
        val note = segment.actingNote.trim().take(if (locked) 12 else 80)
        if (note.isEmpty()) return anchor
        return listOf(anchor, if (locked) "음색 유지, 말투만 $note" else note)
            .filter { it.isNotBlank() }.joinToString(". ")
    }

    fun isCached(
        rawBaseUrl: String,
        segment: DialogueSegment,
        profile: CharacterProfile,
        lockVoiceConsistency: Boolean = true,
        useFish: Boolean
    ): Boolean {
        val key = buildCacheKey(rawBaseUrl, segment, profile, lockVoiceConsistency, useFish) ?: return false
        return cache.getExisting(key) != null
    }

    suspend fun synthesizeToWav(
        rawBaseUrl: String,
        segment: DialogueSegment,
        profile: CharacterProfile,
        lockVoiceConsistency: Boolean = true,
        useFish: Boolean,
        forceRegenerate: Boolean = false
    ): File = withContext(Dispatchers.IO) {
        val baseUrl = normalizeUrl(rawBaseUrl)
        require(baseUrl.isNotBlank()) { "설정에서 집 GPU 서버 주소를 입력해 주세요." }

        val spokenText = GeminiTtsClient.cleanTextForSpeech(segment.text)
        require(spokenText.isNotBlank()) { "읽을 텍스트가 비어 있습니다." }

        val normalizedEmotion = GeminiTtsClient.normalizeEmotion(segment.emotion)
        val anchor = profile.actingPrompt.ifBlank { profile.personality }
        val actingForRequest = direction(anchor, segment, lockVoiceConsistency)

        val cacheKey = buildCacheKey(rawBaseUrl, segment, profile, lockVoiceConsistency, useFish)!!
        if (forceRegenerate) {
            cache.remove(cacheKey)
        } else {
            cache.getExisting(cacheKey)?.let { return@withContext it }
        }

        val payload = JSONObject().apply {
            put("text", spokenText)
            put("speaker", profile.name)
            put("gender", profile.gender.name)
            put("age_group", profile.ageGroup.name)
            put("emotion", normalizedEmotion)
            put("acting_prompt", actingForRequest)
            put("segment_type", segment.segmentType.name)
            put("seed", profile.voiceSeed)
            put("force_regenerate", forceRegenerate)
        }

        val request = Request.Builder()
            .url(if (useFish) "$baseUrl/v1/tts/fish" else "$baseUrl/v1/tts")
            .post(payload.toString().toRequestBody(GeminiDialogueAnalyzer.JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val err = response.body?.string().orEmpty().take(160)
                throw IllegalStateException("집 GPU TTS 오류 (${response.code}): $err")
            }
            val wavBytes = response.body?.bytes()
                ?: throw IllegalStateException("집 GPU 서버에서 빈 오디오가 반환되었습니다.")
            if (wavBytes.size <= 44) {
                throw IllegalStateException("집 GPU WAV 데이터가 손상되었습니다.")
            }
            cache.putBytes(cacheKey, wavBytes)
        }
    }

    companion object {
        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }
    }
}
