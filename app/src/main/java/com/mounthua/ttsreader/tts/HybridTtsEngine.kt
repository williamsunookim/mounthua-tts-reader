package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.auth.ChatGptOAuthManager
import com.mounthua.ttsreader.data.AppSettings
import com.mounthua.ttsreader.data.CharacterProfile
import com.mounthua.ttsreader.data.DialogueSegment
import com.mounthua.ttsreader.data.TtsEngineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class SynthesisOutcome(
    val audioFile: File,
    val usedEngine: TtsEngineMode,
    val fallbackReason: String? = null
)

class HybridTtsEngine(
    private val geminiTtsClient: GeminiTtsClient,
    private val openAiTtsClient: OpenAiTtsClient,
    val homeGpuTtsClient: HomeGpuTtsClient,
    private val chatGptOAuthManager: ChatGptOAuthManager,
    private val androidTts: AndroidTtsSynthesizer,
    val local: LocalSpeech,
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
            TtsEngineMode.SUPERTONIC -> {
                if (useGeminiDrama(segment, settings)) {
                    false // Cloud drama line will check its own cache during synthesis
                } else {
                    local.isCached(segment, profile)
                }
            }
            TtsEngineMode.HOME_GPU ->
                homeGpuTtsClient.isCached(settings.homeGpuUrl, segment, profile, settings.lockVoiceConsistency)
            TtsEngineMode.ANDROID_TTS ->
                androidTts.isCached(segment, profile)
            TtsEngineMode.GEMINI_TTS,
            TtsEngineMode.OPENAI_TTS -> false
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

        if (forceRegenerate) return kotlinx.coroutines.withContext(Dispatchers.IO) {
            performSynthesis(segment, profile, settings, true)
        }
        val deferred = prefetchScope.async(start = kotlinx.coroutines.CoroutineStart.LAZY) {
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
            TtsEngineMode.SUPERTONIC -> {
                if (useGeminiDrama(segment, settings)) {
                    try {
                        val file = geminiTtsClient.synthesizeToWav(
                            settings.geminiApiKey, settings.ttsModel, segment, profile,
                            temperature = settings.ttsTemperature,
                            lockVoiceConsistency = settings.lockVoiceConsistency,
                            forceRegenerate = forceRegenerate
                        )
                        return SynthesisOutcome(file, TtsEngineMode.GEMINI_TTS)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Keep playback local when the optional cloud voice fails.
                    }
                }
                try {
                    SynthesisOutcome(local.speak(segment, profile, forceRegenerate), TtsEngineMode.SUPERTONIC)
                } catch (e: Throwable) {
                    if (e is kotlinx.coroutines.CancellationException ||
                        (e !is Exception && e !is LinkageError) || !settings.autoFallbackToAndroid) throw e
                    SynthesisOutcome(androidTts.synthesizeToWav(segment, profile), TtsEngineMode.ANDROID_TTS,
                        "기기 TTS 전환 · ${e.message?.take(65)}")
                }
            }
            TtsEngineMode.HOME_GPU -> {
                try {
                    val file = homeGpuTtsClient.synthesizeToWav(
                        rawBaseUrl = settings.homeGpuUrl,
                        segment = segment,
                        profile = profile,
                        lockVoiceConsistency = settings.lockVoiceConsistency,
                        forceRegenerate = forceRegenerate
                    )
                    SynthesisOutcome(audioFile = file, usedEngine = TtsEngineMode.HOME_GPU)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!settings.autoFallbackToAndroid) throw e
                    // Prefer offline Supertonic 2 if installed, otherwise Android TTS
                    if (local.install.value.ready) {
                        val file = local.speak(segment, profile, forceRegenerate)
                        SynthesisOutcome(
                            audioFile = file,
                            usedEngine = TtsEngineMode.SUPERTONIC,
                            fallbackReason = "집 GPU 미연결 → 로컬 Supertonic 전환 (${e.message?.take(45)})"
                        )
                    } else {
                        val file = androidTts.synthesizeToWav(segment, profile)
                        SynthesisOutcome(
                            audioFile = file,
                            usedEngine = TtsEngineMode.ANDROID_TTS,
                            fallbackReason = "집 GPU 미연결 → 기기 TTS 전환 (${e.message?.take(45)})"
                        )
                    }
                }
            }

            TtsEngineMode.GEMINI_TTS -> {
                if (settings.geminiApiKey.isBlank()) {
                    val file = androidTts.synthesizeToWav(segment, profile)
                    SynthesisOutcome(
                        audioFile = file,
                        usedEngine = TtsEngineMode.ANDROID_TTS,
                        fallbackReason = "Gemini API 키 미입력 → 기기 TTS 재생 중"
                    )
                } else {
                    try {
                        val file = geminiTtsClient.synthesizeToWav(
                            apiKey = settings.geminiApiKey,
                            model = settings.ttsModel,
                            segment = segment,
                            profile = profile,
                            temperature = settings.ttsTemperature,
                            lockVoiceConsistency = settings.lockVoiceConsistency,
                            forceRegenerate = forceRegenerate
                        )
                        SynthesisOutcome(audioFile = file, usedEngine = TtsEngineMode.GEMINI_TTS)
                    } catch (e: Exception) {
                        if (settings.autoFallbackToAndroid) {
                            val file = androidTts.synthesizeToWav(segment, profile)
                            SynthesisOutcome(
                                audioFile = file,
                                usedEngine = TtsEngineMode.ANDROID_TTS,
                                fallbackReason = "Gemini TTS 오류로 기기 TTS 전환: ${e.message?.take(60)}"
                            )
                        } else {
                            throw e
                        }
                    }
                }
            }

            TtsEngineMode.OPENAI_TTS -> {
                val token = resolveOpenAiToken(settings)
                if (token.isBlank()) {
                    val file = androidTts.synthesizeToWav(segment, profile)
                    SynthesisOutcome(
                        audioFile = file,
                        usedEngine = TtsEngineMode.ANDROID_TTS,
                        fallbackReason = "ChatGPT 로그인 또는 OpenAI 키 필요 → 기기 TTS 재생 중"
                    )
                } else {
                    try {
                        val file = openAiTtsClient.synthesizeToWav(
                            bearerToken = token,
                            model = settings.openAiTtsModel,
                            segment = segment,
                            profile = profile,
                            lockVoiceConsistency = settings.lockVoiceConsistency,
                            forceRegenerate = forceRegenerate
                        )
                        SynthesisOutcome(audioFile = file, usedEngine = TtsEngineMode.OPENAI_TTS)
                    } catch (e: Exception) {
                        if (settings.autoFallbackToAndroid) {
                            val file = androidTts.synthesizeToWav(segment, profile)
                            SynthesisOutcome(
                                audioFile = file,
                                usedEngine = TtsEngineMode.ANDROID_TTS,
                                fallbackReason = "OpenAI TTS 전환됨: ${e.message?.take(60)}"
                            )
                        } else {
                            throw e
                        }
                    }
                }
            }

            TtsEngineMode.ANDROID_TTS -> {
                val file = androidTts.synthesizeToWav(segment, profile)
                SynthesisOutcome(audioFile = file, usedEngine = TtsEngineMode.ANDROID_TTS)
            }
        }
    }

    private suspend fun resolveOpenAiToken(settings: AppSettings): String {
        if (settings.openAiApiKey.isNotBlank()) return settings.openAiApiKey
        return runCatching { chatGptOAuthManager.getValidAccessToken() }.getOrDefault("")
    }

    private fun buildRequestKey(
        segment: DialogueSegment,
        profile: CharacterProfile,
        settings: AppSettings
    ): String {
        return "${settings.homeGpuUrl}|${settings.geminiDrama}|${settings.geminiApiKey.isNotBlank()}|${local.install.value.ready}|${settings.engineMode}|${settings.ttsModel}|${settings.openAiTtsModel}|${settings.lockVoiceConsistency}|${"%.2f".format(settings.ttsTemperature)}|${profile.name}|${profile.geminiVoice}|${profile.openaiVoice}|${profile.voiceSeed}|${profile.androidPitch}|${profile.androidRate}|${segment.chapterId}|${segment.segmentIndex}|${segment.emotion}|${segment.actingNote}|${profile.actingPrompt}|${segment.text.hashCode()}"
    }

    fun release() {
        local.release()
        androidTts.release()
    }
}
