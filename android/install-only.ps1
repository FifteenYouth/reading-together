$ErrorActionPreference = "Stop"

# 强制读取 E 盘 adb 授权密钥与工具路径
$env:ANDROID_USER_HOME = "E:\AndroidDev\.android"
$adb = "E:\AndroidDev\sdk\platform-tools\adb.exe"
if (-not (Test-Path -LiteralPath $adb)) {
    Write-Host "[错误] 未找到 adb：$adb" -ForegroundColor Red
    exit 1
}

$scriptDir = $PSScriptRoot
$previewApk = Join-Path $scriptDir "app\build\outputs\apk\preview\app-preview.apk"
$debugApk = Join-Path $scriptDir "app\build\outputs\apk\debug\app-debug.apk"
$candidates = @($previewApk, $debugApk) | Where-Object { Test-Path -LiteralPath $_ } | ForEach-Object { Get-Item -LiteralPath $_ } | Sort-Object LastWriteTime -Descending
$apkItem = $candidates | Select-Object -First 1
$apk = if ($apkItem) { $apkItem.FullName } else { $null }

if (-not $apk) {
    Write-Host "[错误] 未找到已编译的 APK，请先双击「双击编译并安装.bat」。" -ForegroundColor Red
    exit 1
}

Write-Host "[Verso] 正在检测已连接的安卓手机..." -ForegroundColor Cyan
$lines = & $adb devices
$serial = $lines | ForEach-Object {
    if ($_ -match "^(\S+)\s+device$") { $Matches[1] }
} | Select-Object -First 1

if (-not $serial) {
    Write-Host "[提示] 未检测到已授权的安卓真机。" -ForegroundColor Yellow
    Write-Host "请确认：1) 数据线已插牢并设为「传输文件」；2) 已开启 USB 调试并允许授权。" -ForegroundColor Gray
    Write-Host "当前 adb devices 输出：" -ForegroundColor Gray
    $lines | ForEach-Object { Write-Host "  $_" -ForegroundColor Gray }
    exit 1
}

Write-Host "[Verso] 已识别真机：$serial" -ForegroundColor Green
Write-Host "[Verso] 正在推送最新 APK：$apk（编译于 $($apkItem.LastWriteTime.ToString('yyyy-MM-dd HH:mm:ss'))）" -ForegroundColor Cyan
Write-Host "       （如手机屏幕弹出确认框，请保持亮屏并点击「继续安装」）" -ForegroundColor Yellow

& $adb -s $serial install -r -t -d $apk
if ($LASTEXITCODE -ne 0) {
    Write-Host "[失败] 安装未完成（若提示 User rejected permissions，请亮屏后重新双击）。" -ForegroundColor Red
    exit $LASTEXITCODE
}

Write-Host "[Verso] 安装成功，正在自动启动..." -ForegroundColor Green
# AGP writes the actual package ID beside each variant APK. Do not open the user's
# production library after installing a separately signed, isolated acceptance build.
$manifest = Join-Path $apkItem.DirectoryName "output-metadata.json"
$appId = "com.readingtogether.reader"
if (Test-Path -LiteralPath $manifest) {
    $candidateId = (Get-Content -Raw -LiteralPath $manifest | ConvertFrom-Json).applicationId
    if ($candidateId -in @("com.readingtogether.reader", "com.readingtogether.reader.preview")) {
        $appId = $candidateId
    } else { throw "Unexpected APK application ID: $candidateId" }
}
& $adb -s $serial shell am start -n "$appId/com.readingtogether.reader.MainActivity" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "Could not launch $appId" }
Write-Host "[完成] 已在手机上拉起「Verso」！返回桌面即可查看新图标。" -ForegroundColor Green
