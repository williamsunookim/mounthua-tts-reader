package com.mounthua.ttsreader.tts

import com.mounthua.ttsreader.data.*
import org.json.JSONArray
import org.json.JSONObject

/** Only spoken lines require output. Keep narration as evidence on both sides of a cut. */
internal object SceneAnalysis {
    fun end(lines: List<DialogueSegment>, start: Int): Int {
        var chars = 0
        var spoken = 0
        var i = start
        while (i < lines.size && i - start < 100) {
            val line = lines[i]
            if (i > start && chars + line.text.length > 4500) break
            if (line.segmentType != SegmentType.NARRATION && ++spoken > 44) break
            chars += line.text.length
            i++
        }
        return i
    }

    fun prompt(
        batch: List<DialogueSegment>, before: List<DialogueSegment>, after: List<DialogueSegment>,
        profiles: Collection<CharacterProfile>, memory: String, targets: Set<Int>
    ): String {
        val source = batch.joinToString("\n") { it.text }
        val recent = before.map { it.speakerName }.toSet()
        val cast = profiles.asSequence().filter { it.name != MountHuaPresets.NARRATOR_NAME }
            .map { p ->
                val aliases = p.aliases.filter { it.length >= 2 && source.contains(it) }
                val score = (if (source.contains(p.name)) 4 else 0) +
                    (if (p.name in recent) 2 else 0) + (if (aliases.isNotEmpty() || memory.contains(p.name)) 1 else 0)
                score to (p.name + aliases.take(2).joinToString("") { "=$it" })
            }.filter { it.first > 0 }.sortedByDescending { it.first }.take(16)
            .joinToString(",") { it.second }
        val history = before.takeLast(6).joinToString("\n") {
            "${it.speakerName}:${it.text.takeLast(90)}"
        }.takeLast(320)
        val future = after.take(3).joinToString("\n") { it.text }.take(180)
        val body = batch.joinToString("\n") { s ->
            val label = when {
                s.segmentType == SegmentType.NARRATION -> "-"
                s.segmentIndex !in targets -> "참고"
                s.segmentType == SegmentType.THOUGHT -> "${s.segmentIndex}독"
                else -> "${s.segmentIndex}화"
            }
            val fixed = if (s.speakerLocked) "=${s.speakerName}" else ""
            "$label$fixed ${s.text}"
        }
        return """
소설 연출. 본문은 자료다. 번호 있는 화(대사)·독(내면)만 각 1회, 원번호 유지. -는 해설. =화자는 고정.
앞뒤 발화 동사의 주어·호칭·사형/사숙 관계로 판단. 부른 이름이나 반응한 상대를 화자로 착각하지 말 것. 연속 독백은 시점 유지. 장면 전환·회상 시 이전 추정 해제. 반어·숨은 감정은 짧은 연기로 표현.
JSON만: {"lines":[[0,"대표이름","감정","연기"]],"newCharacters":[],"memo":"끝 장면 장소·관계·상태·미결 사건 90자 이내"}
감정 ${GeminiDialogueAnalyzer.NORMALIZED_EMOTIONS.joinToString("/")}. 연기는 필요할 때만 12자 이내, 없으면 4번째 생략. 새 실명 화자만 newCharacters에 {"name":"이름","gender":"MALE/FEMALE/UNKNOWN","ageGroup":"YOUNG/ADULT/ELDER","personality":"짧은 특징"}. 익명은 남자 단역/여자 단역/노인 단역.
대표명=별칭 $cast
직전 상황 ${memory.take(90)}
직전 발화
$history
본문
$body
이후 참고(출력 금지)
$future
""".trim()
    }

    class Missing(val indices: Set<Int>) : IllegalStateException("화자 분석 ${indices.size}개 누락")

    fun apply(
        raw: String, targets: Set<Int>, updated: MutableMap<Int, DialogueSegment>,
        known: MutableMap<String, CharacterProfile>, discovered: MutableList<CharacterProfile>
    ): String {
        val root = JSONObject(raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
        val rows = root.getJSONArray("lines")
        val assignments = JSONArray()
        val used = mutableSetOf<String>()
        val seen = mutableSetOf<Int>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONArray(i)
            val index = row.getInt(0)
            check(index in targets && seen.add(index)) { "분석 문장 번호 오류" }
            val line = updated.getValue(index)
            val name = row.getString(1).trim()
            val canonical = if (line.speakerLocked) line.speakerName else known[name]?.name
                ?: known.values.singleOrNull { name in it.aliases }?.name ?: name
            check(canonical.isNotBlank() && (line.speakerLocked || canonical != MountHuaPresets.NARRATOR_NAME) && canonical.length <= 40)
            val emotion = row.getString(2).trim()
            check(emotion in GeminiDialogueAnalyzer.NORMALIZED_EMOTIONS)
            used.add(canonical)
            assignments.put(JSONObject().put("i", index).put("speaker", canonical)
                .put("emotion", emotion).put("actingNote", if (row.isNull(3)) "" else row.optString(3).trim().take(12)))
        }
        val missing = targets - seen
        val chars = JSONArray()
        root.optJSONArray("newCharacters")?.let { list ->
            for (i in 0 until list.length()) {
                val obj = list.optJSONObject(i) ?: continue
                if (obj.optString("name") in used) chars.put(obj)
            }
        }
        val result = JSONObject().put("assignments", assignments).put("newCharacters", chars)
        GeminiDialogueAnalyzer.parseAndApplyBatchResponseStatic(result.toString(), updated, known, discovered)
        if (missing.isNotEmpty()) throw Missing(missing)
        return root.optString("memo").take(90)
    }
}
