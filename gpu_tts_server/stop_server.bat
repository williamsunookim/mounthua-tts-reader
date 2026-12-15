@echo off
chcp 65001 >nul
echo [화산낭독] 실행 중인 집 GPU 감정 TTS 서버(포트 8088)를 종료합니다...
powershell -NoProfile -Command "$procs = Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*gpu_tts_server*server.py*' }; if ($procs) { foreach ($p in $procs) { Stop-Process -Id $p.ProcessId -Force; Write-Host ('종료 완료: PID ' + $p.ProcessId) } } else { Write-Host '실행 중인 GPU TTS 서버가 없습니다.' }"
pause
