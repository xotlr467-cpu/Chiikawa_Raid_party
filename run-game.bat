@echo off
rem Starts the JavaFX game window from the installed client. Usage: run-game.bat
setlocal
call "%~dp0gradlew.bat" -q --console=plain -p "%~dp0." :client:installDist || exit /b 1
call "%~dp0client\build\install\client\bin\game.bat" %*
