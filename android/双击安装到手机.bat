@echo off
chcp 65001 >nul
title Dengye Reader - Install APK
set "SCRIPT_DIR=%~dp0"
where pwsh >nul 2>nul
if %errorlevel%==0 (
  pwsh -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT_DIR%install-only.ps1"
) else (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT_DIR%install-only.ps1"
)
echo.
pause
