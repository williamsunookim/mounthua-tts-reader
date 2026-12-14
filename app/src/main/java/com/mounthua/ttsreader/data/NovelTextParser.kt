package com.mounthua.ttsreader.data

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

data class ParsedChapter(
    val chapterIndex: Int,
    val title: String,
    val rawText: String
)

data class RawSegment(
    val segmentIndex: Int,
    val text: String,
    val segmentType: SegmentType
)

object NovelTextParser {

    // Matches common Korean web novel chapter headers:
    // "제 1 화 ...", "제1화", "1화.", "123화 제목", "[12화]", "<1화>", "제 3 장", "프롤로그", "에필로그", "외전 1"
    private val CHAPTER_HEADER_REGEX = Regex(
        pattern = """^(?:[\[\(<【『]?\s*(?:제\s*\d+\s*[화장회편부권]|\d{1,4}\s*[화장회편부권](?:\s*[.\-:\)\]>】』]|\s+|$)|(?:프롤로그|에필로그|서장|종장|외전|번외|특별편)(?:\s*\d*|\s*[:.\-\s].*)?|Episode\s*\d+|Chapter\s*\d+)\s*[\]\)>】』]?.*)$""",
        option = RegexOption.IGNORE_CASE
    )

    private val DIALOGUE_QUOTES = listOf(
        '"' to '"',
        '“' to '”',
        '「' to '」',
        '『' to '』'
    )

    private val THOUGHT_QUOTES = listOf(
        '\'' to '\'',
        '‘' to '’'
    )

    private const val MAX_CHAPTER_HEADER_LENGTH = 70
    private const val VIRTUAL_CHAPTER_TARGET_CHARS = 6500
    private const val MAX_NARRATION_SEGMENT_CHARS = 220

