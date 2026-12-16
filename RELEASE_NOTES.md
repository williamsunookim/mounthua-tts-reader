## 화산낭독 3.0 · Fish S2 Pro

집 GPU의 기본 모델은 Fish S2 Pro Q4_K입니다. 설정 → 음성 합성 → 집 GPU에서 Qwen3로 전환할 수 있습니다. 기기 TTS를 선택해 둔 경우에는 기존 설정을 유지합니다.

1. PC 서버를 종료하고 MountHuaServer-v3.0.0.zip 속 gpu_tts_server 폴더를 기존 폴더에 병합하세요. 기존 .venv, models, cache는 유지하세요.
2. 새 PC에서는 install_server.bat을 먼저 실행하세요. Fish를 처음 설치할 때는 [이용 조건](https://huggingface.co/fishaudio/s2-pro/blob/main/LICENSE.md)을 확인하고 install_fish.bat을 실행하세요. Windows x64 및 NVIDIA CUDA 환경에서 약 5.5GB를 다운로드합니다. 상업적 사용에는 별도 라이선스가 필요합니다.
3. start_server.bat을 실행하고 APK를 설치한 뒤 앱 설정에서 서버 주소와 연결 상태를 확인하세요. 공개 인터넷에 서버 포트를 노출하지 마세요.

첨부된 preview.wav는 Fish로 합성한 창작 예문입니다. 나레이션은 고정 남성 음성이고 대사는 감정에 맞춰 연기합니다. 기준 음성 9개를 인물별로 고정 배정해 일부 인물은 같은 음색을 공유합니다. 처음 합성할 때 문장마다 모델을 로드하므로 화 단위 사전 생성을 권장합니다. 재생성한 음성은 엔진별로 캐시합니다.

APK는 디버그 서명 빌드입니다. 이전 설치본과 서명이 다르면 덮어쓰기가 불가능합니다. 앱을 삭제하면 저장 데이터도 지워지니 주의하세요.
