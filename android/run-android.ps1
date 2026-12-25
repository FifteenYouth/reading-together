param(
    [string]$Task = "assembleDebug",
    [switch]$Install,
    [switch]$UseProxy,
    [switch]$IsolatedPreview
)

$ErrorActionPreference = "Stop"

# 强制全部工具与缓存锁定在 E 盘，保护 C 盘空间
$base = "E:\AndroidDev"
$env:JAVA_HOME = "$base\jdk-21"
$env:ANDROID_HOME = "$base\sdk"
$env:ANDROID_SDK_ROOT = "$base\sdk"
$env:ANDROID_USER_HOME = "$base\.android"
$env:GRADLE_USER_HOME = "$base\gradle-home"
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:ANDROID_HOME\cmdline-tools\latest\bin;$env:PATH"

$androidDir = $PSScriptRoot
Push-Location $androidDir
try {
    $gradleArgs = @($Task, "--no-daemon")

    if ($IsolatedPreview) {
        if ($Task -notmatch "Preview") { throw "-IsolatedPreview requires a preview task (e.g. assemblePreview)." }
        $gradleArgs += "-PisolatedPreview=true"
    }

    # 默认直连国内高速镜像（settings.gradle.kts）；如需走本地代理可加 -UseProxy
    if ($UseProxy) {
        $proxyPort = $null
        if (Test-NetConnection -ComputerName 127.0.0.1 -Port 7890 -InformationLevel Quiet -WarningAction SilentlyContinue) {
            $proxyPort = 7890
        } elseif (Test-NetConnection -ComputerName 127.0.0.1 -Port 7897 -InformationLevel Quiet -WarningAction SilentlyContinue) {
            $proxyPort = 7897
        }
        if ($proxyPort) {
            Write-Host "[run-android] Using local proxy 127.0.0.1:$proxyPort" -ForegroundColor DarkGray
            $gradleArgs += @(
                "-Dhttp.proxyHost=127.0.0.1", "-Dhttp.proxyPort=$proxyPort",
                "-Dhttps.proxyHost=127.0.0.1", "-Dhttps.proxyPort=$proxyPort",
                "-Dhttp.nonProxyHosts=localhost|127.0.0.1|*.aliyun.com|*.tencent.com"
            )
        }
    }

    & ".\gradlew.bat" @gradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle task '$Task' failed with exit code $LASTEXITCODE"
    }

    if ($Install) {
        $variant = if ($Task -match "Preview") { "preview" } elseif ($Task -match "Release") { "release" } else { "debug" }
        $apk = Join-Path $androidDir "app\build\outputs\apk\$variant\app-$variant.apk"
        if (-not (Test-Path $apk)) {
            throw "APK not found: $apk"
        }
        $adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
        $serial = (& $adb devices | ForEach-Object {
            if ($_ -match "^(\S+)\s+device$") { $Matches[1] }
        } | Select-Object -First 1)
        if (-not $serial) {
            throw "No authorized Android device detected. Enable USB debugging and replug your phone."
        }
        Write-Host "[run-android] Installing $apk to $serial ..." -ForegroundColor Cyan
        & $adb -s $serial install -r -t $apk
        if ($LASTEXITCODE -ne 0) { throw "adb install failed." }
        $appId = if ($IsolatedPreview) { "com.readingtogether.reader.preview" } else { "com.readingtogether.reader" }
        & $adb -s $serial shell am start -n "$appId/com.readingtogether.reader.MainActivity"
        if ($LASTEXITCODE -ne 0) { throw "Could not launch $appId" }
        Write-Host "[run-android] Launched $appId on $serial" -ForegroundColor Green
    }
} finally {
    Pop-Location
}
