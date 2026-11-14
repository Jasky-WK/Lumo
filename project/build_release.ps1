<#
.SYNOPSIS
  Lumo 一键发版：校验文档 → 改版本号 → 跑测试 → 打包 → 校验 APK → 交付 + 留 mapping。

.DESCRIPTION
  发版五步固化成一条命令，避免「忘改版本号 / 忘同步 Changelog / 忘留 mapping」。
  特别是文档校验：v2.10.0~v2.11.1 曾因为脚本按 LF 匹配 CRLF 文件而静默失败，
  三版更新日志都没进 App——所以这里**先校验三处文档，缺一处就拒绝发版**。

.PARAMETER Version
  新版本号，例如 2.12.0（必须是三段的版本号）

.PARAMETER SkipDocsCheck
  跳过三处文档校验（仅用于紧急修包，正常发版不要用）

.PARAMETER SkipTests
  跳过单元测试（仅用于只改文案的紧急包）

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File .\build_release.ps1 -Version 2.12.0
#>
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [switch]$SkipDocsCheck,
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
# 控制台输出用 UTF-8：否则在 Git Bash / CI 里中文会变成乱码
try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false) } catch { }

# ---------------- 路径与工具链 ----------------
$proj        = $PSScriptRoot
$root        = Split-Path -Parent $proj
$javaHome    = "D:\linshi\jdk-17"
$androidHome = "D:\linshi\android-sdk"
$buildTools  = Join-Path $androidHome "build-tools\36.0.0"
# 2.16.4 起用工程自带的 wrapper（Gradle 9.3.1），不再依赖本机 D:\linshi\gradle-8.7
$gradle      = Join-Path $proj "gradlew.bat"

$gradleFile  = Join-Path $proj "app\build.gradle.kts"
$apkPath     = Join-Path $proj "app\build\outputs\apk\release\app-release.apk"
$mappingPath = Join-Path $proj "app\build\outputs\mapping\release\mapping.txt"
$changeKt    = Join-Path $proj "app\src\main\java\com\qingjizhang\app\data\Changelog.kt"
$changeMd    = Join-Path $root "文档\产品\CHANGELOG.md"
$prdMd       = Join-Path $root "文档\产品\PRD.md"
$currentDir  = Join-Path $root "历史版本\当前"
$mappingDir  = Join-Path $root "归档\mapping"

function Fail([string]$msg) { Write-Host "[失败] $msg" -ForegroundColor Red; exit 1 }
function Ok([string]$msg)   { Write-Host "[ OK ] $msg" -ForegroundColor Green }
function Info([string]$msg) { Write-Host "[ .. ] $msg" -ForegroundColor DarkCyan }

function Write-Utf8NoBom([string]$path, [string]$content) {
    $enc = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($path, $content, $enc)
}

# ---------------- 0. 参数校验 ----------------
if ($Version -notmatch '^\d+\.\d+\.\d+[A-Za-z0-9._-]*$') {
    Fail "版本号格式应为 X.Y.Z 或 X.Y.Z后缀（收到：$Version）"
}
foreach ($p in @($gradleFile, $changeKt, $changeMd, $prdMd)) {
    if (-not (Test-Path $p)) { Fail "找不到文件：$p" }
}

# ---------------- 1. 读当前版本 ----------------
$text = Get-Content $gradleFile -Raw -Encoding UTF8
if ($text -notmatch 'versionCode\s*=\s*(\d+)') { Fail "读不到 versionCode" }
$oldCode = [int]$Matches[1]
if ($text -notmatch 'versionName\s*=\s*"([^"]+)"') { Fail "读不到 versionName" }
$oldName = $Matches[1]
# 幂等：如果 versionName 已经是目标版本（上次构建失败后重跑），不再把 versionCode 往上加
$newCode = if ($oldName -eq $Version) { $oldCode } else { $oldCode + 1 }

Info "当前：$oldName（code $oldCode） →  目标：$Version（code $newCode）"

