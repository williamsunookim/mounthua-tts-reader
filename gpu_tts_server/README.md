# 화산낭독 집 GPU 감정 TTS 서버 (Qwen3-TTS)

집 PC의 NVIDIA GPU(RTX 4060 Ti 등)에서 **완전 무료(0원)·무제한**으로 한국어 감정 연기 TTS(`Qwen3-TTS CustomVoice`)를 구동해 갤럭시 S23 Ultra의 `화산낭독` 앱으로 스트리밍하는 로컬 서버입니다.

## 서버 켜기
- **자동 모드 (추천)**: `start_server.bat` 더블 클릭 (여유 VRAM 5.2GB 이상이면 `1.7B`, 미만이면 `0.6B` 자동 로드)
- **최고 감정 연기 강제**: `start_server_1.7b.bat` 더블 클릭
- **초고속 실시간 모드**: `start_server_0.6b.bat` 더블 클릭

## 서버 끄기
- 방법 1: 열려 있는 서버 검은 창(CMD)에서 `Ctrl + C`를 누르거나 창 우측 상단 `X` 버튼으로 닫기
- 방법 2: 백그라운드로 켜져 있는 경우 `stop_server.bat` 더블 클릭

## 밖에서도 연결하고 싶다면 (선택)
- PC와 갤럭시 S23 Ultra에 [Tailscale](https://tailscale.com/)을 설치하면 외부 LTE/5G에서도 `http://100.x.x.x:8088`로 안전하게 집 GPU에 연결됩니다.
