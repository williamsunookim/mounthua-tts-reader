@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

echo [화산낭독] Faster Qwen3-TTS (CUDA Graphs 4~6배 가속) 패치를 적용합니다...
set "UV_EXE=uv"
where uv >nul 2>&1
if errorlevel 1 (
    if exist "%USERPROFILE%\.local\bin\uv.exe" set "UV_EXE=%USERPROFILE%\.local\bin\uv.exe"
)

"%UV_EXE%" pip install --python .venv\Scripts\python.exe faster-qwen3-tts "transformers==5.15.1"
if errorlevel 1 (
    echo [오류] 패치 설치에 실패했습니다.
    pause
    exit /b 1
)

echo.
echo [완료] CUDA Graph 가속 패치 완료! 이제 start_server.bat를 실행하세요.
pause
