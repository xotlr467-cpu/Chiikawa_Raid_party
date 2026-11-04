@echo off
rem Starts the console client directly so its text follows this terminal. Usage: run-client.bat [host] [port]
setlocal
call "%~dp0gradlew.bat" -q --console=plain -p "%~dp0." :client:installDist || exit /b 1
call "%~dp0client\build\install\client\bin\client.bat" %*
