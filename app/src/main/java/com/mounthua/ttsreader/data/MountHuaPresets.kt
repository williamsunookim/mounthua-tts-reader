package com.mounthua.ttsreader.data

import kotlin.math.abs

object MountHuaPresets {

    const val NARRATOR_NAME = "나레이터"

    val geminiVoices: List<GeminiVoiceInfo> = listOf(
        GeminiVoiceInfo("Charon", CharacterGender.MALE, "차분·서사적", "깊고 안정적인 내레이션 남성 톤"),
        GeminiVoiceInfo("Puck", CharacterGender.MALE, "능청·활발", "장난기 있고 생동감 넘치는 청년 남성"),
        GeminiVoiceInfo("Orus", CharacterGender.MALE, "단호·위엄", "묵직하고 반듯한 사형·무인 톤"),
        GeminiVoiceInfo("Fenrir", CharacterGender.MALE, "호쾌·열정", "에너지 넘치고 거침없는 청년 톤"),
        GeminiVoiceInfo("Kore", CharacterGender.FEMALE, "차갑·단호", "절제되고 또렷한 여성 톤"),
        GeminiVoiceInfo("Leda", CharacterGender.FEMALE, "발랄·청량", "밝고 생기가 도는 젊은 여성 톤"),
        GeminiVoiceInfo("Aoede", CharacterGender.FEMALE, "부드럽·자연", "온화하고 우아한 여성 톤"),
        GeminiVoiceInfo("Zephyr", CharacterGender.MALE, "맑음·온화", "순수하고 정중한 소년·청년 톤"),
        GeminiVoiceInfo("Enceladus", CharacterGender.MALE, "인자·중후", "부드럽고 연륜이 묻어나는 장로 톤"),
        GeminiVoiceInfo("Algenib", CharacterGender.MALE, "거칠·중저음", "굵고 투박한 무인·노고수 톤"),
        GeminiVoiceInfo("Umbriel", CharacterGender.MALE, "유쾌·여유", "능글맞고 재치 있는 중년·장로 톤"),
        GeminiVoiceInfo("Sadaltager", CharacterGender.MALE, "냉철·권위", "위압감 있고 지적인 가주·고수 톤"),
        GeminiVoiceInfo("Gacrux", CharacterGender.MALE, "나른·기묘", "성숙하고 서늘한 악역·강자 톤"),
        GeminiVoiceInfo("Zubenelgenubi", CharacterGender.MALE, "영리·느긋", "여유롭고 책사 같은 톤"),
        GeminiVoiceInfo("Achird", CharacterGender.MALE, "성실·친근", "다정하고 성실한 청년 톤"),
        GeminiVoiceInfo("Schedar", CharacterGender.MALE, "담백·균형", "과장 없이 담백한 남성 톤"),
        GeminiVoiceInfo("Algieba", CharacterGender.MALE, "매끄·세련", "부드럽고 세련된 공자 톤"),
        GeminiVoiceInfo("Sadachbia", CharacterGender.MALE, "활기·쾌활", "생기 넘치는 젊은 남성 톤"),
        GeminiVoiceInfo("Achernar", CharacterGender.FEMALE, "부드럽·차분", "차분하고 부드러운 여성 톤"),
        GeminiVoiceInfo("Autonoe", CharacterGender.FEMALE, "밝음·명랑", "명쾌하고 밝은 여성 톤"),
        GeminiVoiceInfo("Erinome", CharacterGender.FEMALE, "명료·지적", "또렷하고 지적인 여성 톤"),
        GeminiVoiceInfo("Laomedeia", CharacterGender.FEMALE, "경쾌·활발", "통통 튀는 발랄한 여성 톤"),
        GeminiVoiceInfo("Callirrhoe", CharacterGender.FEMALE, "여유·온화", "느긋하고 따뜻한 여성 톤"),
        GeminiVoiceInfo("Despina", CharacterGender.FEMALE, "유려·차분", "매끄럽고 고급스러운 여성 톤"),
        GeminiVoiceInfo("Iapetus", CharacterGender.MALE, "명료·단단", "또렷하고 강단 있는 남성 톤"),
        GeminiVoiceInfo("Rasalgethi", CharacterGender.MALE, "설명·지적", "이성적이고 침착한 남성 톤"),
        GeminiVoiceInfo("Alnilam", CharacterGender.MALE, "강직·단호", "곧고 강직한 무인 톤"),
        GeminiVoiceInfo("Pulcherrima", CharacterGender.FEMALE, "당당·적극", "당차고 힘 있는 여성 톤"),
        GeminiVoiceInfo("Vindemiatrix", CharacterGender.FEMALE, "온화·섬세", "다정하고 섬세한 여성 톤"),
        GeminiVoiceInfo("Sulafat", CharacterGender.FEMALE, "따뜻·포근", "따뜻하고 안정적인 여성 톤")
    )

