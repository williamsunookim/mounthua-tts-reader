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

enum class TtsEngineMode {
    GEMINI_TTS,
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
    val actingNote: String = ""
)

data class CharacterProfile(
    val name: String,
    val aliases: List<String> = emptyList(),
    val gender: CharacterGender = CharacterGender.UNKNOWN,
    val ageGroup: CharacterAgeGroup = CharacterAgeGroup.ADULT,
    val personality: String = "",
    val geminiVoice: String = "Charon",
    val actingPrompt: String = "",
    val androidPitch: Float = 1.0f,
    val androidRate: Float = 1.0f,
    val colorHex: Long = 0xFF9E9E9E,
    val isPreset: Boolean = false
)

data class GeminiVoiceInfo(
    val name: String,
    val gender: CharacterGender,
    val traitKo: String,
    val descriptionKo: String
)

data class AppSettings(
    val geminiApiKey: String = "",
    val engineMode: TtsEngineMode = TtsEngineMode.GEMINI_TTS,
    val autoFallbackToAndroid: Boolean = true,
    val analysisModel: String = "gemini-2.5-flash",
    val ttsModel: String = "gemini-2.5-flash-preview-tts",
    val playbackSpeed: Float = 1.0f,
    val prefetchCount: Int = 2,
    val autoAnalyzeOnOpen: Boolean = true,
    val darkTheme: Boolean = true
)
