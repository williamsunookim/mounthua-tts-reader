package com.mounthua.ttsreader.data

/**
 * Fast offline Korean speaker & emotion attribution heuristic.
 * Used immediately on chapter load (before Gemini AI analysis) and as a zero-cost offline fallback.
 */
object LocalSpeakerHeuristic {

    private val SPEECH_CUE_VERBS = listOf(
        "말했", "물었", "대답했", "외쳤", "소리쳤", "중얼거렸", "속삭였",
        "웃으며", "비웃으며", "한숨", "내뱉었", "던졌", "받아쳤", "꾸짖었",
        "호통", "읊조렸", "투덜", "입을 열", "고개를 들", "미간을", "생각했"
    )

    fun attributeSpeakers(
        chapterId: Long,
        rawSegments: List<RawSegment>,
        knownCharacters: List<CharacterProfile>
    ): List<DialogueSegment> {
        val nonNarrators = knownCharacters.filter { it.name != MountHuaPresets.NARRATOR_NAME }
        // Build (searchTerm -> canonicalName) sorted longest first to avoid partial match collisions
        val nameEntries = nonNarrators
            .flatMap { profile ->
                (listOf(profile.name) + profile.aliases).map { term -> term to profile.name }
            }
            .filter { it.first.length >= 2 }
            .distinctBy { it.first }
            .sortedByDescending { it.first.length }

        var lastActiveSpeaker = "청명"
        var previousSpeaker = "백천"

        return rawSegments.mapIndexed { idx, raw ->
            if (raw.segmentType == SegmentType.NARRATION) {
                val mentioned = findMentionedCharacter(raw.text, nameEntries)
                if (mentioned != null && mentioned != lastActiveSpeaker) {
                    previousSpeaker = lastActiveSpeaker
                    lastActiveSpeaker = mentioned
                }
                DialogueSegment(
                    chapterId = chapterId,
                    segmentIndex = raw.segmentIndex,
                    text = raw.text,
                    segmentType = raw.segmentType,
                    speakerName = MountHuaPresets.NARRATOR_NAME,
                    emotion = inferNarrationTone(raw.text)
                )
            } else {
                // Check next narration segment first (Korean novels very frequently place attribution right AFTER dialogue:
                // "어이!" 청명이 외쳤다.)
                val nextSeg = rawSegments.getOrNull(idx + 1)
                val prevSeg = rawSegments.getOrNull(idx - 1)

                val nextSpeaker = if (nextSeg != null && nextSeg.segmentType == SegmentType.NARRATION) {
                    findAttributedSpeaker(nextSeg.text, nameEntries)
                } else null

                val prevSpeaker = if (prevSeg != null && prevSeg.segmentType == SegmentType.NARRATION) {
                    findAttributedSpeaker(prevSeg.text, nameEntries)
                } else null

                val resolvedSpeaker = when {
                    nextSpeaker != null -> nextSpeaker
                    prevSpeaker != null -> prevSpeaker
                    // Alternating two-person dialogue fallback
                    prevSeg != null && prevSeg.segmentType != SegmentType.NARRATION -> {
                        val temp = previousSpeaker
                        previousSpeaker = lastActiveSpeaker
                        lastActiveSpeaker = temp
                        temp
                    }
                    else -> lastActiveSpeaker
                }

                if (resolvedSpeaker != lastActiveSpeaker) {
                    previousSpeaker = lastActiveSpeaker
                    lastActiveSpeaker = resolvedSpeaker
                }

                DialogueSegment(
                    chapterId = chapterId,
                    segmentIndex = raw.segmentIndex,
                    text = raw.text,
                    segmentType = raw.segmentType,
                    speakerName = resolvedSpeaker,
                    emotion = inferDialogueEmotion(raw.text, raw.segmentType)
                )
            }
        }
    }

    private fun findAttributedSpeaker(
        narration: String,
        nameEntries: List<Pair<String, String>>
    ): String? {
        val hasCue = SPEECH_CUE_VERBS.any { narration.contains(it) }
        val found = findMentionedCharacter(narration, nameEntries)
        // Even without explicit verb, if a character name appears near the start of the sentence after dialogue,
        // it is very likely the speaker in Korean fiction.
        if (found != null && (hasCue || narration.length <= 65)) {
            return found
        }
        return null
    }

    private fun findMentionedCharacter(
        text: String,
        nameEntries: List<Pair<String, String>>
    ): String? {
        var bestPos = Int.MAX_VALUE
        var bestName: String? = null
        for ((term, canonical) in nameEntries) {
            val pos = text.indexOf(term)
            if (pos != -1 && pos < bestPos) {
                bestPos = pos
                bestName = canonical
            }
        }
        return bestName
    }

    private fun inferDialogueEmotion(text: String, type: SegmentType): String {
        if (type == SegmentType.THOUGHT) return "속마음, 나직하게"
        return when {
            text.contains("?!") || text.contains("!?") -> "놀라며 격앙되게"
            text.count { it == '!' } >= 2 -> "크게 외치며"
            text.contains("!") -> "힘차고 강하게"
            text.contains("?") -> "의문스럽게"
            text.contains("...") || text.contains("…") -> "여운을 남기며"
            text.contains("하하") || text.contains("크하") || text.contains("허허") || text.contains("킥") -> "웃으며"
            else -> "자연스럽게"
        }
    }

    private fun inferNarrationTone(text: String): String {
        return when {
            text.contains("검기") || text.contains("폭발") || text.contains("내려쳤") -> "긴박하게"
            text.contains("웃음") || text.contains("미소") -> "온화하게"
            else -> "차분하게"
        }
    }
}
