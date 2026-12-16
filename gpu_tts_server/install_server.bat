@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

echo ============================================================
echo   화산낭독 집 GPU 감정 TTS 서버 원클릭 설치 (Qwen3-TTS)
echo ============================================================
echo.

echo [1/5] NVIDIA GPU 확인 중...
nvidia-smi --query-gpu=name,memory.total --format=csv,noheader 2>nul
if errorlevel 1 (
    echo [경고] nvidia-smi를 찾을 수 없습니다. NVIDIA 드라이버가 설치되어 있는지 확인하세요.
)
echo.

echo [2/5] uv 패키지 매니저 확인 중...
set "UV_EXE=uv"
where uv >nul 2>&1
if errorlevel 1 (
    if exist "%USERPROFILE%\.local\bin\uv.exe" (
        set "UV_EXE=%USERPROFILE%\.local\bin\uv.exe"
    ) else (
        echo uv가 없어 자동 설치합니다...
        powershell -NoProfile -ExecutionPolicy Bypass -Command "irm https://astral.sh/uv/install.ps1 | iex"
        if exist "%USERPROFILE%\.local\bin\uv.exe" (
            set "UV_EXE=%USERPROFILE%\.local\bin\uv.exe"
        ) else if exist "%USERPROFILE%\.cargo\bin\uv.exe" (
            set "UV_EXE=%USERPROFILE%\.cargo\bin\uv.exe"
        )
    )
)
echo 사용 uv: %UV_EXE%
echo.

echo [3/5] Python 3.12 가상환경(.venv) 생성 중...
if not exist ".venv\Scripts\python.exe" (
    "%UV_EXE%" venv --python 3.12 .venv
    if errorlevel 1 (
        echo [오류] Python 3.12 가상환경 생성에 실패했습니다.
        pause
        exit /b 1
    )
)
echo.

echo [4/5] PyTorch CUDA 및 Qwen3-TTS 설치 중 (최초 1회 약 3~5분 소요)...
"%UV_EXE%" pip install --python .venv\Scripts\python.exe torch torchaudio --index-url https://download.pytorch.org/whl/cu126
if errorlevel 1 (
    echo cu126 실패 -> cu124 휠로 재시도합니다...
    "%UV_EXE%" pip install --python .venv\Scripts\python.exe torch torchaudio --index-url https://download.pytorch.org/whl/cu124
    if errorlevel 1 (
        echo [오류] PyTorch CUDA 설치에 실패했습니다.
        pause
        exit /b 1
    )
)

"%UV_EXE%" pip install --python .venv\Scripts\python.exe faster-qwen3-tts "transformers==5.15.1" fastapi "uvicorn[standard]" soundfile numpy
if errorlevel 1 (
    echo [오류] faster-qwen3-tts 및 서버 패키지 설치에 실패했습니다.
    pause
    exit /b 1
)
echo.

echo [5/5] CUDA 동작 확인 및 방화벽 포트 8088 설정...
.venv\Scripts\python.exe -c "import torch, faster_qwen3_tts; print('Torch:', torch.__version__, '| CUDA:', torch.cuda.is_available(), '| GPU:', torch.cuda.get_device_name(0) if torch.cuda.is_available() else 'CPU', '| FasterQwen3TTS OK')"

netsh advfirewall firewall show rule name="MountHua GPU TTS Server 8088" >nul 2>&1
if errorlevel 1 (
    netsh advfirewall firewall add rule name="MountHua GPU TTS Server 8088" dir=in action=allow protocol=TCP localport=8088 >nul 2>&1
    if errorlevel 1 (
        echo [안내] 방화벽 자동 등록에는 관리자 권한이 필요합니다. start_server.bat 실행 시 방화벽 팝업에서 [허용]을 눌러 주세요.
    ) else (
        echo 방화벽 TCP 8088 포트 허용 완료!
    )
) else (
    echo 방화벽 TCP 8088 규칙이 이미 등록되어 있습니다.
)

echo.
echo ============================================================
echo   설치가 모두 완료되었습니다!
echo.
echo   다음 단계:
echo   1) Fish 사용 시 install_fish.bat 실행 후 start_server.bat 실행
echo   2) 외부망(LTE/5G) 접속용으로 이 PC와 갤럭시에 Tailscale 설치
echo   3) 갤럭시 화산낭독 앱 [설정 -> 집 GPU]에 http://100.x.x.x:8088 입력
echo ============================================================
pause