    fun isChapterHeader(line: String): Boolean {
        val trimmed = line.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty() || trimmed.length > MAX_CHAPTER_HEADER_LENGTH) return false
        // Dialogue lines are never chapter headers
        val first = trimmed.first()
        if (first == '"' || first == '“' || first == '\'' || first == '‘' || first == '「') return false
        return CHAPTER_HEADER_REGEX.matches(trimmed)
    }

    /**
     * Streams a large `.txt` novel and emits parsed chapters one by one via [onChapter].
     * Automatically detects Korean encoding (UTF-8 / UTF-16 / CP949) and splits chapters cleanly.
     */
    fun parseStream(
        inputStream: InputStream,
        onChapter: (ParsedChapter) -> Unit
    ): Int {
        val (buffered, charset) = EncodingDetector.openReader(inputStream)
        val reader = BufferedReader(InputStreamReader(buffered, charset), 65536)

        var currentTitle: String? = null
        val currentBody = StringBuilder(8192)
        var chapterCount = 0
        var sawExplicitHeader = false

        fun flushChapter(title: String) {
            val body = currentBody.toString().trim()
            if (body.isNotEmpty()) {
                onChapter(
                    ParsedChapter(
                        chapterIndex = chapterCount,
                        title = title,
                        rawText = body
                    )
                )
                chapterCount++
            }
            currentBody.setLength(0)
        }

        reader.useLines { lines ->
            for (rawLine in lines) {
                val line = rawLine.removePrefix("\uFEFF").trimEnd()
                val trimmed = line.trim()

                if (isChapterHeader(trimmed)) {
                    if (currentBody.isNotBlank()) {
                        flushChapter(currentTitle ?: "서문")
                    }
                    sawExplicitHeader = true
                    currentTitle = trimmed
                    continue
                }

                if (trimmed.isEmpty()) {
                    if (currentBody.isNotEmpty() && !currentBody.endsWith("\n\n")) {
                        currentBody.append('\n')
                    }
                    // If no explicit chapter headers exist, split cleanly at paragraph boundaries
                    if (!sawExplicitHeader && currentBody.length >= VIRTUAL_CHAPTER_TARGET_CHARS) {
                        flushChapter("제 ${chapterCount + 1} 부")
                    }
                } else {
                    if (currentBody.isNotEmpty() && !currentBody.endsWith("\n")) {
                        currentBody.append('\n')
                    }
                    currentBody.append(trimmed)
                }
            }
        }

        if (currentBody.isNotBlank()) {
            val finalTitle = currentTitle ?: if (chapterCount == 0) "전체 본문" else "제 ${chapterCount + 1} 부"
            flushChapter(finalTitle)
        }

        return chapterCount
    }

    fun parseString(text: String): List<ParsedChapter> {
        val chapters = mutableListOf<ParsedChapter>()
        parseStream(text.byteInputStream(Charsets.UTF_8)) { chapters.add(it) }
        return chapters
    }

    /**
     * Splits a chapter's raw text into ordered dialogue, inner-thought, and narration segments.
     */
    fun splitChapterIntoSegments(rawText: String): List<RawSegment> {
        val result = mutableListOf<RawSegment>()
        var nextIndex = 0

        val paragraphs = rawText
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (paragraph in paragraphs) {
            val pieces = extractQuotedPieces(paragraph)
            for ((pieceText, type) in pieces) {
                val clean = pieceText.trim()
                if (clean.isEmpty()) continue
                if (type == SegmentType.NARRATION && clean.length > MAX_NARRATION_SEGMENT_CHARS) {
                    for (sub in splitLongNarration(clean)) {
                        if (sub.isNotBlank()) {
                            result.add(RawSegment(nextIndex++, sub, SegmentType.NARRATION))
                        }
                    }
                } else {
                    result.add(RawSegment(nextIndex++, clean, type))
                }
            }
        }
        return result
    }

    private fun extractQuotedPieces(paragraph: String): List<Pair<String, SegmentType>> {
        // Fast path: whole paragraph is a single dialogue or thought quote
        for ((open, close) in DIALOGUE_QUOTES) {
            if (paragraph.startsWith(open) && paragraph.endsWith(close) && paragraph.length >= 2) {
                val innerClose = paragraph.indexOf(close, startIndex = 1)
                if (innerClose == paragraph.lastIndex) {
                    return listOf(paragraph to SegmentType.DIALOGUE)
                }
            }
        }
        for ((open, close) in THOUGHT_QUOTES) {
            if (paragraph.startsWith(open) && paragraph.endsWith(close) && paragraph.length >= 2) {
                val innerClose = paragraph.indexOf(close, startIndex = 1)
                if (innerClose == paragraph.lastIndex) {
                    return listOf(paragraph to SegmentType.THOUGHT)
                }
            }
        }

        val pieces = mutableListOf<Pair<String, SegmentType>>()
        var cursor = 0
        val n = paragraph.length

        while (cursor < n) {
            // Find earliest matching quote pair
            var bestStart = -1
            var bestEnd = -1
            var bestType = SegmentType.NARRATION

            for ((open, close) in DIALOGUE_QUOTES) {
                val start = paragraph.indexOf(open, cursor)
                if (start != -1 && (bestStart == -1 || start < bestStart)) {
                    val end = paragraph.indexOf(close, start + 1)
                    if (end != -1) {
                        bestStart = start
                        bestEnd = end
                        bestType = SegmentType.DIALOGUE
                    }
                }
            }

            // Only split single-quote thoughts when they wrap a meaningful phrase (>= 4 chars)
            // and aren't English contractions like don't
            for ((open, close) in THOUGHT_QUOTES) {
                val start = paragraph.indexOf(open, cursor)
                if (start != -1 && (bestStart == -1 || start < bestStart)) {
                    val prevIsLetter = start > 0 && paragraph[start - 1].isLetter()
                    if (!prevIsLetter) {
                        val end = paragraph.indexOf(close, start + 1)
                        if (end != -1 && end - start >= 4) {
                            bestStart = start
                            bestEnd = end
                            bestType = SegmentType.THOUGHT
                        }
                    }
                }
            }

            if (bestStart == -1) {
                val rest = paragraph.substring(cursor).trim()
                if (rest.isNotEmpty()) {
                    pieces.add(rest to SegmentType.NARRATION)
                }
                break
            }

            if (bestStart > cursor) {
                val before = paragraph.substring(cursor, bestStart).trim()
                if (before.isNotEmpty()) {
                    pieces.add(before to SegmentType.NARRATION)
                }
            }

            val quoted = paragraph.substring(bestStart, bestEnd + 1).trim()
            if (quoted.isNotEmpty()) {
                pieces.add(quoted to bestType)
            }
            cursor = bestEnd + 1
        }

        return if (pieces.isEmpty()) listOf(paragraph to SegmentType.NARRATION) else pieces
    }

    private fun splitLongNarration(text: String): List<String> {
        val sentences = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            current.append(ch)
            val isSentenceEnd = (ch == '.' || ch == '!' || ch == '?' || ch == '…') &&
                (i == text.lastIndex || text[i + 1].isWhitespace())
            if (isSentenceEnd && current.length >= 90) {
                sentences.add(current.toString().trim())
                current.setLength(0)
            }
            i++
        }
        if (current.isNotBlank()) {
            if (sentences.isNotEmpty() && current.length < 40) {
                val last = sentences.removeAt(sentences.lastIndex)
                sentences.add("$last ${current.toString().trim()}")
            } else {
                sentences.add(current.toString().trim())
            }
        }
        return sentences
    }
}
