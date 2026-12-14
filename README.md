# 화산낭독 v2.1.0 (Mount Hua AI Multi-Voice TTS Reader)

## 로컬 AI 음성 시작하기

설정 → 음성 합성 → **로컬 AI**에서 [Supertonic 2 이용 조건](https://huggingface.co/Supertone/supertonic-2/blob/75e6727618a02f323c720cba9478152d4bc16ca4/LICENSE)을 확인하고 모델을 설치하세요. 새 설치의 기본값은 로컬 AI이며 기존에 저장한 엔진 선택은 유지합니다.

- 최초 1회 [공식 저장소](https://huggingface.co/Supertone/supertonic-2)에서 약 267 MB를 내려받고 파일마다 SHA-256을 검사합니다. 설치 후 음성 합성은 ONNX Runtime으로 기기에서 실행합니다.
- 나레이션은 M1, 다른 인물은 성별과 고정 시드에 따라 나머지 9개 음색을 배정합니다. 여러 인물이 같은 음색을 쓸 수 있습니다. 최근 음성은 최대 600 MB 캐시에 보관합니다.
- **감정 대사만 Gemini 사용**은 기본적으로 꺼져 있습니다. 켜고 키를 등록하면 분노·슬픔·긴박 대사의 합성 요청을 Google에 전송하며 요금이 발생할 수 있습니다. 실패 시 로컬 합성을 시도합니다.
- 화자 분석은 별도의 온라인 기능입니다. 완전히 오프라인으로 이용하려면 자동 분석과 감정 대사 Gemini 옵션을 끄세요. 모델 설치 전이나 합성 오류 때는 자동 전환 설정에 따라 Android TTS를 사용합니다.

`.txt` 형식의 **화산귀환** 등 장편 무협·웹소설(1,000화 이상 대용량 포함)을 인물별 성격과 감정에 맞춰 서로 다른 목소리로 낭독해 주는 네이티브 안드로이드 앱입니다. (갤럭시 S23 Ultra 최적화 · Apple HIG / iOS 디자인 스타일)

## v2.0.0 주요 업그레이드

- **「ChatGPT로 로그인」 (Sign in with ChatGPT · OAuth 2.0 + PKCE)**:
  - ChatGPT Plus / Pro 유료 계정으로 로그인(Chrome Custom Tabs)해 기존 구독 플랜 한도로 화자·성격 분석 LLM(`POST /v1/responses`)을 사용할 수 있습니다. (Gemini API 키 방식과 설정에서 자유롭게 전환 가능)
- **1,000화 대용량 보호 — 1화 단위 지연(Lazy) LLM 개입**:
  - `.txt` 불러오기 시점에는 **LLM 호출 0회** (로컬 스트리밍 파서가 수 초 만에 전체 화를 SQLite DB에 분할 저장).
  - 실제로 열어 보는 **딱 1화만** LLM이 분석하고(1화당 50문장 청크 = 보통 1~2회 호출, 해당 화에 등장하는 관련 인물만 프롬프트에 포함), 결과를 SQLite DB에 영구 저장해 재열람 시 LLM을 다시 호출하지 않습니다.
- **LLM TTS 음색 일관성 잠금 (Voice Consistency Lock)**:
  - **영구 오디오 볼트 (`filesDir/tts_vault`, 최대 600 MB)**: 한 번 생성된 문장 WAV를 영구 저장해 일시정지·재개·다시 듣기 시 100% 동일한 음성을 0비용으로 재생.
  - **캐릭터별 고정 `seed` + 저온 `temperature` (`0.15`)**: Gemini TTS(`gemini-3.8-flash-tts` / `gemini-3.8-flash-lite-tts`) 호출 시 인물별 고유 시드와 낮은 온도를 고정해 문장 간 음색 흔들림을 최소화.
  - **불변 성우 규격 카드 + 10종 정규화 감정**: 매 문장 성격 서술이 흔들리지 않도록 고정 성우 프로필 + 10가지 표준 감정 태그만 결합.
  - **개별 문장 재녹음 (Re-take)**: 낭독실에서 특정 문장을 길게 눌러 그 한 문장만 새로 녹음 가능.
- **iPhone / Apple HIG 디자인 철학 UI**:
  - OLED 순수 블랙 다크 모드 & iOS 그룹 라이트 모드, Large Navigation Titles, Inset Grouped 설정/인물 리스트, Apple Books 스타일 낭독실, Apple Music 스타일 플로팅 미니 플레이어.
- **안정적인 재생 / 일시정지 (Media3 포그라운드 서비스)**:
  - 모든 TTS 엔진(Gemini / OpenAI / 안드로이드 내장)을 단일 ExoPlayer WAV 파이프라인으로 통합해 문장 중간 즉시 정지·재개, 잠금화면·알림창·갤럭시 버즈 제어, 이어폰 분리 자동 멈춤, 취침 타이머 지원.

## 갤럭시 S23 Ultra 설치 방법

1. [GitHub Releases](../../releases)에서 최신 `MountHuaTtsReader-v2.0.0.apk`를 다운로드해 설치합니다.
2. **설정** 탭에서 **「ChatGPT로 로그인」**을 진행하거나 **Gemini API 키**를 입력합니다.
3. **설정 → 갤럭시 S23 Ultra 백그라운드 최적화 → 배터리 최적화 해제**에서 `화산낭독`을 **제한 없음**으로 설정해 두면 화면 꺼짐 상태에서도 안정적으로 재생됩니다.
