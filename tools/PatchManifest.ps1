param(
    [Parameter(Mandatory=$true)][string]$ProjectRoot,
    [string]$JavaSrcDir = "",
    [string]$OldKtFile = ""
)

$ErrorActionPreference = "Stop"
$androidNs = "http://schemas.android.com/apk/res/android"

function Read-Utf8([string]$path) {
    return [System.IO.File]::ReadAllText($path, [System.Text.Encoding]::UTF8)
}

# ---------------------------------------------------------------
# 1) AndroidManifest.xml 찾기
# ---------------------------------------------------------------
$manifestPath = Join-Path $ProjectRoot "app\src\main\AndroidManifest.xml"
if (-not (Test-Path -LiteralPath $manifestPath)) {
    $found = Get-ChildItem -LiteralPath $ProjectRoot -Recurse -Filter "AndroidManifest.xml" -File -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -notmatch '\\build\\' } |
        Select-Object -First 1
    if ($found -ne $null) { $manifestPath = $found.FullName }
}
if (-not (Test-Path -LiteralPath $manifestPath)) {
    Write-Host "[E6-1] AndroidManifest.xml not found under: $ProjectRoot"
    exit 1
}
Write-Host "[1/3] manifest = $manifestPath"

# ---------------------------------------------------------------
# 2) 패키지 이름 결정 (기존 MainActivity.kt -> manifest -> 기본값)
# ---------------------------------------------------------------
$pkg = ""
if ($OldKtFile -ne "" -and (Test-Path -LiteralPath $OldKtFile)) {
    $old = Read-Utf8 $OldKtFile
    $m = [regex]::Match($old, '(?m)^\s*package\s+([A-Za-z0-9_\.]+)')
    if ($m.Success) { $pkg = $m.Groups[1].Value.Trim() }
}
if ($pkg -eq "") {
    $mfText = Read-Utf8 $manifestPath
    $m2 = [regex]::Match($mfText, 'package\s*=\s*"([A-Za-z0-9_\.]+)"')
    if ($m2.Success) { $pkg = $m2.Groups[1].Value.Trim() }
}
if ($pkg -eq "") { $pkg = "com.mango.alarm" }
Write-Host "[pkg] package = $pkg"

# ---------------------------------------------------------------
# 3) 새 Kotlin 파일의 package 줄을 위 패키지로 맞추기
# ---------------------------------------------------------------
if ($JavaSrcDir -ne "" -and (Test-Path -LiteralPath $JavaSrcDir)) {
    $names = @(
        "MainActivity.kt", "AlarmModel.kt", "MangoAudio.kt",
        "AlarmReceiver.kt", "AlarmService.kt", "AlarmRingActivity.kt"
    )
    $rx = New-Object System.Text.RegularExpressions.Regex('(?m)^\s*package\s+[A-Za-z0-9_\.]+')
    foreach ($n in $names) {
        $fp = Join-Path $JavaSrcDir $n
        if (Test-Path -LiteralPath $fp) {
            $t = Read-Utf8 $fp
            $new = $rx.Replace($t, ("package " + $pkg), 1)
            if ($new -ne $t) {
                [System.IO.File]::WriteAllText($fp, $new, (New-Object System.Text.UTF8Encoding($false)))
                Write-Host "      package fixed : $n"
            }
        }
    }
}

# ---------------------------------------------------------------
# 4) manifest 파싱
# ---------------------------------------------------------------
$doc = New-Object System.Xml.XmlDocument
$doc.Load($manifestPath)
$root = $doc.DocumentElement
if ($root -eq $null -or $root.LocalName -ne "manifest") {
    Write-Host "[E6-2] root element <manifest> not found"
    exit 1
}

$appEl = $null
foreach ($node in $root.ChildNodes) {
    if ($node.NodeType -eq [System.Xml.XmlNodeType]::Element -and $node.LocalName -eq "application") {
        $appEl = $node
        break
    }
}
if ($appEl -eq $null) {
    Write-Host "[E6-2] <application> tag not found"
    exit 1
}

function New-El([string]$localName) {
    return $doc.CreateElement($localName)
}

function Set-AndroidAttr($el, [string]$localName, [string]$value) {
    $a = $doc.CreateAttribute("android", $localName, $androidNs)
    $a.Value = $value
    $el.Attributes.Append($a) | Out-Null
}

