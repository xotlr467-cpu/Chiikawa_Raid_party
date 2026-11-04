@echo off
rem Starts the game server directly so its text follows this terminal. Usage: run-server.bat [port]
setlocal
call "%~dp0gradlew.bat" -q --console=plain -p "%~dp0." :server:installDist || exit /b 1
call "%~dp0server\build\install\server\bin\server.bat" %*
