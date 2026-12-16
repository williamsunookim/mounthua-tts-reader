## 화산낭독 3.0 · Fish S2 Pro

집 GPU의 기본 모델은 Fish S2 Pro Q4_K입니다. 설정 → 음성 합성 → 집 GPU에서 Qwen3로 전환할 수 있습니다. 기기 TTS를 선택해 둔 경우에는 기존 설정을 유지합니다.

1. PC 서버를 종료하고 MountHuaServer-v3.0.0.zip 속 gpu_tts_server 폴더를 기존 폴더에 병합하세요. 기존 .venv, models, cache는 유지하세요.
2. 새 PC에서는 install_server.bat을 먼저 실행하세요. Fish를 처음 설치할 때는 [이용 조건](https://huggingface.co/fishaudio/s2-pro/blob/main/LICENSE.md)을 확인하고 install_fish.bat을 실행하세요. Windows x64 및 NVIDIA CUDA 환경에서 약 5.5GB를 다운로드합니다. 상업적 사용에는 별도 라이선스가 필요합니다.
3. start_server.bat을 실행하고 APK를 설치한 뒤 앱 설정에서 서버 주소와 연결 상태를 확인하세요. 공개 인터넷에 서버 포트를 노출하지 마세요.

첨부된 preview.wav는 Fish로 합성한 창작 예문입니다. 나레이션은 고정 남성 음성이고 대사는 감정에 맞춰 연기합니다. 기준 음성 9개를 인물별로 고정 배정해 일부 인물은 같은 음색을 공유합니다. 처음 합성할 때 문장마다 모델을 로드하므로 화 단위 사전 생성을 권장합니다. 재생성한 음성은 엔진별로 캐시합니다.

APK는 디버그 서명 빌드입니다. 이전 설치본과 서명이 다르면 덮어쓰기가 불가능합니다. 앱을 삭제하면 저장 데이터도 지워지니 주의하세요.

## 서버 동작

- Fish 요청은 /v1/tts/fish, Qwen 요청은 기존 /v1/tts 경로를 사용합니다. /health의 fish_ready는 GPU와 파일 존재 여부를 확인합니다.
- [audio.cpp](https://github.com/0xShug0/audio.cpp) CUDA 12.4와 [S2 Pro Q4_K](https://huggingface.co/abhinand/Fish-Audio-S2-Pro-Q4_K-GGUF-audiocpp)를 별도로 내려받아 SHA-256을 검증합니다. 모델 가중치는 ZIP에 포함하지 않습니다.
- voices 폴더의 기준 음성은 Qwen3-TTS 1.7B CustomVoice로 합성했습니다. Fish는 감정과 독백 태그를 사용하며 자유 형식 연기 지시는 Qwen에만 전달됩니다.
- Qwen은 처음 요청할 때 로드됩니다. start_server_1.7b.bat과 start_server_0.6b.bat은 Qwen 크기만 지정합니다.
- 서버를 종료한 뒤 PowerShell에서 ` .\.venv\Scripts\python.exe preview.py`를 실행하면 preview.wav를 새로 만듭니다. 두 모델 설치 후 check_engines.py로 전환과 캐시를 검사할 수 있습니다.

## 외부망(LTE/5G · 먼 곳)에서 접속하기 (Tailscale 추천)
1. 3080 PC 전원 설정에서 **절전 모드: 안 함**으로 설정
2. 3080 PC와 갤럭시 S23 Ultra에 [Tailscale](https://tailscale.com/) 설치 후 **같은 계정**으로 로그인
3. 갤럭시 `화산낭독` 앱 **설정 → 집 GPU**에 PC의 Tailscale IP(`http://100.x.x.x:8088`) 입력 후 **연결 테스트**
