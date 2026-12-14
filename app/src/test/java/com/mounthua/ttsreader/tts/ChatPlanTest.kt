package com.mounthua.ttsreader.tts

import org.junit.Assert.*
import org.junit.Test

class ChatPlanTest {
    @Test fun catalogPreservesAccountOrderAndFiltersHidden() {
        val models = planModels("""{"models":[
            {"slug":"z","display_name":"Z","visibility":"list"},
            {"slug":"internal","visibility":"hide"},
            {"slug":"a","visibility":"list"}]}""")
        assertEquals(listOf(PlanModel("z", "Z"), PlanModel("a", "a")), models)
    }

    private fun read(events: String) = readCompletion(events.reader().buffered()) { error(it.getString("code")) }

    @Test fun completedStreamIncludesUsage() {
        val result = read("""event: response.completed
data: {"type":"response.completed","response":{"usage":{"total_tokens":23}}}

""")
        assertEquals(23, result.getJSONObject("usage").getInt("total_tokens"))
    }

    @Test fun failedAndInterruptedStreamsAreNotSuccess() {
        val failure = runCatching { read("""data: {"type":"response.failed","response":{"error":{"code":"subscription_sharing_usage_limit_exceeded"}}}""") }
        assertEquals("subscription_sharing_usage_limit_exceeded", failure.exceptionOrNull()?.message)
        assertTrue(runCatching { read("data: [DONE]") }.isFailure)
        assertTrue(runCatching { read("""data: {"type":"response.incomplete"}""") }.isFailure)
    }
}
