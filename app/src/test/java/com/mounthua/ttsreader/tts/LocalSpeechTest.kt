package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.*
import org.junit.Assert.*
import org.junit.Test

class LocalSpeechTest {
    private val line = DialogueSegment(chapterId = 1, segmentIndex = 0, text = "멈춰!",
        segmentType = SegmentType.DIALOGUE, speakerName = "청명", emotion = "분노")

    @Test fun localByDefaultEvenWithKey() {
        val settings = AppSettings(geminiApiKey = "example")
        assertEquals(TtsEngineMode.SUPERTONIC, settings.engineMode)
        assertFalse(useGeminiDrama(line, settings))
        assertFalse(useGeminiDrama(line, AppSettings(geminiDrama = true)))
    }

    @Test fun selectedEmotionsOnlyForSpokenDialogue() {
        val settings = AppSettings(geminiApiKey = "example", geminiDrama = true)
        for (emotion in listOf("분노", "슬픔", "긴박")) {
            assertTrue(useGeminiDrama(line.copy(emotion = emotion), settings))
        }
        for (type in listOf(SegmentType.NARRATION, SegmentType.THOUGHT)) {
            assertFalse(useGeminiDrama(line.copy(segmentType = type), settings))
        }
        assertFalse(useGeminiDrama(line.copy(emotion = "차분"), settings))
    }

    @Test fun voicesAreStableAndNarratorIsReserved() {
        val profile = CharacterProfile("청명", voiceSeed = Int.MIN_VALUE)
        assertEquals("M1", localVoice(profile.copy(name = MountHuaPresets.NARRATOR_NAME)))
        assertEquals(localVoice(profile), localVoice(profile.copy(personality = "차분")))
        assertTrue(localVoice(profile).matches(Regex("M[2-5]")))
        assertTrue(localVoice(profile.copy(gender = CharacterGender.FEMALE)).matches(Regex("F[1-5]")))
    }
}
