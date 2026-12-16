# 화산낭독 집 GPU 감정 TTS 서버 (Qwen3-TTS)

## 한국어 낭독 미리 듣기

서버를 종료한 뒤 이 폴더에서 PowerShell로 `.\.venv\Scripts\python.exe preview.py`를 실행하면 나레이션과 속삭이는 대사를 한 파일로 합쳐 `preview.wav`에 저장합니다. 기존 미리 듣기 파일은 덮어씁니다.

새 음성은 문장마다 음량을 조절하고 처음과 끝 5ms에 페이드를 적용합니다. 나레이션에는 한국어 발음과 호흡을 위한 고정 연기 지시를 사용합니다. 변경 사항을 적용하려면 PC 서버를 다시 시작하고 앱을 업데이트하세요. 기존 앱에서는 이미 저장된 문장을 재녹음해야 새 음성이 들립니다.

집 PC의 NVIDIA GPU(RTX 3080 / 4060 Ti 등)에서 **완전 무료(0원)·무제한**으로 한국어 감정 연기 TTS(`Qwen3-TTS CustomVoice`)를 구동해 갤럭시 S23 Ultra의 `화산낭독` 앱으로 스트리밍하는 로컬 서버입니다.

## 새 PC(예: RTX 3080) 3단계 원클릭 설치
1. 저장소 다운로드:
   ```bash
   git clone https://github.com/williamsunookim/mounthua-tts-reader.git
   ```
2. `gpu_tts_server\install_server.bat` 더블 클릭 *(관리자 권한 실행 시 방화벽 8088 자동 허용, `uv` + Python 3.12 + PyTorch CUDA + `qwen-tts` 자동 설치)*
3. `gpu_tts_server\start_server.bat` 더블 클릭 *(최초 1회 `Qwen3-TTS-12Hz-1.7B-CustomVoice` 자동 다운로드 후 서버 시작)*

## 서버 켜기 / 끄기
- **켜기**:
  - `start_server.bat` — 자동 모드 *(여유 VRAM 5.2GB 이상이면 `1.7B`, 미만이면 `0.6B` 자동 로드)*
  - `start_server_1.7b.bat` — `1.7B` 최고 감정 연기 강제
  - `start_server_0.6b.bat` — `0.6B` 초고속 실시간 강제
- **끄기**:
  - 터미널 창에서 `Ctrl + C` 또는 `X` 닫기, 또는 `stop_server.bat` 더블 클릭

## 외부망(LTE/5G · 먼 곳)에서 접속하기 (Tailscale 추천)
1. 3080 PC 전원 설정에서 **절전 모드: 안 함**으로 설정
2. 3080 PC와 갤럭시 S23 Ultra에 [Tailscale](https://tailscale.com/) 설치 후 **같은 계정**으로 로그인
3. 갤럭시 `화산낭독` 앱 **설정 → 집 GPU**에 PC의 Tailscale IP(`http://100.x.x.x:8088`) 입력 후 **연결 테스트**
