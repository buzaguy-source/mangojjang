param(
    [Parameter(Mandatory=$true)][string]$ProjectRoot,
    [Parameter(Mandatory=$true)][string]$SrcDir,
    [Parameter(Mandatory=$true)][string]$BackupDir
)

$ErrorActionPreference = "Stop"

$names = @(
    "MainActivity.kt", "AlarmModel.kt", "MangoAudio.kt",
    "AlarmReceiver.kt", "AlarmService.kt", "AlarmRingActivity.kt"
)

function Get-Sha([string]$p) {
    return (Get-FileHash -LiteralPath $p -Algorithm SHA256).Hash
}

function Move-Safe([string]$file, [string]$destDir, [string]$label) {
    if (-not (Test-Path -LiteralPath $destDir)) {
        New-Item -ItemType Directory -Path $destDir -Force | Out-Null
    }
    $base = [System.IO.Path]::GetFileNameWithoutExtension($file)
    $ext = [System.IO.Path]::GetExtension($file)
    $dest = Join-Path $destDir ($base + $ext)
    $i = 1
    while (Test-Path -LiteralPath $dest) {
        $dest = Join-Path $destDir ($base + "_" + $i + $ext)
        $i = $i + 1
    }
    Move-Item -LiteralPath $file -Destination $dest -Force
    Write-Host ("      moved [" + $label + "] " + $file)
}

# ---------------------------------------------------------------
# 1) 소스 폴더 후보
# ---------------------------------------------------------------
$roots = @()
foreach ($r in @(
    (Join-Path $ProjectRoot "app\src\main\java"),
    (Join-Path $ProjectRoot "app\src\main\kotlin")
)) {
    if (Test-Path -LiteralPath $r) { $roots += $r }
}
if ($roots.Count -eq 0) {
    Write-Host "[E3-1] java or kotlin source folder not found"
    exit 3
}

# ---------------------------------------------------------------
# 2) 이번 소스 파일의 지문(hash)
# ---------------------------------------------------------------
$srcHash = @{}
foreach ($n in $names) {
    $fp = Join-Path $SrcDir $n
    if (Test-Path -LiteralPath $fp) { $srcHash[$n] = Get-Sha $fp }
}
if (-not $srcHash.ContainsKey("MainActivity.kt")) {
    Write-Host "[E3-2] src\MainActivity.kt not found"
    exit 3
}

