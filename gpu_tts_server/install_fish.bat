@echo off
cd /d "%~dp0"
echo Fish S2 Pro - non-commercial use only without a separate license.
echo https://huggingface.co/fishaudio/s2-pro/blob/main/LICENSE.md
if not exist .venv\Scripts\python.exe (
    echo Run install_server.bat first.
    pause
    exit /b 1
)
.venv\Scripts\python.exe install_fish.py
if errorlevel 1 echo Fish setup failed.
pause
