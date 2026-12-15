# 화산낭독 집 GPU 감정 TTS 서버 (Qwen3-TTS)

집 PC의 NVIDIA GPU(RTX 4060 Ti 등)에서 **완전 무료(0원)·무제한**으로 한국어 감정 연기 TTS(`Qwen3-TTS CustomVoice`)를 구동해 갤럭시 S23 Ultra의 `화산낭독` 앱으로 스트리밍하는 로컬 서버입니다.

## 실행 방법

1. `start_server.bat` 더블 클릭 (여유 VRAM이 5.2GB 이상이면 자동으로 최고 감정 품질 `1.7B-CustomVoice`, 그 미만이면 가벼운 `0.6B-CustomVoice` 로드)
2. 최고 감정 품질을 강제하려면 다른 GPU 프로그램을 닫고 `start_server_1.7b.bat` 실행
3. 콘솔에 표시된 `http://<PC-IP>:8088` 주소를 갤럭시 S23 Ultra `화산낭독` 앱의 **설정 → 집 GPU (감정 TTS)** 에 입력 후 **연결 테스트**

## 밖에서도 연결하고 싶다면 (선택)
- PC와 갤럭시 S23 Ultra에 [Tailscale](https://tailscale.com/)을 설치하면 외부 LTE/5G에서도 `http://100.x.x.x:8088`로 안전하게 집 GPU에 연결됩니다.