# ---------------- 2. 先校验三处文档（缺就不改版本号） ----------------
if (-not $SkipDocsCheck) {
    $missing = @()
    if (-not (Select-String -Path $changeKt -SimpleMatch "version = `"$Version`"" -Quiet)) {
        $missing += "Changelog.kt 缺少 version = `"$Version`" 的条目"
    }
    # 更新日志只按大版本分节，补丁版写成 `### 2.21.1` 这样的小节；两种都认。
    # （v2.19.x / v2.20.1 时期脚本只认 `## vX.Y.Z`，每次补丁版都得 -SkipDocsCheck，等于把守门关掉了）
    $verPattern = "^#{2,3} v?$([regex]::Escape($Version))\b"
    if (-not (Select-String -Path $changeMd -Pattern $verPattern -Quiet)) {
        $missing += "CHANGELOG.md 缺少 `## v$Version` 或 `### $Version` 段落"
    }
    if (-not (Select-String -Path $prdMd -SimpleMatch "v$Version" -Quiet)) {
        $missing += "PRD.md 缺少 v$Version 版本行"
    }
    if ($missing.Count -gt 0) {
        Write-Host "三处文档没同步，已中止（补完再跑，或加 -SkipDocsCheck）：" -ForegroundColor Yellow
        $missing | ForEach-Object { Write-Host "  - $_" -ForegroundColor Yellow }
        exit 1
    }
    Ok "三处文档已同步（Changelog.kt / CHANGELOG.md / PRD.md）"
}

# ---------------- 3. 改版本号 ----------------
$text = $text -replace "versionCode\s*=\s*$oldCode", "versionCode = $newCode"
$text = $text -replace 'versionName\s*=\s*"[^"]+"', "versionName = `"$Version`""
Write-Utf8NoBom $gradleFile $text
Ok "版本号已写入：$Version / $newCode"

# ---------------- 4. 构建 ----------------
$env:JAVA_HOME = $javaHome
$env:ANDROID_HOME = $androidHome

# v2.13.1step2：先清掉残留的 Gradle 守护进程。
# 之前踩过：daemon 堆到 10 个，:app:testDebugUnitTest 的 Test Executor 连接超时，
# 报的是「child process have crashed」，看起来像测试挂了，实际是机器被 daemon 拖垮。
Info "清理 Gradle 守护进程"
& $gradle --stop 2>&1 | Out-Null

$tasks = @()
if (-not $SkipTests) { $tasks += ":app:testDebugUnitTest" }
$tasks += ":app:assembleRelease"

Info ("开始构建：" + ($tasks -join " "))
& $gradle -p $proj @tasks --console=plain
if ($LASTEXITCODE -ne 0) { Fail "Gradle 构建失败（退出码 $LASTEXITCODE）" }
Ok "构建通过"

if (-not (Test-Path $apkPath)) { Fail "找不到 APK：$apkPath" }

# ---------------- 5. 校验 APK ----------------
$aapt = Join-Path $buildTools "aapt2.exe"
$badging = & $aapt dump badging $apkPath

if (-not ($badging -match "versionCode='$newCode'")) {
    Fail "APK 的 versionCode 不是 $newCode（打包产物可能没更新）"
}
if (-not ($badging -match ("versionName='" + [regex]::Escape($Version) + "'"))) {
    Fail "APK 的 versionName 不是 $Version"
}
if (-not ($badging -match "application-label:'Lumo'")) {
    Fail "应用名不是 Lumo"
}
if ($badging -match "uses-permission: name='android.permission.INTERNET'") {
    Fail "APK 里出现了 INTERNET 权限——这是本项目的红线，拒绝交付"
}
Ok "APK 元信息正确：$Version / Lumo / 无 INTERNET"

# ---------------- 6. 交付 + 留映射 ----------------
New-Item -ItemType Directory -Force -Path $currentDir | Out-Null
New-Item -ItemType Directory -Force -Path $mappingDir | Out-Null

# 2.20.1 起统一用 Lumo-vX.Y.Z.apk（用户 2026-11-14 明确，不再用「记账App」前缀）
$targetApk = Join-Path $currentDir "Lumo-v$Version.apk"
Copy-Item -Path $apkPath -Destination $targetApk -Force
Ok "交付：$targetApk"

if (Test-Path $mappingPath) {
    $targetMapping = Join-Path $mappingDir "mapping-$Version.txt"
    Copy-Item -Path $mappingPath -Destination $targetMapping -Force
    Ok "映射：$targetMapping（只留最近两版，更早的进 older-mappings.zip）"
} else {
    Write-Host "[警告] 没找到 mapping.txt（R8 是否关闭？）" -ForegroundColor Yellow
}

# ---------------- 7. 摘要 ----------------
$sizeMb = [math]::Round((Get-Item $targetApk).Length / 1MB, 2)
$hash = (Get-FileHash -Path $targetApk -Algorithm MD5).Hash.ToLower()

Write-Host ""
Write-Host "================ 发版完成 ================" -ForegroundColor Cyan
Write-Host "版本  : $Version (code $newCode)"
Write-Host "APK   : $targetApk"
Write-Host "大小  : $sizeMb MB"
Write-Host "MD5   : $hash"
Write-Host "下一步: git add -A; git commit -m `"release: v$Version`""
Write-Host "==========================================" -ForegroundColor Cyan
