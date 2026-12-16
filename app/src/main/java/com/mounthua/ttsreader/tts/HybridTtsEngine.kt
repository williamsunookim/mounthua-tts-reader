package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.AppSettings
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.TtsEngineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class SynthesisOutcome(
    val audioFile: File,
    val usedEngine: TtsEngineMode,
    val fallbackReason: String? = null
)

/**
 * Clean 2-engine TTS dispatcher:
 * - HOME_GPU (Default): Local PC Qwen3-TTS emotional server. NEVER auto-falls back to Android TTS.
 * - ANDROID_TTS (Manual only): Used strictly when explicitly selected by the user.
 */
class HybridTtsEngine(
    val homeGpuTtsClient: HomeGpuTtsClient,
    private val androidTts: AndroidTtsSynthesizer,
    val cache: AudioCacheManager
) {
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<SynthesisOutcome>>()

    fun isCached(
        segment: DialogueSegment,
        profile: CharacterProfile,
        settings: AppSettings
    ): Boolean {
        return when (settings.engineMode) {
            TtsEngineMode.HOME_GPU ->
                homeGpuTtsClient.isCached(settings.homeGpuUrl, segment, profile, settings.lockVoiceConsistency, settings.useFish)
            TtsEngineMode.ANDROID_TTS ->
                androidTts.isCached(segment, profile)
        }
    }

    suspend fun synthesize(
        segment: DialogueSegment,
        profile: CharacterProfile,
        settings: AppSettings,
        forceRegenerate: Boolean = false
    ): SynthesisOutcome {
        val requestKey = buildRequestKey(segment, profile, settings)
        if (!forceRegenerate) {
            val existing = inFlight[requestKey]
            if (existing != null) {
                return existing.await()
            }
        }

        if (forceRegenerate) {
            return withContext(Dispatchers.IO) {
                performSynthesis(segment, profile, settings, true)
            }
        }

        val deferred = prefetchScope.async(start = CoroutineStart.LAZY) {
            performSynthesis(segment, profile, settings, false)
        }
        val existing = inFlight.putIfAbsent(requestKey, deferred)
        if (existing != null) {
            deferred.cancel()
            return existing.await()
        }
        deferred.invokeOnCompletion { inFlight.remove(requestKey, deferred) }
        deferred.start()
        return deferred.await()
    }

    fun prefetch(
        segments: List<DialogueSegment>,
        startIndex: Int,
        count: Int,
        characterLookup: (String) -> CharacterProfile,
        settings: AppSettings
    ) {
        if (count <= 0) return
        val endExclusive = (startIndex + count).coerceAtMost(segments.size)
        for (idx in startIndex until endExclusive) {
            val seg = segments[idx]
            val profile = characterLookup(seg.speakerName)
            val requestKey = buildRequestKey(seg, profile, settings)
            if (inFlight.containsKey(requestKey)) continue
            prefetchScope.launch {
                runCatching {
                    synthesize(seg, profile, settings, forceRegenerate = false)
                }
            }
        }
    }

    private suspend fun performSynthesis(
        segment: DialogueSegment,
        profile: CharacterProfile,
        settings: AppSettings,
        forceRegenerate: Boolean
    ): SynthesisOutcome {
        return when (settings.engineMode) {
            TtsEngineMode.HOME_GPU -> {
                val file = homeGpuTtsClient.synthesizeToWav(
                    rawBaseUrl = settings.homeGpuUrl,
                    useFish = settings.useFish,
                    segment = segment,
                    profile = profile,
                    lockVoiceConsistency = settings.lockVoiceConsistency,
                    forceRegenerate = forceRegenerate
                )
                SynthesisOutcome(audioFile = file, usedEngine = TtsEngineMode.HOME_GPU)
            }

            TtsEngineMode.ANDROID_TTS -> {
                val file = androidTts.synthesizeToWav(segment, profile)
                SynthesisOutcome(audioFile = file, usedEngine = TtsEngineMode.ANDROID_TTS)
            }
        }
    }

    private fun buildRequestKey(
        segment: DialogueSegment,
        profile: CharacterProfile,
        settings: AppSettings
    ): String {
        return "${settings.homeGpuUrl}|${settings.useFish}|${settings.engineMode}|${settings.lockVoiceConsistency}|${profile.name}|${profile.voiceSeed}|${profile.androidPitch}|${profile.androidRate}|${segment.chapterId}|${segment.segmentIndex}|${segment.emotion}|${segment.text.hashCode()}"
    }

    fun release() {
        androidTts.release()
    }
}