# ---------------------------------------------------------------
# 3) 기존 MainActivity.kt 를 모두 찾아 "제자리에 있는지" 판정
#    - package 선언과 폴더 경로가 맞으면 제자리
#    - 이번 소스와 내용이 같으면 우리가 복사한 파일
# ---------------------------------------------------------------
$cand = @()
foreach ($r in $roots) {
    $files = @(Get-ChildItem -LiteralPath $r -Recurse -Filter "MainActivity.kt" -File -ErrorAction SilentlyContinue)
    foreach ($f in $files) {
        $txt = ""
        try { $txt = [System.IO.File]::ReadAllText($f.FullName, [System.Text.Encoding]::UTF8) } catch { }
        $m = [regex]::Match($txt, '(?m)^\s*package\s+([A-Za-z0-9_\.]+)')
        $p = ""
        if ($m.Success) { $p = $m.Groups[1].Value.Trim() }

        $ours = $false
        try {
            if ((Get-Sha $f.FullName) -eq $srcHash["MainActivity.kt"]) { $ours = $true }
        } catch { }

        $well = $false
        if ($p -ne "") {
            $suffix = $p.Replace('.', '\')
            if ($f.DirectoryName.EndsWith($suffix, [System.StringComparison]::OrdinalIgnoreCase)) { $well = $true }
        }

        $cand += [pscustomobject]@{
            Path = $f.FullName
            Dir  = $f.DirectoryName
            Pkg  = $p
            Ours = $ours
            Well = $well
        }
    }
}

if ($cand.Count -eq 0) {
    $targetDir = Join-Path $roots[0] "com\mango\alarm"
    $pkg = "com.mango.alarm"
} else {
    $target = $cand | Where-Object { $_.Well -and (-not $_.Ours) } | Select-Object -First 1
    if ($target -eq $null) { $target = $cand | Where-Object { $_.Well } | Select-Object -First 1 }
    if ($target -eq $null) { $target = $cand | Where-Object { -not $_.Ours } | Select-Object -First 1 }
    if ($target -eq $null) { $target = $cand | Select-Object -First 1 }
    $targetDir = $target.Dir
    $pkg = $target.Pkg
}
if ($pkg -eq "") { $pkg = "com.mango.alarm" }

if (-not (Test-Path -LiteralPath $targetDir)) {
    New-Item -ItemType Directory -Path $targetDir -Force | Out-Null
}
Write-Host "[target] $targetDir"
Write-Host "[pkg]    $pkg"

# ---------------------------------------------------------------
# 4) 잘못된 위치에 복사된 "이번 소스와 같은 파일"은 백업 폴더로 치움
# ---------------------------------------------------------------
$staleDir = Join-Path $BackupDir "stale"
$staleCount = 0
foreach ($n in $names) {
    if (-not $srcHash.ContainsKey($n)) { continue }
    foreach ($r in $roots) {
        $hit = @(Get-ChildItem -LiteralPath $r -Recurse -Filter $n -File -ErrorAction SilentlyContinue)
        foreach ($f in $hit) {
            if ($f.DirectoryName -eq $targetDir) { continue }
            $same = $false
            try { if ((Get-Sha $f.FullName) -eq $srcHash[$n]) { $same = $true } } catch { }
            if ($same) {
                Move-Safe $f.FullName $staleDir "stale"
                $staleCount = $staleCount + 1
            }
        }
    }
}
Write-Host "[stale] $staleCount"

# ---------------------------------------------------------------
# 5) 대상 폴더의 예전 kt 중 이번 소스에 없는 것은 quarantine 으로
# ---------------------------------------------------------------
$qDir = Join-Path $BackupDir "quarantine"
$qCount = 0
if (Test-Path -LiteralPath $targetDir) {
    $old = @(Get-ChildItem -LiteralPath $targetDir -Filter "*.kt" -File -ErrorAction SilentlyContinue)
    foreach ($f in $old) {
        if ($names -contains $f.Name) { continue }
        Move-Safe $f.FullName $qDir "quarantine"
        $qCount = $qCount + 1
    }
}
Write-Host "[quarantine] $qCount"

# ---------------------------------------------------------------
# 6) 예전 MainActivity.kt 백업 (처음 한 번만)
# ---------------------------------------------------------------
if (-not (Test-Path -LiteralPath $BackupDir)) {
    New-Item -ItemType Directory -Path $BackupDir -Force | Out-Null
}
$prev = Join-Path $BackupDir "MainActivity_prev.kt"
$oldMain = Join-Path $targetDir "MainActivity.kt"
if ((-not (Test-Path -LiteralPath $prev)) -and (Test-Path -LiteralPath $oldMain)) {
    $isOurs = $false
    try { if ((Get-Sha $oldMain) -eq $srcHash["MainActivity.kt"]) { $isOurs = $true } } catch { }
    if (-not $isOurs) {
        Copy-Item -LiteralPath $oldMain -Destination $prev -Force
        Write-Host "[backup] MainActivity_prev.kt saved"
    }
}

# ---------------------------------------------------------------
# 7) 새 소스 복사 + package 줄 맞추기
# ---------------------------------------------------------------
$rx = New-Object System.Text.RegularExpressions.Regex('(?m)^\s*package\s+[A-Za-z0-9_\.]+')
foreach ($n in $names) {
    $from = Join-Path $SrcDir $n
    if (-not (Test-Path -LiteralPath $from)) { continue }
    $to = Join-Path $targetDir $n
    Copy-Item -LiteralPath $from -Destination $to -Force
    $t = [System.IO.File]::ReadAllText($to, [System.Text.Encoding]::UTF8)
    $new = $rx.Replace($t, ("package " + $pkg), 1)
    if ($new -ne $t) {
        [System.IO.File]::WriteAllText($to, $new, (New-Object System.Text.UTF8Encoding($false)))
    }
    Write-Host ("      copied " + $n)
}

Write-Host "[done] sources placed"
exit 0
