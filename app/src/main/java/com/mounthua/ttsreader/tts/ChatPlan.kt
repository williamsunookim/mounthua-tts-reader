package com.mounthua.ttsreader.tts

import org.json.JSONObject
import java.io.BufferedReader

data class PlanModel(val id: String, val name: String)

internal fun planModels(json: String): List<PlanModel> {
    val models = JSONObject(json).getJSONArray("models")
    return (0 until models.length()).mapNotNull { i ->
        val entry = models.getJSONObject(i)
        val id = entry.optString("slug").trim()
        if (entry.optString("visibility") != "list" || id.isEmpty()) null
        else PlanModel(id, entry.optString("display_name").ifBlank { id })
    }.distinctBy { it.id }
}

internal fun readCompletion(reader: BufferedReader, onError: (JSONObject) -> Nothing): JSONObject {
    val data = mutableListOf<String>()
    while (true) {
        val line = reader.readLine()
        if (line == null || line.isEmpty()) {
            if (data.isNotEmpty()) {
                val raw = data.joinToString("\n")
                data.clear()
                if (raw == "[DONE]") break
                val event = JSONObject(raw)
                when (event.optString("type")) {
                    "response.completed" -> return event.getJSONObject("response")
                    "response.failed", "error" -> {
                        val response = event.optJSONObject("response") ?: event
                        onError(response.optJSONObject("error") ?: response)
                    }
                    "response.incomplete" -> error("응답이 완성되지 않았습니다. 분석 분량을 줄여 주세요.")
                }
            }
            if (line == null) break
        } else if (line.startsWith("data:")) data.add(line.drop(5).trimStart())
    }
    error("완료 응답을 받기 전에 연결이 끊겼습니다.")
}
