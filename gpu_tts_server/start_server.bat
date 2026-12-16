@echo off
chcp 65001 >nul
cd /d "%~dp0"
set QWEN_TTS_MODEL=auto
set PORT=8088
echo [화산낭독] Fish S2 Pro / Qwen3 GPU TTS 서버를 시작합니다...
.venv\Scripts\python.exe server.py
pause
