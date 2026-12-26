# Verso 公共 .preview3 测试频道一键发版脚本
#
# 功能：
#   1. 核对 PR 的 GitHub CI（server-regression / preview 等）全部通过并合并 PR，或校验已合并的提交。
#   2. 校验 versionCode / versionName 相比线上 Latest Release 严格递增，且 tag 未被占用。
#   3. 在 E 盘独立临时 git worktree 中检出准确合并提交，使用原 .preview3 密钥签名构建。
#   4. 用 package-preview-release.py 校验包名、证书指纹、v2/v3 签名、权限并生成三件套。
#   5. 创建 GitHub Release 草稿、上传三件套、回下载核对字节与 SHA-256，最后确认公开发布并设为 Latest。
#
# 安全红线：
#   - 绝不生成、替换或修改签名密钥；密钥只留在仓库外路径，不复制进仓库、不进 Git、不上传 CI。
#   - AGENT.md 与 docs/ 项目开发文档只保留在本机，不随发布脚本推送或上传。

[CmdletBinding()]
param(
    [string]$Keystore = "E:\AndroidDev\release-keys\verso-preview3.jks",
    [string]$Repo = "FifteenYouth/reading-together",
    [int]$PullRequest = 0,
    [string]$Branch = "",
    [string]$TargetSha = "",
    [switch]$AlreadyMerged,
    [switch]$DraftOnly,
    [switch]$SkipBuild,
    [string]$Title = "",
    [string]$NotesFile = "",
    [string]$ReleaseRoot = "E:\AndroidDev\releases"
)

$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}
$OutputEncoding = [System.Text.Encoding]::UTF8

$ExpectedCertSha256 = "6df7f6ce45759b457169defd35a7c87149122fd8285b4e179a092e89eeaa7068"
$AssetApk = "Vreso-preview.apk"
$AssetJson = "Vreso-preview.json"
$AssetSha = "$AssetApk.sha256"

