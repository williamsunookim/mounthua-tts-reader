@echo off
chcp 65001 >nul
cd /d "%~dp0"
set QWEN_TTS_MODEL=auto
set PORT=8088
echo [화산낭독] 집 GPU 감정 TTS 서버를 시작합니다 (자동 VRAM 감지: 여유 5.2GB 이상이면 1.7B, 미만이면 0.6B)...
.venv\Scripts\python.exe server.py
pause
