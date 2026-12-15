package com.mounthua.ttsreader.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.mounthua.ttsreader.data.CharacterGender
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.SegmentType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Wraps Android's on-device TextToSpeech (Samsung TTS / Google Speech Services on Galaxy S23 Ultra)
 * and synthesizes each line to a cached WAV file so ExoPlayer can provide true mid-sentence
 * pause/resume, lock-screen controls, and Bluetooth headset controls.
 */
class AndroidTtsSynthesizer(
    private val context: Context,
    private val cache: AudioCacheManager
) {
    private val mutex = Mutex()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    @Volatile
    private var tts: TextToSpeech? = null
    private var initDeferred: CompletableDeferred<Boolean>? = null
    private var koreanVoices: List<Voice> = emptyList()

    private suspend fun ensureInitialized(): TextToSpeech {
        val existing = tts
        val existingDeferred = initDeferred
        if (existing != null && existingDeferred != null && existingDeferred.isCompleted) {
            if (existingDeferred.await()) return existing
        }

        val deferred = CompletableDeferred<Boolean>()
        initDeferred = deferred

        withContext(Dispatchers.Main) {
            var engine: TextToSpeech? = null
            engine = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val readyEngine = engine
                    if (readyEngine != null) {
                        readyEngine.language = Locale.KOREA
                        readyEngine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) {
                                utteranceId?.let { pending.remove(it)?.complete(Unit) }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                utteranceId?.let {
                                    pending.remove(it)
                                        ?.completeExceptionally(IllegalStateException("Android TTS 합성 실패"))
                                }
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                utteranceId?.let {
                                    pending.remove(it)
                                        ?.completeExceptionally(IllegalStateException("Android TTS 오류 (code=$errorCode)"))
                                }
                            }
                        })
                        koreanVoices = runCatching {
                            readyEngine.voices
                                ?.filter { it.locale.language.equals("ko", ignoreCase = true) }
                                ?.sortedBy { it.name }
                                .orEmpty()
                        }.getOrDefault(emptyList())
                        tts = readyEngine
                        deferred.complete(true)
                    } else {
                        deferred.complete(false)
                    }
                } else {
                    deferred.complete(false)
                }
            }
        }

        val ok = withTimeout(10_000L) { deferred.await() }
        if (!ok) {
            throw IllegalStateException("안드로이드 내장 TTS 엔진을 초기화할 수 없습니다.")
        }
        return tts ?: throw IllegalStateException("Android TTS 엔진이 준비되지 않았습니다.")
    }

    fun isCached(segment: DialogueSegment, profile: CharacterProfile): Boolean {
        val spokenText = GeminiTtsClient.cleanTextForSpeech(segment.text)
        if (spokenText.isBlank()) return false
        val thoughtPitchAdjust = if (segment.segmentType == SegmentType.THOUGHT) 0.96f else 1.0f
        val pitch = (profile.androidPitch * thoughtPitchAdjust).coerceIn(0.6f, 1.5f)
        val rate = profile.androidRate.coerceIn(0.65f, 1.5f)
        val cacheKey = "android|${profile.gender}|${"%.2f".format(pitch)}|${"%.2f".format(rate)}|$spokenText"
        return cache.getExisting(cacheKey) != null
    }

    suspend fun synthesizeToWav(
        segment: DialogueSegment,
        profile: CharacterProfile
    ): File = withContext(Dispatchers.IO) {
        val spokenText = GeminiTtsClient.cleanTextForSpeech(segment.text)
        require(spokenText.isNotBlank()) { "읽을 텍스트가 비어 있습니다." }

        val thoughtPitchAdjust = if (segment.segmentType == SegmentType.THOUGHT) 0.96f else 1.0f
        val pitch = (profile.androidPitch * thoughtPitchAdjust).coerceIn(0.6f, 1.5f)
        val rate = profile.androidRate.coerceIn(0.65f, 1.5f)

        val cacheKey = "android|${profile.gender}|${"%.2f".format(pitch)}|${"%.2f".format(rate)}|$spokenText"
        cache.getExisting(cacheKey)?.let { return@withContext it }

        val outFile = cache.getFileForKey(cacheKey)
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp.wav")

        mutex.withLock {
            val engine = ensureInitialized()
            pickVoiceForGender(profile.gender)?.let { selectedVoice ->
                runCatching { engine.voice = selectedVoice }
            }
            engine.setPitch(pitch)
            engine.setSpeechRate(rate)

            val utteranceId = UUID.randomUUID().toString()
            val done = CompletableDeferred<Unit>()
            pending[utteranceId] = done

            val params = Bundle()
            val result = engine.synthesizeToFile(spokenText, params, tmpFile, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                pending.remove(utteranceId)
                tmpFile.delete()
                throw IllegalStateException("안드로이드 TTS 파일 생성 요청 실패 ($result)")
            }

            try {
                withTimeout(25_000L) { done.await() }
            } catch (e: Exception) {
                pending.remove(utteranceId)
                tmpFile.delete()
                throw e
            }
        }

        if (!tmpFile.exists() || tmpFile.length() <= 44L) {
            tmpFile.delete()
            throw IllegalStateException("안드로이드 TTS 오디오 파일이 비어 있습니다.")
        }

        if (outFile.exists()) outFile.delete()
        if (!tmpFile.renameTo(outFile)) {
            tmpFile.copyTo(outFile, overwrite = true)
            tmpFile.delete()
        }
        cache.trimIfNeeded()
        outFile
    }

    private fun pickVoiceForGender(gender: CharacterGender): Voice? {
        if (koreanVoices.isEmpty()) return null
        val preferred = when (gender) {
            CharacterGender.MALE -> koreanVoices.firstOrNull { v ->
                val lower = v.name.lowercase()
                lower.contains("male") || lower.contains("koc") || lower.contains("kod") ||
                    lower.contains("m01") || lower.contains("m02")
            }
            CharacterGender.FEMALE -> koreanVoices.firstOrNull { v ->
                val lower = v.name.lowercase()
                lower.contains("female") || lower.contains("koa") || lower.contains("kob") ||
                    lower.contains("f01") || lower.contains("f02")
            }
            CharacterGender.UNKNOWN -> null
        }
        return preferred ?: koreanVoices.firstOrNull { !it.isNetworkConnectionRequired } ?: koreanVoices.firstOrNull()
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        initDeferred = null
    }
}
