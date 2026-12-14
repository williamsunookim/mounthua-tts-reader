package com.mounthua.ttsreader

import com.mounthua.ttsreader.data.EncodingDetector
import com.mounthua.ttsreader.data.LocalSpeakerHeuristic
import com.mounthua.ttsreader.data.MountHuaPresets
import com.mounthua.ttsreader.data.NovelTextParser
import com.mounthua.ttsreader.data.SampleMountHuaText
import com.mounthua.ttsreader.data.SegmentType
import com.mounthua.ttsreader.tts.GeminiDialogueAnalyzer
import com.mounthua.ttsreader.tts.GeminiTtsClient
import com.mounthua.ttsreader.tts.OpenAiDialogueAnalyzer
import com.mounthua.ttsreader.tts.WavEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

class NovelReaderUnitTests {

    @Test
    fun detectUtf8AndCp949Encodings() {
        val sample = "제 1 화 화산귀환 청명 백천 유이설"
        val utf8Bytes = sample.toByteArray(Charsets.UTF_8)
        assertEquals(Charsets.UTF_8, EncodingDetector.detectCharset(utf8Bytes))

        val cp949 = Charset.forName("x-windows-949")
        val cp949Bytes = sample.toByteArray(cp949)
        assertEquals(cp949, EncodingDetector.detectCharset(cp949Bytes))
    }

    @Test
    fun parseMountHuaSampleIntoTwoChaptersAndSegments() {
        val chapters = NovelTextParser.parseString(SampleMountHuaText.CONTENT)
        assertEquals(2, chapters.size)
        assertTrue(chapters[0].title.contains("1 화"))
        assertTrue(chapters[1].title.contains("2 화"))

        val segs = NovelTextParser.splitChapterIntoSegments(chapters[0].rawText)
        assertTrue(segs.any { it.segmentType == SegmentType.NARRATION })
        assertTrue(segs.any { it.segmentType == SegmentType.DIALOGUE })
        assertTrue(segs.any { it.segmentType == SegmentType.THOUGHT })

        val attributed = LocalSpeakerHeuristic.attributeSpeakers(
            chapterId = 1L,
            rawSegments = segs,
            knownCharacters = MountHuaPresets.defaultCharacters
        )
        assertTrue(attributed.any { it.speakerName == "청명" })
        assertTrue(attributed.any { it.speakerName == "백천" })
        assertTrue(attributed.any { it.speakerName == "유이설" })
        assertTrue(attributed.any { it.speakerName == "조걸" })
        assertTrue(attributed.any { it.speakerName == MountHuaPresets.NARRATOR_NAME })
    }

    @Test
    fun chapterHeaderDoesNotMatchQuotedDialogue() {
        assertTrue(NovelTextParser.isChapterHeader("제 125 화 매화가 피어나는 날"))
        assertTrue(NovelTextParser.isChapterHeader("1화. 화산검협 청명"))
        assertTrue(NovelTextParser.isChapterHeader("[프롤로그]"))
        assertFalse(NovelTextParser.isChapterHeader("\"1화부터 다시 읽어 봐!\""))
    }

    @Test
    fun wavEncoderProducesValid24kHzMonoHeader() {
        val pcm = ByteArray(4800) { (it % 127).toByte() }
        val wav = WavEncoder.pcmToWav(pcm, sampleRate = 24000, channels = 1, bitsPerSample = 16)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(24000, buf.getInt(24))
        assertEquals(pcm.size, buf.getInt(40))
    }

    @Test
    fun geminiAnalyzerBatchParserUpdatesSpeakersAndAddsNewCharacters() {
        val analyzer = GeminiDialogueAnalyzer()
        val segs = listOf(
            com.mounthua.ttsreader.data.DialogueSegment(
                chapterId = 1L,
                segmentIndex = 0,
                text = "종남의 천재가 검을 뽑았다.",
                segmentType = SegmentType.NARRATION,
                speakerName = MountHuaPresets.NARRATOR_NAME
            ),
            com.mounthua.ttsreader.data.DialogueSegment(
                chapterId = 1L,
                segmentIndex = 1,
                text = "\"화산 따위가 감히 종남을 논해?\"",
                segmentType = SegmentType.DIALOGUE,
                speakerName = "남자 단역"
            )
        )
        val map = segs.associateBy { it.segmentIndex }.toMutableMap()
        val known = MountHuaPresets.defaultCharacters.associateBy { it.name }.toMutableMap()
        val discovered = mutableListOf<com.mounthua.ttsreader.data.CharacterProfile>()

        val fakeJson = """
            {
              "assignments": [
                {"i": 0, "speaker": "진금룡", "emotion": "긴장감 있게", "actingNote": "차분히"},
                {"i": 1, "speaker": "진금룡", "emotion": "오만하게", "actingNote": "비웃듯 낮게"}
              ],
              "newCharacters": [
                {"name": "진금룡", "gender": "MALE", "ageGroup": "YOUNG", "personality": "오만하고 자존심이 강한 종남 제자"}
              ]
            }
        """.trimIndent()

        analyzer.parseAndApplyBatchResponse(fakeJson, map, known, discovered)

        // Narration MUST remain narrator even if model tries to assign a character
        assertEquals(MountHuaPresets.NARRATOR_NAME, map[0]?.speakerName)
        assertEquals("진금룡", map[1]?.speakerName)
        assertEquals("오만하게", map[1]?.emotion)
        assertEquals(1, discovered.size)
        assertEquals("진금룡", discovered[0].name)
        assertTrue(known.containsKey("진금룡"))
    }

    @Test
    fun openAiResponsesParserAndEmotionNormalizationWork() {
        val openAi = OpenAiDialogueAnalyzer()
        val sampleResponse = """
            {
              "id": "resp_123",
              "output": [
                {
                  "type": "message",
                  "content": [
                    {"type": "output_text", "text": "{\"assignments\":[],\"newCharacters\":[]}"}
                  ]
                }
              ]
            }
        """.trimIndent()
        assertEquals("{\"assignments\":[],\"newCharacters\":[]}", openAi.extractOutputText(sampleResponse))

        // Emotion normalization keeps LLM TTS voice drift bounded
        assertEquals("능청", GeminiTtsClient.normalizeEmotion("비웃듯 장난스럽게"))
        assertEquals("냉정", GeminiTtsClient.normalizeEmotion("차갑고 단호하게"))
        assertEquals("분노", GeminiTtsClient.normalizeEmotion("크게 외치며"))
        assertEquals("속삭임", GeminiTtsClient.normalizeEmotion("속마음, 나직하게"))

        // Character seeds are fixed and distinct for core Mount Hua cast
        val cheongmyeong = MountHuaPresets.defaultCharacters.first { it.name == "청명" }
        val baekcheon = MountHuaPresets.defaultCharacters.first { it.name == "백천" }
        assertTrue(cheongmyeong.voiceSeed != baekcheon.voiceSeed)
    }
}
