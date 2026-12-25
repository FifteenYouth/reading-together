@echo off
chcp 65001 >nul
title Dengye Reader - Build & Install
set "SCRIPT_DIR=%~dp0"
where pwsh >nul 2>nul
if %errorlevel%==0 (
  pwsh -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT_DIR%run-android.ps1" -Task assemblePreview -Install
) else (
  powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT_DIR%run-android.ps1" -Task assemblePreview -Install
)
echo.
pause
