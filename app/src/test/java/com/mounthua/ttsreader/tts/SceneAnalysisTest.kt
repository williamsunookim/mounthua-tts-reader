package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.*
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SceneAnalysisTest {
    private val cast = MountHuaPresets.defaultCharacters
    private fun line(i: Int) = DialogueSegment(chapterId = 12, segmentIndex = i,
        text = "“사숙, 괜찮으세요?”", segmentType = SegmentType.DIALOGUE, speakerName = "청명")

    private fun analyze(lines: List<DialogueSegment>, reply: (String) -> String): AnalysisResult {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = Buffer().also { chain.request().body!!.writeTo(it) }
            val prompt = JSONObject(body.readUtf8()).getJSONArray("input").getJSONObject(0).getString("content")
            val response = JSONObject().put("output_text", reply(prompt))
            val event = JSONObject().put("type","response.completed").put("response",response)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("data: $event\n\n".toResponseBody()).build()
        }.build()
        return runBlocking { OpenAiDialogueAnalyzer(client).analyzeChapter("fake", "test", lines, cast, "객잔에서 부상") }
    }

    @Test fun repairedLinesDoNotOverwriteCorrections() {
        var calls = 0
        val result = analyze(listOf(line(0).copy(speakerLocked = true),line(1))) { prompt ->
            assertTrue(prompt.contains("객잔에서 부상"))
            when (++calls) {
                1 -> """{"lines":[[0,"백천","차분"]]}"""
                else -> {
                    assertFalse(prompt.contains("0화="))
                    """{"lines":[[1,"동룡","긴박","숨을 고르며"]]}"""
                }
            }
        }
        assertEquals(2, calls)
        assertEquals(listOf("청명","백천"), result.segments.map { it.speakerName })
        assertTrue(result.newlyDiscoveredCharacters.isEmpty())
    }

    @Test fun passesCorrectedHistoryAndLookahead() {
        var calls = 0
        val result = analyze(List(45) { line(it).copy(text = "대사$it!") }) { prompt ->
            if (++calls == 1) {
                assertTrue(prompt.contains("대사44!"))
                val rows = (0..43).joinToString(",") { """[$it,"백천","긴박"]""" }
                """{"lines":[$rows],"memo":"백천이 다쳤다"}"""
            } else {
                assertTrue(prompt.contains("백천:대사43!"))
                assertTrue(prompt.contains("백천이 다쳤다"))
                """{"lines":[[44,"청명","차분"]],"memo":"일행이 떠났다"}"""
            }
        }
        assertEquals("일행이 떠났다", result.memo)
        assertEquals(2, calls)
    }

    @Test fun invalidOutputNeverCompletes() {
        for (json in listOf("""{"lines":[]}""","""{"lines":[[9,"청명","차분"]]}""",
                """{"lines":[[0,"청명","차분"],[0,"청명","차분"]]}""")) {
            var calls = 0
            assertTrue(runCatching { analyze(listOf(line(0))) { calls++; json } }.isFailure)
            assertTrue(calls in 1..2)
        }
    }

    @Test fun narratorNeedsNoInference() {
        val input = line(0).copy(segmentType = SegmentType.NARRATION, speakerName = MountHuaPresets.NARRATOR_NAME)
        assertEquals(input, analyze(listOf(input)) { error("unexpected network") }.segments.single())
    }

    @Test fun gpuCacheSeparatesActingButKeepsNarrationStable() {
        val client = HomeGpuTtsClient(AudioCacheManager(File("build/test-audio")))
        fun key(line: DialogueSegment, fish: Boolean = true) =
            client.buildCacheKey("http://localhost:8088", line, cast.first(), true, fish)
        assertNotEquals(key(line(1)), key(line(1), false))
        assertNotEquals(key(line(1)), key(line(1).copy(actingNote = "분노를 억누르며")))
        val narrator = line(1).copy(segmentType = SegmentType.NARRATION)
        assertEquals(key(narrator), key(narrator.copy(actingNote = "강하게")))
    }
}
