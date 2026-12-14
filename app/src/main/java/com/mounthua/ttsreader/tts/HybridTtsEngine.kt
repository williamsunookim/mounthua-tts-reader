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
    private val chatGptOAuthManager: ChatGptOAuthManager,
    private val androidTts: AndroidTtsSynthesizer,
    val cache: AudioCacheManager
) {
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<SynthesisOutcome>>()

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

        val deferred = prefetchScope.async {
            try {
                performSynthesis(segment, profile, settings, forceRegenerate)
            } finally {
                inFlight.remove(requestKey)
            }
        }
        val raced = if (forceRegenerate) null else inFlight.putIfAbsent(requestKey, deferred)
        return (raced ?: deferred).await()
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
        return "${settings.engineMode}|${settings.ttsModel}|${settings.openAiTtsModel}|${settings.lockVoiceConsistency}|${"%.2f".format(settings.ttsTemperature)}|${profile.name}|${profile.geminiVoice}|${profile.openaiVoice}|${profile.voiceSeed}|${profile.androidPitch}|${profile.androidRate}|${segment.chapterId}|${segment.segmentIndex}|${segment.emotion}|${segment.text.hashCode()}"
    }

    fun release() {
        androidTts.release()
    }
}
