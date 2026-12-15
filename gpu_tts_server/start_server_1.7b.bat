@echo off
chcp 65001 >nul
cd /d "%~dp0"
set QWEN_TTS_MODEL=1.7b
set PORT=8088
echo [화산낭독] 집 GPU 감정 TTS 서버 (최고 감정 품질 1.7B 강제 모드)를 시작합니다...
.venv\Scripts\python.exe server.py
pause