function Invoke-Native {
    param([string]$Exe, [string[]]$ArgList, [string]$WorkingDir = "")
    $prev = Get-Location
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        if ($WorkingDir) { Set-Location -LiteralPath $WorkingDir }
        $isNetworkCmd = ($Exe -eq "gh" -or $Exe -like "*gh.exe") -or
            ($Exe -eq "git" -and ($ArgList -contains "fetch" -or $ArgList -contains "ls-remote"))
        $maxAttempts = if ($isNetworkCmd) { 6 } else { 1 }
        for ($attempt = 1; $attempt -le $maxAttempts; $attempt++) {
            $lines = @(& $Exe @ArgList 2>&1 | ForEach-Object { "$_" })
            $code = $LASTEXITCODE
            if ($code -eq 0) { return ,$lines }
            if ($attempt -lt $maxAttempts) {
                Start-Sleep -Seconds ([Math]::Min(20, 3 * $attempt))
            } else {
                throw "命令失败（退出码 $code）：$Exe $($ArgList -join ' ')`n$($lines -join "`n")"
            }
        }
    } finally {
        Set-Location -LiteralPath $prev.Path
        $ErrorActionPreference = $prevEap
    }
}

function Invoke-NativeQuiet {
    param([string]$Exe, [string[]]$ArgList, [string]$WorkingDir = "")
    $prev = Get-Location
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        if ($WorkingDir) { Set-Location -LiteralPath $WorkingDir }
        $isNetworkCmd = ($Exe -eq "gh" -or $Exe -like "*gh.exe") -or
            ($Exe -eq "git" -and ($ArgList -contains "fetch" -or $ArgList -contains "ls-remote"))
        $maxAttempts = if ($isNetworkCmd) { 6 } else { 1 }
        for ($attempt = 1; $attempt -le $maxAttempts; $attempt++) {
            $out = @(& $Exe @ArgList 2>&1)
            $code = $LASTEXITCODE
            if ($code -eq 0) { return (($out | ForEach-Object { "$_" }) -join "`n").Trim() }
            if ($attempt -lt $maxAttempts) {
                Start-Sleep -Seconds ([Math]::Min(20, 3 * $attempt))
            } else {
                throw "命令失败（退出码 $code）：$Exe $($ArgList -join ' ')`n$($out -join "`n")"
            }
        }
    } finally {
        Set-Location -LiteralPath $prev.Path
        $ErrorActionPreference = $prevEap
    }
}

function Get-GitCommit {
    param([string]$RepoDir, [string]$Ref)
    return (Invoke-NativeQuiet "git" @("rev-parse", $Ref) $RepoDir).Trim()
}

function Read-GradleVersion {
    param([string]$WorktreeDir)
    $content = Get-Content -LiteralPath (Join-Path $WorktreeDir "android\app\build.gradle.kts") -Raw -Encoding UTF8
    $mCode = [regex]::Match($content, 'versionCode\s*=\s*(\d+)')
    $mName = [regex]::Match($content, 'versionName\s*=\s*"([^"]+)"')
    if (-not $mCode.Success -or -not $mName.Success) { throw "无法从 build.gradle.kts 读取版本号" }
    return @{
        VersionCode = [int64]$mCode.Groups[1].Value
        VersionName = $mName.Groups[1].Value
    }
}

function Read-OnlineLatestVersion {
    param([string]$RepoName)
    $release = Invoke-NativeQuiet "gh" @("api", "repos/$RepoName/releases/latest") | ConvertFrom-Json
    $tmpDir = Join-Path $env:TEMP ("verso-online-meta-" + [guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Path $tmpDir | Out-Null
    try {
        $metaAsset = $release.assets | Where-Object { $_.name -eq $AssetJson } | Select-Object -First 1
        if ($metaAsset) {
            $outFile = Join-Path $tmpDir $AssetJson
            # gh api 直接跟随资产跳转并把原始字节写到标准输出，在子进程内重定向可避免 PowerShell 文本解码
            $outFile = Join-Path $tmpDir $AssetJson
            $psi = [System.Diagnostics.ProcessStartInfo]::new()
            $psi.FileName = "gh"
            $psi.Arguments = "api repos/$RepoName/releases/assets/$($metaAsset.id) -H `"Accept: application/octet-stream`""
            $psi.UseShellExecute = $false
            $psi.RedirectStandardOutput = $true
            $psi.RedirectStandardError = $true
            $proc = [System.Diagnostics.Process]::Start($psi)
            $fs = [System.IO.File]::Create($outFile)
            try { $proc.StandardOutput.BaseStream.CopyTo($fs) } finally { $fs.Dispose() }
            $err = $proc.StandardError.ReadToEnd()
            $proc.WaitForExit()
            if ($proc.ExitCode -ne 0) { throw "下载线上 $AssetJson 失败：$err" }
            $meta = Get-Content -LiteralPath $outFile -Raw -Encoding UTF8 | ConvertFrom-Json
            return @{
                Tag = $release.tag_name
                VersionName = [string]$meta.versionName
                VersionCode = [int64]$meta.versionCode
            }
        }
        if ($release.tag_name -match '^v(\d+\.\d+\.\d+)$') {
            return @{ Tag = $release.tag_name; VersionName = $Matches[1]; VersionCode = 0 }
        }
        throw "无法解析线上 Latest Release 版本：$($release.tag_name)"
    } finally {
        Remove-Item -LiteralPath $tmpDir -Recurse -Force -ErrorAction SilentlyContinue
    }
}

function Assert-KeystoreCertificate {
    param([string]$KeytoolExe, [string]$StorePath, [string]$ExpectedSha)
    $out = & $KeytoolExe "-J-Duser.language=en" -list -v -keystore $StorePath `
        -storepass android -alias androiddebugkey 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) {
        throw "无法读取签名密钥（请确认密码为 android、别名为 androiddebugkey）：$out"
    }
    $m = [regex]::Match($out, 'SHA256:\s*([0-9A-Fa-f:]{95})')
    if (-not $m.Success) { throw "未找到密钥证书 SHA-256 指纹" }
    $fp = ($m.Groups[1].Value -replace ':', '').ToLowerInvariant()
    if ($fp -ne $ExpectedSha) {
        throw "密钥证书指纹不匹配！当前为 $fp，必须为 $ExpectedSha。已拒绝构建，绝不更换签名。"
    }
    Write-Host "[release] 原签名密钥校验通过：SHA-256 = $fp" -ForegroundColor Green
}

function Get-OrCreateDraftRelease {
    param([string]$RepoName, [string]$TagName, [string]$TargetSha, [string]$RelTitle, [string]$NotesPath)
    $all = Invoke-NativeQuiet "gh" @("api", "repos/$RepoName/releases?per_page=100") | ConvertFrom-Json
    $existing = @($all | Where-Object { $_.tag_name -eq $TagName })
    if ($existing.Count -gt 0) {
        $rel = $existing[0]
        if (-not $rel.draft) { throw "Release $TagName 已经是正式发布状态，拒绝覆盖或重发。" }
        Write-Host "[release] 复用已有草稿 Release ID=$($rel.id)" -ForegroundColor Cyan
        if ($TargetSha -and $rel.target_commitish -ne $TargetSha -and $rel.target_commitish -ne "main") {
            Invoke-NativeQuiet "gh" @("api", "--method", "PATCH", "repos/$RepoName/releases/$($rel.id)", "-f", "target_commitish=$TargetSha") | Out-Null
        }
        return $rel
    }
    Write-Host "[release] 创建草稿 Release：$TagName（target=$TargetSha）" -ForegroundColor Cyan
    Invoke-NativeQuiet "gh" @(
        "release", "create", $TagName, "--repo", $RepoName, "--draft",
        "--target", $TargetSha, "--title", $RelTitle, "--notes-file", $NotesPath
    ) | Out-Null
    $draft = $null
    for ($i = 0; $i -lt 8 -and -not $draft; $i++) {
        $all = Invoke-NativeQuiet "gh" @("api", "repos/$RepoName/releases?per_page=100") | ConvertFrom-Json
        $draft = @($all | Where-Object { $_.tag_name -eq $TagName -and $_.draft }) | Select-Object -First 1
        if (-not $draft) { Start-Sleep -Seconds 3 }
    }
    if (-not $draft) { throw "草稿创建后未能查询到（tag=$TagName）" }
    return $draft
}

function Upload-ReleaseAssets {
    param([string]$RepoName, [int64]$ReleaseId, [string]$StageDir)
    $rel = Invoke-NativeQuiet "gh" @("api", "repos/$RepoName/releases/$ReleaseId") | ConvertFrom-Json
    foreach ($name in @($AssetApk, $AssetJson, $AssetSha)) {
        $old = @($rel.assets | Where-Object { $_.name -eq $name })
        foreach ($a in $old) {
            Invoke-NativeQuiet "gh" @("api", "--method", "DELETE", "repos/$RepoName/releases/assets/$($a.id)") | Out-Null
        }
        $file = Join-Path $StageDir $name
        Write-Host "[release] 上传 $name（$((Get-Item $file).Length) 字节）" -ForegroundColor Cyan
        $escaped = [uri]::EscapeDataString($name)
        # 用二进制标准输入流上传，避免 gh --input 在某些路径下的编码差异，并保持原文件名
        $uploadUrl = "https://uploads.github.com/repos/$RepoName/releases/$ReleaseId/assets?name=$escaped"
        $psi = [System.Diagnostics.ProcessStartInfo]::new()
        $psi.FileName = "gh"
        $psi.Arguments = "api `"$uploadUrl`" -X POST -H `"Content-Type: application/octet-stream`" --input -"
        $psi.UseShellExecute = $false
        $psi.RedirectStandardInput = $true
        $psi.RedirectStandardOutput = $true
        $psi.RedirectStandardError = $true
        $proc = [System.Diagnostics.Process]::Start($psi)
        $fs = [System.IO.File]::OpenRead($file)
        try { $fs.CopyTo($proc.StandardInput.BaseStream) } finally { $fs.Dispose() }
        $proc.StandardInput.Close()
        $out = $proc.StandardOutput.ReadToEnd()
        $err = $proc.StandardError.ReadToEnd()
        $proc.WaitForExit()
        if ($proc.ExitCode -ne 0) { throw "上传 $name 失败：$err`n$out" }
    }
}