function Remove-Component($parent, [string]$localName, [string]$name) {
    $targets = @()
    foreach ($c in $parent.ChildNodes) {
        if ($c.NodeType -eq [System.Xml.XmlNodeType]::Element -and $c.LocalName -eq $localName) {
            if ($c.GetAttribute("name", $androidNs) -eq $name) { $targets += $c }
        }
    }
    foreach ($t in $targets) { $parent.RemoveChild($t) | Out-Null }
}

# ---------------------------------------------------------------
# 5) 권한 추가
# ---------------------------------------------------------------
$permissions = @(
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.SCHEDULE_EXACT_ALARM",
    "android.permission.USE_EXACT_ALARM",
    "android.permission.USE_FULL_SCREEN_INTENT",
    "android.permission.WAKE_LOCK",
    "android.permission.VIBRATE",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
    "android.permission.SYSTEM_ALERT_WINDOW"
)

$have = @{}
foreach ($node in $root.ChildNodes) {
    if ($node.NodeType -eq [System.Xml.XmlNodeType]::Element -and $node.LocalName -eq "uses-permission") {
        $v = $node.GetAttribute("name", $androidNs)
        if ($v -ne "") { $have[$v] = $true }
    }
}

$addedPerms = 0
foreach ($p in $permissions) {
    if (-not $have.ContainsKey($p)) {
        $el = New-El "uses-permission"
        Set-AndroidAttr $el "name" $p
        $root.InsertBefore($el, $appEl) | Out-Null
        $addedPerms = $addedPerms + 1
    }
}
Write-Host "[2/3] permissions added = $addedPerms"

# ---------------------------------------------------------------
# 6) 서비스 / 리시버 / 알람화면 등록
# ---------------------------------------------------------------
Remove-Component $appEl "service" ".AlarmService"
$svc = New-El "service"
Set-AndroidAttr $svc "name" ".AlarmService"
Set-AndroidAttr $svc "exported" "false"
Set-AndroidAttr $svc "foregroundServiceType" "mediaPlayback"
$appEl.AppendChild($svc) | Out-Null

Remove-Component $appEl "receiver" ".AlarmReceiver"
$rec = New-El "receiver"
Set-AndroidAttr $rec "name" ".AlarmReceiver"
Set-AndroidAttr $rec "exported" "false"
$appEl.AppendChild($rec) | Out-Null

Remove-Component $appEl "receiver" ".AlarmActionReceiver"
$act = New-El "receiver"
Set-AndroidAttr $act "name" ".AlarmActionReceiver"
Set-AndroidAttr $act "exported" "false"
$appEl.AppendChild($act) | Out-Null

Remove-Component $appEl "receiver" ".BootReceiver"
$boot = New-El "receiver"
Set-AndroidAttr $boot "name" ".BootReceiver"
Set-AndroidAttr $boot "exported" "true"
$filter = New-El "intent-filter"
foreach ($ac in @(
    "android.intent.action.BOOT_COMPLETED",
    "android.intent.action.MY_PACKAGE_REPLACED",
    "android.intent.action.TIME_SET",
    "android.intent.action.TIMEZONE_CHANGED"
)) {
    $a = New-El "action"
    Set-AndroidAttr $a "name" $ac
    $filter.AppendChild($a) | Out-Null
}
$boot.AppendChild($filter) | Out-Null
$appEl.AppendChild($boot) | Out-Null

Remove-Component $appEl "activity" ".AlarmRingActivity"
$ring = New-El "activity"
Set-AndroidAttr $ring "name" ".AlarmRingActivity"
Set-AndroidAttr $ring "exported" "false"
Set-AndroidAttr $ring "excludeFromRecents" "true"
Set-AndroidAttr $ring "launchMode" "singleTop"
Set-AndroidAttr $ring "showWhenLocked" "true"
Set-AndroidAttr $ring "turnScreenOn" "true"
$appEl.AppendChild($ring) | Out-Null
Write-Host "[3/3] components registered"

# ---------------------------------------------------------------
# 7) 저장 (UTF-8, BOM 없음)
# ---------------------------------------------------------------
$settings = New-Object System.Xml.XmlWriterSettings
$settings.Encoding = New-Object System.Text.UTF8Encoding($false)
$settings.Indent = $true
$settings.IndentChars = "    "
$settings.NewLineChars = "`r`n"
$settings.OmitXmlDeclaration = $false

$writer = [System.Xml.XmlWriter]::Create($manifestPath, $settings)
$doc.Save($writer)
$writer.Close()

Write-Host "[done] manifest patched"
exit 0
