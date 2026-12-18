[CmdletBinding()]
param(
    [string]$BaseBranch = "main",
    [string]$CompatBranch = "compat/mc-1.16.5-1.21"
)

$ErrorActionPreference = "Stop"

function Invoke-Git {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Arguments)
    $result = & git @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "git $($Arguments -join ' ') failed with exit code $LASTEXITCODE"
    }
    return $result
}

Invoke-Git check-ref-format --branch $BaseBranch | Out-Null
Invoke-Git check-ref-format --branch $CompatBranch | Out-Null

$repoRoot = (Invoke-Git rev-parse --show-toplevel | Select-Object -First 1)
Set-Location $repoRoot

Invoke-Git fetch --no-tags origin "+refs/heads/$BaseBranch:refs/remotes/origin/$BaseBranch" "+refs/heads/$CompatBranch:refs/remotes/origin/$CompatBranch" | Out-Null

$baseRef = "refs/remotes/origin/$BaseBranch"
$compatRef = "refs/remotes/origin/$CompatBranch"
$mergeBase = Invoke-Git merge-base $baseRef $compatRef
$counts = (Invoke-Git rev-list --left-right --count "$baseRef...$compatRef") -split '\s+'
$safeName = ($CompatBranch -replace '[/ :]', '-') -replace '[^A-Za-z0-9._-]', ''
$reportDirectory = Join-Path $repoRoot "build-reports/compatibility"
New-Item -ItemType Directory -Force -Path $reportDirectory | Out-Null
$reportPath = Join-Path $reportDirectory "$safeName.md"
$patchPath = Join-Path $reportDirectory "$safeName-main-api.patch"

$portablePaths = @(
    "src/main/kotlin/ru/privateserver/ksl/api",
    "src/main/kotlin/ru/privateserver/ksl/dsl",
    "src/main/kotlin/ru/privateserver/ksl/std",
    "src/test/kotlin/ru/privateserver/ksl/api",
    "src/test/kotlin/ru/privateserver/ksl/std"
)

$names = Invoke-Git diff --name-status "$compatRef...$baseRef" -- @portablePaths
$stats = Invoke-Git diff --stat "$compatRef...$baseRef" -- @portablePaths
$whitespace = Invoke-Git diff --check "$compatRef...$baseRef" -- @portablePaths
$patch = Invoke-Git diff --binary "$compatRef...$baseRef" -- @portablePaths

$lines = @(
    "# Compatibility review: $BaseBranch -> $CompatBranch",
    "",
    "- Base: $baseRef",
    "- Compatibility: $compatRef",
    "- Merge base: $mergeBase",
    "- Commits only on base: $($counts[0])",
    "- Commits only on compatibility branch: $($counts[1])",
    "",
    "## Main-only changes in portable source areas",
    ""
)
if ($names) { $lines += $names } else { $lines += "No portable source changes since the merge base." }
$lines += @("", "## Diff summary", "")
if ($stats) { $lines += $stats } else { $lines += "No diff." }
$lines += @("", "## Whitespace validation", "")
if ($whitespace) { $lines += $whitespace } else { $lines += "No whitespace errors found." }

[System.IO.File]::WriteAllText($reportPath, ($lines -join [Environment]::NewLine), [System.Text.UTF8Encoding]::new($false))
[System.IO.File]::WriteAllText($patchPath, ($patch -join [Environment]::NewLine), [System.Text.UTF8Encoding]::new($false))

Write-Host "Report: $reportPath"
Write-Host "Patch:  $patchPath"