function Assert-RemoteAssetsMatch {
    param([string]$RepoName, [int64]$ReleaseId, [string]$StageDir)
    $rel = Invoke-NativeQuiet "gh" @("api", "repos/$RepoName/releases/$ReleaseId") | ConvertFrom-Json
    if (-not $rel.draft) { throw "发布前检查时发现 Release 已不是草稿状态" }
    $tmpDir = Join-Path $env:TEMP ("verso-verify-" + [guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Path $tmpDir | Out-Null
    try {
        foreach ($name in @($AssetApk, $AssetJson, $AssetSha)) {
            $asset = @($rel.assets | Where-Object { $_.name -eq $name })
            if ($asset.Count -ne 1) { throw "远端资产数量异常：$name（找到 $($asset.Count) 个）" }
            $localFile = Join-Path $StageDir $name
            if ([int64]$asset[0].size -ne (Get-Item $localFile).Length) {
                throw "远端文件大小不一致：$name"
            }
            $dl = Join-Path $tmpDir $name
            $psi = [System.Diagnostics.ProcessStartInfo]::new()
            $psi.FileName = "gh"
            $psi.Arguments = "api repos/$RepoName/releases/assets/$($asset[0].id) -H `"Accept: application/octet-stream`""
            $psi.UseShellExecute = $false
            $psi.RedirectStandardOutput = $true
            $psi.RedirectStandardError = $true
            $proc = [System.Diagnostics.Process]::Start($psi)
            $fs = [System.IO.File]::Create($dl)
            try { $proc.StandardOutput.BaseStream.CopyTo($fs) } finally { $fs.Dispose() }
            $err = $proc.StandardError.ReadToEnd()
            $proc.WaitForExit()
            if ($proc.ExitCode -ne 0) { throw "回下载 $name 失败：$err" }
            $localHash = (Get-FileHash -LiteralPath $localFile -Algorithm SHA256).Hash.ToLowerInvariant()
            $dlHash = (Get-FileHash -LiteralPath $dl -Algorithm SHA256).Hash.ToLowerInvariant()
            if ($localHash -ne $dlHash) { throw "远端文件 SHA-256 不一致：$name" }
        }
        $meta = Get-Content -LiteralPath (Join-Path $StageDir $AssetJson) -Raw -Encoding UTF8 | ConvertFrom-Json
        $shaText = (Get-Content -LiteralPath (Join-Path $StageDir $AssetSha) -Raw -Encoding ASCII).Trim()
        if ($meta.sha256 -ne (Get-FileHash -LiteralPath (Join-Path $StageDir $AssetApk) -Algorithm SHA256).Hash.ToLowerInvariant() -or
            $shaText -notlike "$($meta.sha256)*") {
            throw "本地三件套元数据与 APK 摘要不一致"
        }
    } finally {
        Remove-Item -LiteralPath $tmpDir -Recurse -Force -ErrorAction SilentlyContinue
    }
    Write-Host "[release] 远端三件套回下载核对全部一致" -ForegroundColor Green
}

# ==================== 主流程 ====================
$androidDir = $PSScriptRoot
$repoRoot = Split-Path -Parent $androidDir
$worktreeDir = $null

Write-Host "==== Verso .preview3 一键发版 ====" -ForegroundColor Yellow

# 1. 工具链环境（全部锁定 E 盘，保护 C 盘）
$env:JAVA_HOME = "E:\AndroidDev\jdk-21"
$env:ANDROID_HOME = "E:\AndroidDev\sdk"
$env:ANDROID_SDK_ROOT = "E:\AndroidDev\sdk"
$env:ANDROID_USER_HOME = "E:\AndroidDev\.android"
$env:GRADLE_USER_HOME = "E:\AndroidDev\gradle-home"
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:PATH"

foreach ($cmd in @("git", "gh", "python")) {
    if (-not (Get-Command $cmd -ErrorAction SilentlyContinue)) { throw "未找到命令：$cmd" }
}
$keytoolExe = Join-Path $env:JAVA_HOME "bin\keytool.exe"
if (-not (Test-Path -LiteralPath $keytoolExe)) { throw "未找到 keytool：$keytoolExe" }

# 2. 密钥检查：必须在仓库之外，证书指纹必须与线上原签名一致
if (-not (Test-Path -LiteralPath $Keystore)) { throw "原签名密钥不存在：$Keystore" }
$ksFull = (Resolve-Path -LiteralPath $Keystore).Path
$repoFull = (Resolve-Path -LiteralPath $repoRoot).Path
if ($ksFull.StartsWith($repoFull, [StringComparison]::OrdinalIgnoreCase)) {
    throw "签名密钥必须放在仓库外，拒绝使用仓库内文件：$ksFull"
}
Assert-KeystoreCertificate -KeytoolExe $keytoolExe -StorePath $ksFull -ExpectedSha $ExpectedCertSha256

Push-Location -LiteralPath $repoRoot
try {
    Invoke-Native "git" @("fetch", "origin", "main", "--tags") $repoRoot | Out-Null
    $dirty = Invoke-NativeQuiet "git" @("status", "--porcelain", "--untracked-files=no") $repoRoot
    if ($dirty) { throw "工作区存在未提交的已跟踪文件改动，请先提交或还原：\n$dirty" }

    # 3. PR CI 检查与合并
    $releaseSha = ""
    if ($TargetSha) {
        Invoke-Native "git" @("fetch", "origin", "main") $repoRoot | Out-Null
        $releaseSha = (Invoke-NativeQuiet "git" @("rev-parse", $TargetSha) $repoRoot).Trim()
        $commitRef = $TargetSha + "^{commit}"
        $releaseSha = (Invoke-NativeQuiet "git" @("rev-parse", $commitRef) $repoRoot).Trim()
        Invoke-NativeQuiet "git" @("merge-base", "--is-ancestor", $releaseSha, "origin/main") $repoRoot | Out-Null
        Write-Host "[release] 使用指定的已合并目标提交：$releaseSha" -ForegroundColor Cyan
    } elseif (-not $AlreadyMerged) {
        $prNum = $PullRequest
        if ($prNum -le 0) {
            $curBranch = if ($Branch) { $Branch } else { (Invoke-NativeQuiet "git" @("branch", "--show-current") $repoRoot).Trim() }
            if (-not $curBranch -or $curBranch -eq "main") { throw "当前在 main 分支，请用 -PullRequest <编号> 指定要发布的 PR，或加 -AlreadyMerged 发布已合并的 origin/main。" }
            $found = Invoke-NativeQuiet "gh" @("pr", "list", "--repo", $Repo, "--head", $curBranch, "--state", "open", "--json", "number") | ConvertFrom-Json
            if (@($found).Count -ne 1) { throw "未找到分支 $curBranch 对应的唯一开放 PR" }
            $prNum = [int]$found[0].number
        }
        Write-Host "[release] 检查 PR #$prNum 的 CI 状态…" -ForegroundColor Cyan
        $deadline = (Get-Date).AddMinutes(45)
        while ($true) {
            $pr = Invoke-NativeQuiet "gh" @("pr", "view", "$prNum", "--repo", $Repo, "--json", "state,headRefOid,statusCheckRollup,baseRefName") | ConvertFrom-Json
            if ($pr.state -eq "MERGED") {
                $merged = Invoke-NativeQuiet "gh" @("pr", "view", "$prNum", "--repo", $Repo, "--json", "mergeCommit") | ConvertFrom-Json
                $releaseSha = $merged.mergeCommit.oid
                Write-Host "[release] PR #$prNum 已合并：$releaseSha"
                break
            }
            if ($pr.state -ne "OPEN") { throw "PR #$prNum 状态异常：$($pr.state)" }
            $checks = @($pr.statusCheckRollup)
            $failed = @($checks | Where-Object { $_.status -eq "COMPLETED" -and $_.conclusion -notin @("SUCCESS", "NEUTRAL", "SKIPPED") })
            if ($failed.Count -gt 0) { throw "PR CI 存在失败项：$($failed.name -join ', ')" }
            $pending = @($checks | Where-Object { $_.status -ne "COMPLETED" })
            if ($checks.Count -eq 0 -or $pending.Count -gt 0) {
                if ((Get-Date) -gt $deadline) { throw "等待 PR CI 超时（45 分钟）" }
                Write-Host "  等待中（剩余未完成 $($pending.Count) 项）…"
                Start-Sleep -Seconds 15
                continue
            }
            $names = @($checks | ForEach-Object { $_.name })
            if ($names -notcontains "server-regression" -or $names -notcontains "preview") {
                throw "PR 缺少必需的 server-regression / preview CI 检查"
            }
            $headBefore = $pr.headRefOid
            Write-Host "[release] CI 全部通过，合并 PR #$prNum（head=$headBefore）…" -ForegroundColor Cyan
            Invoke-Native "gh" @("pr", "merge", "$prNum", "--repo", $Repo, "--merge") $repoRoot | Out-Null
            $prAfter = Invoke-NativeQuiet "gh" @("pr", "view", "$prNum", "--repo", $Repo, "--json", "mergeCommit") | ConvertFrom-Json
            $releaseSha = $prAfter.mergeCommit.oid
            Invoke-Native "git" @("fetch", "origin", "main") $repoRoot | Out-Null
            break
        }
        Invoke-Native "git" @("fetch", "origin", "main") $repoRoot | Out-Null
    } else {
        $releaseSha = (Invoke-NativeQuiet "git" @("rev-parse", "origin/main") $repoRoot).Trim()
        Write-Host "[release] 使用已合并的 origin/main 提交：$releaseSha" -ForegroundColor Cyan
    }

    # 在 E 盘独立 worktree 检出合并提交，隔离本机未上传文件
    $shortSha = $releaseSha.Substring(0, 12)
    # 4. 递增版本验证
    $stageDir = Join-Path $ReleaseRoot "PLACEHOLDER"
    if ($SkipBuild) {
        $worktreeDir = Join-Path $repoRoot "android"
        $ver = Read-GradleVersion -WorktreeDir $repoRoot
    } else {
        $worktreeDir = Join-Path "E:\AndroidDev\release-worktrees" "verso-$shortSha"
        if (Test-Path -LiteralPath $worktreeDir) {
            try { Invoke-Native "git" @("worktree", "remove", "--force", $worktreeDir) $repoRoot | Out-Null } catch {}
            if (Test-Path -LiteralPath $worktreeDir) {
                $wtFull = (Resolve-Path -LiteralPath $worktreeDir).Path
                $wtRoot = (Resolve-Path -LiteralPath "E:\AndroidDev\release-worktrees").Path
                if (-not $wtFull.StartsWith($wtRoot + "\", [StringComparison]::OrdinalIgnoreCase)) {
                    throw "拒绝清理 release-worktrees 以外的目录：$wtFull"
                }
                Remove-Item -LiteralPath $wtFull -Recurse -Force
            }
            Invoke-Native "git" @("worktree", "prune") $repoRoot | Out-Null
        }
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $worktreeDir) | Out-Null
        Invoke-Native "git" @("worktree", "add", "--detach", $worktreeDir, $releaseSha) $repoRoot | Out-Null
        $actualHead = (Invoke-NativeQuiet "git" @("rev-parse", "HEAD") $worktreeDir).Trim()
        if ($actualHead -ne $releaseSha) { throw "worktree 提交不一致：$actualHead != $releaseSha" }
        $ver = Read-GradleVersion -WorktreeDir $worktreeDir
    }
    $versionName = $ver.VersionName
    $versionCode = $ver.VersionCode
    $tag = "v$versionName"
    $stageDir = Join-Path $ReleaseRoot "$tag-$shortSha"
    Write-Host "[release] 待发布版本：$tag（versionCode=$versionCode）" -ForegroundColor Yellow
    $online = Read-OnlineLatestVersion -RepoName $Repo
    Write-Host "[release] 线上 Latest：$($online.Tag)（versionCode=$($online.VersionCode)）"
    if ($versionCode -le $online.VersionCode) { throw "versionCode 必须严格大于线上版本（当前 $versionCode <= 线上 $($online.VersionCode)）" }
    if ([version]$versionName -le [version]$online.VersionName) { throw "versionName 必须严格大于线上版本（$versionName <= $($online.VersionName)）" }

    $remoteTag = (Invoke-NativeQuiet "git" @("ls-remote", "origin", "refs/tags/$tag") $repoRoot)
    if ($remoteTag) { throw "远端 tag $tag 已存在，不能复用旧 tag，请递增版本号。" }

    if ($SkipBuild) {
        # 断点续跑：复用此前已通过 package-preview-release.py 校验的三件套
        $builtApk = Join-Path $stageDir $AssetApk
        if (-not (Test-Path -LiteralPath $builtApk)) { throw "-SkipBuild 需要已存在的三件套目录：$stageDir" }
        $metaObj = Get-Content -LiteralPath (Join-Path $stageDir $AssetJson) -Raw -Encoding UTF8 | ConvertFrom-Json
        $hash = (Get-FileHash -LiteralPath $builtApk -Algorithm SHA256).Hash.ToLowerInvariant()
        if ($metaObj.sha256 -ne $hash -or $metaObj.versionCode -ne $versionCode) {
            throw "-SkipBuild 三件套与当前版本或摘要不匹配"
        }
        Write-Host "[release] 跳过重新构建，复用已校验三件套：$stageDir" -ForegroundColor Yellow
    } else {
        # 5. 原签名构建
        $wtAndroid = Join-Path $worktreeDir "android"
        Write-Host "[release] 开始构建签名 APK（-PpreviewSigningStore=$ksFull）…" -ForegroundColor Cyan
        Invoke-Native ".\gradlew.bat" @(
            "-PisolatedPreview=true", "-PpreviewSuffix=.preview3", "-PpreviewUpdateChannel=true",
            "-PpreviewSigningStore=$ksFull", ":app:assemblePreview", "--console=plain"
        ) $wtAndroid | Out-Host

        $builtApk = Join-Path $wtAndroid "app\build\outputs\apk\preview\app-preview.apk"
        if (-not (Test-Path -LiteralPath $builtApk)) { throw "未找到构建产物：$builtApk" }

        # 6. 三件套校验与生成（输出到仓库外全新目录）
        if (Test-Path -LiteralPath $stageDir) {
            $stageFull = (Resolve-Path -LiteralPath $stageDir).Path
            $rootFull = (Resolve-Path -LiteralPath $ReleaseRoot).Path
            if (-not $stageFull.StartsWith($rootFull + "\", [StringComparison]::OrdinalIgnoreCase)) {
                throw "拒绝清理 ReleaseRoot 以外的目录：$stageFull"
            }
            Remove-Item -LiteralPath $stageFull -Recurse -Force
        }
        New-Item -ItemType Directory -Force -Path $ReleaseRoot | Out-Null
        Write-Host "[release] 校验签名、包名、权限并生成三件套 → $stageDir" -ForegroundColor Cyan
        Invoke-Native "python" @(
            (Join-Path $wtAndroid "tools\package-preview-release.py"),
            "--apk", $builtApk, "--tag", $tag, "--out", $stageDir
        ) $wtAndroid | Out-Host
    }

    # 7. 准备发布说明、创建草稿、上传三件套
    if (-not $Title) { $Title = "Verso $tag" }
    $tmpNotes = $null
    if (-not $NotesFile) {
        $tmpNotes = Join-Path $env:TEMP ("verso-notes-" + $tag + ".md")
        $bodyLines = Invoke-NativeQuiet "gh" @("pr", "list", "--repo", $Repo, "--state", "merged", "--limit", "1", "--search", $releaseSha, "--json", "body", "--jq", ".[0].body")
        if (-not $bodyLines.Trim()) { $bodyLines = "Verso $tag 公共测试更新（包名 com.readingtogether.reader.preview3，沿用原测试签名）。" }
        Set-Content -LiteralPath $tmpNotes -Value $bodyLines -Encoding UTF8
        $NotesFile = $tmpNotes
    }
    if (-not (Test-Path -LiteralPath $NotesFile)) { throw "发布说明文件不存在：$NotesFile" }

    $draft = Get-OrCreateDraftRelease -RepoName $Repo -TagName $tag -TargetSha $releaseSha -RelTitle $Title -NotesPath (Resolve-Path -LiteralPath $NotesFile).Path
    Upload-ReleaseAssets -RepoName $Repo -ReleaseId $draft.id -StageDir $stageDir
    Assert-RemoteAssetsMatch -RepoName $Repo -ReleaseId $draft.id -StageDir $stageDir

    Write-Host ""
    Write-Host "草稿与三件套校验完成：https://github.com/$Repo/releases" -ForegroundColor Green
    if ($DraftOnly) {
        Write-Host "已按 -DraftOnly 参数停在草稿阶段，未公开发布。" -ForegroundColor Yellow
        return
    }

    # 8. 确认公开发布（非草稿、非 prerelease、Latest）
    Invoke-NativeQuiet "gh" @("api", "--method", "PATCH", "repos/$Repo/releases/$($draft.id)",
        "-F", "draft=false", "-F", "prerelease=false", "-f", "make_latest=true") | Out-Null

    $latest = Invoke-NativeQuiet "gh" @("api", "repos/$Repo/releases/latest") | ConvertFrom-Json
    if ($latest.tag_name -ne $tag -or $latest.draft -or $latest.prerelease) {
        throw "发布后校验失败：releases/latest 返回 $($latest.tag_name)，draft=$($latest.draft)"
    }
    foreach ($name in @($AssetApk, $AssetJson, $AssetSha)) {
        if (@($latest.assets | Where-Object { $_.name -eq $name }).Count -ne 1) {
            throw "正式发布后缺少资产：$name"
        }
    }
    Write-Host ""
    Write-Host "发布成功！线上 Latest 已更新为 $tag" -ForegroundColor Green
    Write-Host "下载地址：https://github.com/$Repo/releases/download/$tag/$AssetApk"
    Write-Host "本机三件套留存：$stageDir"
} finally {
    Pop-Location
    if ($worktreeDir -and (Test-Path -LiteralPath $worktreeDir)) {
        try { Invoke-NativeQuiet "git" @("worktree", "remove", "--force", $worktreeDir) $repoRoot | Out-Null } catch {}
    }
}
