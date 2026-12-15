package com.mounthua.ttsreader.data

enum class SegmentType {
    NARRATION,
    DIALOGUE,
    THOUGHT
}

enum class CharacterGender {
    MALE,
    FEMALE,
    UNKNOWN
}

enum class CharacterAgeGroup {
    YOUNG,
    ADULT,
    ELDER,
    UNKNOWN
}

enum class LlmProvider {
    CHATGPT_OAUTH,
    GEMINI_API
}

enum class TtsEngineMode {
    SUPERTONIC,
    HOME_GPU,
    GEMINI_TTS,
    OPENAI_TTS,
    ANDROID_TTS
}

data class NovelBook(
    val id: Long,
    val title: String,
    val totalChapters: Int,
    val lastChapterIndex: Int,
    val lastSegmentIndex: Int,
    val lastPositionMs: Long,
    val createdAt: Long,
    val updatedAt: Long
)

data class ChapterSummary(
    val id: Long,
    val bookId: Long,
    val chapterIndex: Int,
    val title: String,
    val charCount: Int,
    val isAnalyzed: Boolean
)

data class ChapterContent(
    val id: Long,
    val bookId: Long,
    val chapterIndex: Int,
    val title: String,
    val rawText: String,
    val isAnalyzed: Boolean
)

data class DialogueSegment(
    val id: Long = 0L,
    val chapterId: Long,
    val segmentIndex: Int,
    val text: String,
    val segmentType: SegmentType,
    val speakerName: String,
    val emotion: String = "",
    val actingNote: String = "",
    val speakerLocked: Boolean = false
)

data class CharacterProfile(
    val name: String,
    val aliases: List<String> = emptyList(),
    val gender: CharacterGender = CharacterGender.UNKNOWN,
    val ageGroup: CharacterAgeGroup = CharacterAgeGroup.ADULT,
    val personality: String = "",
    val geminiVoice: String = "Charon",
    val openaiVoice: String = "onyx",
    val actingPrompt: String = "",
    val voiceSeed: Int = 100001,
    val androidPitch: Float = 1.0f,
    val androidRate: Float = 1.0f,
    val colorHex: Long = 0xFF8E8E93,
    val isPreset: Boolean = false
)

data class GeminiVoiceInfo(
    val name: String,
    val gender: CharacterGender,
    val traitKo: String,
    val descriptionKo: String
)

data class ChatGptAuthSession(
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtEpochSec: Long = 0L,
    val clientId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val hostId: String = "",
    val subject: String = ""
) {
    val isSignedIn: Boolean get() = accessToken.isNotBlank()
    val isExpired: Boolean get() = expiresAtEpochSec > 0L && (System.currentTimeMillis() / 1000L) >= (expiresAtEpochSec - 60L)
}

data class AppSettings(
    val llmProvider: LlmProvider = LlmProvider.CHATGPT_OAUTH,
    val chatGptModel: String = "",
    val apiKeyModel: String = "",
    val chatGptCustomClientId: String = "",
    val openAiApiKey: String = "",
    val geminiApiKey: String = "",
    val engineMode: TtsEngineMode = TtsEngineMode.SUPERTONIC,
    val homeGpuUrl: String = "",
    val geminiDrama: Boolean = false,
    val autoFallbackToAndroid: Boolean = true,
    val analysisModel: String = "gemini-2.5-flash",
    val ttsModel: String = "gemini-3.8-flash-tts",
    val openAiTtsModel: String = "gpt-4o-mini-tts",
    val ttsTemperature: Float = 0.15f,
    val lockVoiceConsistency: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val prefetchCount: Int = 2,
    val preRenderWholeChapter: Boolean = true,
    val autoAnalyzeOnOpen: Boolean = true,
    val darkTheme: Boolean = true
)