    val defaultCharacters: List<CharacterProfile> = listOf(
        CharacterProfile(
            name = NARRATOR_NAME,
            aliases = listOf("해설", "서술", "나레이션"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "차분하고 몰입감 있는 무협 오디오북 해설자",
            geminiVoice = "Charon",
            openaiVoice = "onyx",
            actingPrompt = "항상 일정한 중저음 남성 오디오북 낭독자. 차분하고 안정적인 속도로 서사를 전달.",
            voiceSeed = 100001,
            androidPitch = 0.96f,
            androidRate = 1.00f,
            colorHex = 0xFF8E8E93,
            isPreset = true
        ),
        CharacterProfile(
            name = "청명",
            aliases = listOf("화산검협", "매화검존", "청명이", "사질 청명"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.YOUNG,
            personality = "능청스럽고 장난기 많으며 거칠지만, 속에는 천하제일 검존의 노회한 패기와 화산에 대한 깊은 애정이 서린 주인공",
            geminiVoice = "Puck",
            openaiVoice = "ash",
            actingPrompt = "항상 일정한 20대 초반 거친 청년 남성 음색. 능청스럽고 경쾌한 리듬에 화산 고수의 패기가 배어나는 톤.",
            voiceSeed = 104729,
            androidPitch = 1.05f,
            androidRate = 1.08f,
            colorHex = 0xFFFF375F,
            isPreset = true
        ),
        CharacterProfile(
            name = "백천",
            aliases = listOf("동룡", "백천 사숙", "백천이", "진동룡"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "품위 있고 진중한 화산의 대사형(사숙), 책임감이 강하지만 청명의 기행에 종종 당황한다",
            geminiVoice = "Orus",
            openaiVoice = "echo",
            actingPrompt = "항상 일정한 20대 중반 단정한 중저음 남성 사형 음색. 또렷하고 품격 있는 발음 유지.",
            voiceSeed = 209311,
            androidPitch = 0.90f,
            androidRate = 0.97f,
            colorHex = 0xFF0A84FF,
            isPreset = true
        ),
        CharacterProfile(
            name = "유이설",
            aliases = listOf("유 사숙", "이설", "유이설이"),
            gender = CharacterGender.FEMALE,
            ageGroup = CharacterAgeGroup.YOUNG,
            personality = "말수가 적고 차갑고 건조하며 감정 표현이 절제되어 있지만 검과 화산에 진심인 냉미녀 검사",
            geminiVoice = "Kore",
            openaiVoice = "sage",
            actingPrompt = "항상 일정한 차갑고 건조한 20대 초반 여성 검사 음색. 감정 기복을 최소화하고 짧고 단호하게 발화.",
            voiceSeed = 314159,
            androidPitch = 1.14f,
            androidRate = 0.93f,
            colorHex = 0xFFBF5AF2,
            isPreset = true
        ),
        CharacterProfile(
            name = "윤종",
            aliases = listOf("윤종 사형", "윤종이", "대사형 윤종"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.YOUNG,
            personality = "성실하고 착하며 동생들을 챙기느라 늘 걱정이 많은 화산의 청자배 대사형",
            geminiVoice = "Achird",
            openaiVoice = "verse",
            actingPrompt = "항상 일정한 다정하고 성실한 20대 초반 청년 남성 음색. 진중하고 따뜻한 말투 유지.",
            voiceSeed = 412903,
            androidPitch = 1.00f,
            androidRate = 1.00f,
            colorHex = 0xFF30D158,
            isPreset = true
        ),
        CharacterProfile(
            name = "조걸",
            aliases = listOf("조걸이", "걸이"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.YOUNG,
            personality = "호쾌하고 다혈질이며 감정 표현이 크고 시끌벅적한 열혈 청년 제자",
            geminiVoice = "Fenrir",
            openaiVoice = "ballad",
            actingPrompt = "항상 일정한 힘차고 호쾌한 열혈 청년 남성 음색. 에너지 넘치고 빠릿한 템포 유지.",
            voiceSeed = 523711,
            androidPitch = 1.07f,
            androidRate = 1.11f,
            colorHex = 0xFFFF9F0A,
            isPreset = true
        ),
        CharacterProfile(
            name = "현종",
            aliases = listOf("장문인", "화산 장문인", "현종 장문인"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ELDER,
            personality = "인자하고 따뜻하며 제자들을 깊이 아끼는 온후한 노년 장문인",
            geminiVoice = "Enceladus",
            openaiVoice = "onyx",
            actingPrompt = "항상 일정한 60대 온후하고 깊이 있는 저음 노인 장문인 음색. 느긋하고 인자한 어조 유지.",
            voiceSeed = 639127,
            androidPitch = 0.77f,
            androidRate = 0.89f,
            colorHex = 0xFFFFD60A,
            isPreset = true
        ),
        CharacterProfile(
            name = "현영",
            aliases = listOf("재경각주", "현영 장로"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ELDER,
            personality = "재정 관리에 철저하고 약삭빠르지만 청명을 유독 아끼는 유쾌한 장로",
            geminiVoice = "Umbriel",
            openaiVoice = "ash",
            actingPrompt = "항상 일정한 유쾌하고 능글맞은 노장로 음색. 경쾌하고 재치 있는 억양 유지.",
            voiceSeed = 741853,
            androidPitch = 0.84f,
            androidRate = 1.03f,
            colorHex = 0xFFE5B84B,
            isPreset = true
        ),
        CharacterProfile(
            name = "현상",
            aliases = listOf("현상 장로"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ELDER,
            personality = "원칙을 중시하고 엄격하지만 화산을 아끼는 강직한 장로",
            geminiVoice = "Algenib",
            openaiVoice = "onyx",
            actingPrompt = "항상 일정한 엄격하고 묵직한 노장로 음색. 강직하고 절제된 톤 유지.",
            voiceSeed = 852319,
            androidPitch = 0.79f,
            androidRate = 0.93f,
            colorHex = 0xFFAC8E68,
            isPreset = true
        ),
        CharacterProfile(
            name = "당소소",
            aliases = listOf("소소", "당소소 사저"),
            gender = CharacterGender.FEMALE,
            ageGroup = CharacterAgeGroup.YOUNG,
            personality = "발랄하고 당차며 사천당가 출신다운 똑 부러진 기개가 있는 소녀 제자",
            geminiVoice = "Leda",
            openaiVoice = "coral",
            actingPrompt = "항상 일정한 밝고 당찬 10대 후반~20대 초반 여성 음색. 경쾌하고 또렷한 발음 유지.",
            voiceSeed = 918273,
            androidPitch = 1.24f,
            androidRate = 1.06f,
            colorHex = 0xFF64D2FF,
            isPreset = true
        ),
        CharacterProfile(
            name = "혜연",
            aliases = listOf("혜연 대사", "혜연 스님"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.YOUNG,
            personality = "순수하고 예의 바르며 소림 출신다운 맑고 정중한 젊은 승려",
            geminiVoice = "Zephyr",
            openaiVoice = "alloy",
            actingPrompt = "항상 일정한 맑고 순수한 젊은 승려 음색. 공손하고 부드러운 어조 유지.",
            voiceSeed = 961241,
            androidPitch = 1.08f,
            androidRate = 0.94f,
            colorHex = 0xFF5AC8FA,
            isPreset = true
        ),
        CharacterProfile(
            name = "당군악",
            aliases = listOf("당가주", "사천당가 가주"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "냉철하고 압도적인 위엄을 지닌 사천당가의 가주",
            geminiVoice = "Sadaltager",
            openaiVoice = "onyx",
            actingPrompt = "항상 일정한 낮고 냉철한 중년 가주 음색. 압도적 위엄과 느린 호흡 유지.",
            voiceSeed = 982451,
            androidPitch = 0.80f,
            androidRate = 0.92f,
            colorHex = 0xFF32ADE6,
            isPreset = true
        ),
        CharacterProfile(
            name = "임소병",
            aliases = listOf("녹림왕"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "능글맞고 영리하며 병약해 보이지만 치밀한 계략을 품은 녹림왕",
            geminiVoice = "Zubenelgenubi",
            openaiVoice = "verse",
            actingPrompt = "항상 일정한 여유롭고 영리한 책사 남성 음색. 느긋하고 능글맞은 말투 유지.",
            voiceSeed = 774123,
            androidPitch = 0.95f,
            androidRate = 1.01f,
            colorHex = 0xFF34C759,
            isPreset = true
        ),
        CharacterProfile(
            name = "장일소",
            aliases = listOf("만인방주", "패군"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "화려하고 나른하지만 서늘한 광기와 압도적 카리스마를 풍기는 만인방주",
            geminiVoice = "Gacrux",
            openaiVoice = "echo",
            actingPrompt = "항상 일정한 나른하고 서늘한 저음 남성 음색. 느릿하면서도 소름 돋는 광기 유지.",
            voiceSeed = 666109,
            androidPitch = 0.86f,
            androidRate = 0.90f,
            colorHex = 0xFFFF453A,
            isPreset = true
        ),
        CharacterProfile(
            name = "백상",
            aliases = listOf("백상 사숙"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "차분하고 이성적이며 행정과 실무에 능한 백자배 제자",
            geminiVoice = "Rasalgethi",
            openaiVoice = "echo",
            actingPrompt = "항상 일정한 차분하고 이성적인 청년 남성 음색. 조리 있고 안정적인 어조 유지.",
            voiceSeed = 515239,
            androidPitch = 0.94f,
            androidRate = 0.99f,
            colorHex = 0xFF5E5CE6,
            isPreset = true
        ),
        CharacterProfile(
            name = "남자 단역",
            aliases = listOf("무인", "제자", "상인", "사내", "행인"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "일반 남성 단역 인물",
            geminiVoice = "Schedar",
            openaiVoice = "alloy",
            actingPrompt = "담백하고 자연스러운 일반 성인 남성 음색.",
            voiceSeed = 111223,
            androidPitch = 0.95f,
            androidRate = 1.00f,
            colorHex = 0xFF8E8E93,
            isPreset = true
        ),
        CharacterProfile(
            name = "여자 단역",
            aliases = listOf("여인", "소녀", "여제자"),
            gender = CharacterGender.FEMALE,
            ageGroup = CharacterAgeGroup.ADULT,
            personality = "일반 여성 단역 인물",
            geminiVoice = "Aoede",
            openaiVoice = "nova",
            actingPrompt = "자연스럽고 또렷한 일반 성인 여성 음색.",
            voiceSeed = 222337,
            androidPitch = 1.18f,
            androidRate = 1.00f,
            colorHex = 0xFFFF6482,
            isPreset = true
        ),
        CharacterProfile(
            name = "노인 단역",
            aliases = listOf("노인", "장로", "노파"),
            gender = CharacterGender.MALE,
            ageGroup = CharacterAgeGroup.ELDER,
            personality = "일반 노년 단역 인물",
            geminiVoice = "Algenib",
            openaiVoice = "onyx",
            actingPrompt = "연륜이 느껴지는 차분하고 묵직한 노인 음색.",
            voiceSeed = 333449,
            androidPitch = 0.80f,
            androidRate = 0.91f,
            colorHex = 0xFFAEAEB2,
            isPreset = true
        )
    )

    private val dynamicColors = listOf(
        0xFF64B5F6, 0xFF81C784, 0xFFFFB74D, 0xFFBA68C8,
        0xFF4DB6AC, 0xFFE57373, 0xFFA1887F, 0xFF90A4AE,
        0xFFF06292, 0xFFAED581, 0xFFFFD54F, 0xFF7986CB
    )

    fun createProfileForNewCharacter(
        name: String,
        gender: CharacterGender,
        ageGroup: CharacterAgeGroup,
        personality: String,
        existingProfiles: Collection<CharacterProfile>
    ): CharacterProfile {
        val usedVoices = existingProfiles.map { it.geminiVoice }.toSet()

        val candidates = when {
            gender == CharacterGender.FEMALE && ageGroup == CharacterAgeGroup.YOUNG ->
                listOf("Laomedeia", "Autonoe", "Leda", "Pulcherrima", "Aoede", "Erinome")
            gender == CharacterGender.FEMALE ->
                listOf("Aoede", "Achernar", "Erinome", "Despina", "Vindemiatrix", "Sulafat", "Callirrhoe")
            ageGroup == CharacterAgeGroup.ELDER ->
                listOf("Algenib", "Enceladus", "Umbriel", "Sadaltager", "Gacrux")
            ageGroup == CharacterAgeGroup.YOUNG ->
                listOf("Sadachbia", "Zephyr", "Fenrir", "Achird", "Algieba", "Puck")
            else ->
                listOf("Iapetus", "Alnilam", "Algieba", "Schedar", "Rasalgethi", "Sadaltager", "Orus")
        }

        val hash = abs(name.hashCode())
        val unusedMatch = candidates.firstOrNull { it !in usedVoices }
        val chosenVoice = unusedMatch ?: candidates[hash % candidates.size]

        val (pitch, rate) = when {
            gender == CharacterGender.FEMALE && ageGroup == CharacterAgeGroup.YOUNG -> 1.20f to 1.04f
            gender == CharacterGender.FEMALE && ageGroup == CharacterAgeGroup.ELDER -> 1.04f to 0.92f
            gender == CharacterGender.FEMALE -> 1.15f to 1.00f
            ageGroup == CharacterAgeGroup.ELDER -> 0.80f to 0.91f
            ageGroup == CharacterAgeGroup.YOUNG -> 1.05f to 1.05f
            else -> {
                val pitchOffset = ((hash % 7) - 3) * 0.03f
                (0.95f + pitchOffset).coerceIn(0.82f, 1.08f) to 1.00f
            }
        }

        val cleanPersonality = personality.ifBlank {
            when (gender) {
                CharacterGender.FEMALE -> "뚜렷한 개성을 지닌 강호의 여성 인물"
                CharacterGender.MALE -> "개성 있는 강호의 무인"
                CharacterGender.UNKNOWN -> "작품에 등장하는 인물"
            }
        }

        val actingPrompt = "항상 일정한 ${cleanPersonality}의 음색과 어조를 유지하세요."
        val color = dynamicColors[hash % dynamicColors.size]
        val openAiVoice = when {
            gender == CharacterGender.FEMALE && ageGroup == CharacterAgeGroup.YOUNG -> listOf("coral", "shimmer", "nova")[hash % 3]
            gender == CharacterGender.FEMALE -> listOf("sage", "nova", "alloy")[hash % 3]
            ageGroup == CharacterAgeGroup.ELDER -> "onyx"
            ageGroup == CharacterAgeGroup.YOUNG -> listOf("ash", "ballad", "verse")[hash % 3]
            else -> listOf("echo", "onyx", "alloy", "ash")[hash % 4]
        }
        val deterministicSeed = 100000 + (hash % 899999)

        return CharacterProfile(
            name = name,
            aliases = emptyList(),
            gender = gender,
            ageGroup = ageGroup,
            personality = cleanPersonality,
            geminiVoice = chosenVoice,
            openaiVoice = openAiVoice,
            actingPrompt = actingPrompt,
            voiceSeed = deterministicSeed,
            androidPitch = pitch,
            androidRate = rate,
            colorHex = color,
            isPreset = false
        )
    }
}

object SampleMountHuaText {
    const val TITLE = "화산낭독 체험 샘플 (화산 연무장의 아침)"
    val CONTENT = """
제 1 화 화산 연무장의 아침

이른 새벽, 화산의 연무장에는 아직 차가운 산안개가 낮게 깔려 있었다. 매화나무 가지 끝에서 떨어진 이슬이 돌바닥 위로 톡 소리를 내며 부서졌다.

"어이, 사형들! 아직도 목검 하나 제대로 못 휘두르고 헛바람만 잡고 있으면 어쩌자는 거야?"

청명이 호리병을 허리에 매단 채 씩 웃으며 연무장 한가운데로 걸어 나왔다. 눈꼬리가 능청스럽게 휘어졌지만, 손에 들린 매화검에서는 예사롭지 않은 기운이 서려 있었다.

"청명아. 제발 아침부터 소란 좀 피우지 마라. 이제 막 토납을 마친 참이다."

백천이 미간을 살짝 찌푸리며 한숨을 내쉬었다. 반듯하게 뻗은 어깨와 차분한 목소리는 영락없는 화산의 기둥이었지만, 청명 앞에서는 늘 평정심이 흔들리곤 했다.

"크하하! 사숙, 저 녀석 말은 들을 것도 없어요! 오늘은 내가 꼭 청명이 코를 납작하게 눌러 주고 말 테니까!"

조걸이 목검을 번쩍 치켜들며 호기롭게 외쳤다. 그 옆에서 윤종이 식은땀을 흘리며 조걸의 소매를 잡아끌었다.

"걸아, 제발 참아라. 어제도 그렇게 덤볐다가 저녁밥도 못 먹고 뻗었잖느냐."

"시끄러워, 대사형! 어제는 발이 살짝 미끄러진 것뿐이야!"

그때, 연무장 구석에서 말없이 검을 닦고 있던 유이설이 천천히 고개를 들었다. 차갑고 맑은 시선이 청명과 조걸을 번갈아 훑었다.

"시끄럽다. 검이나 뽑아."

짧고 단호한 한마디에 연무장의 소란이 순식간에 잦아들었다.

'저 사저님은 진짜 말수가 적으시단 말이지. 그래도 검 하나는 기가 막히단 말이야.'

청명이 속으로 피식 웃으며 목검을 어깨에 툭 걸쳤다.

"좋지! 그럼 오늘은 사숙부터 사저, 대사형까지 전부 한꺼번에 덤벼 보시지! 화산의 매화가 얼마나 매서운지 제대로 보여 줄 테니까."

제 2 화 장문인의 미소

잠시 뒤, 연무장 위쪽 누각에서 내려다보던 현종이 흰 수염을 쓰다듬으며 빙그레 미소를 지었다.

"허허, 저 아이들 기운이 날로 커지는구나. 화산에 다시 봄이 오는 소리가 들리는 듯해."

옆에 서 있던 현영이 눈을 반짝이며 고개를 끄덕였다.

"장문인, 봄도 좋지만 저 녀석들이 부숴 먹는 목검 값이 만만치 않습니다요. 그래도 우리 청명이가 제자들을 저렇게 단련시켜 놓으니, 돈이 아깝지는 않구먼요."

"허허, 현영 사제가 돈이 안 아깝다고 할 정도면 정말 천지가 개벽할 일이군."

장문인의 온화한 웃음소리가 화산의 아침 바람을 타고 멀리 퍼져 나갔다. 아래 연무장에서는 여전히 청명의 호통과 조걸의 비명이 뒤섞이며 힘찬 검풍이 일고 있었다.
""".trimIndent()
}
