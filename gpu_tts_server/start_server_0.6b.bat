@echo off
chcp 65001 >nul
cd /d "%~dp0"
set QWEN_TTS_MODEL=0.6b
set PORT=8088
echo [화산낭독] 집 GPU 감정 TTS 서버 (초고속 실시간 0.6B 모드)를 시작합니다...
.venv\Scripts\python.exe server.py
pause
