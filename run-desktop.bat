@echo off
cd /d "%~dp0"
echo Starting Jimbo Desktop...
call gradlew.bat :apps:desktopApp:run --console=plain
if errorlevel 1 pause
