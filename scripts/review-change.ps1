#Requires -Version 5.1

# Has a fresh Claude review the staged diff and records the review under the patch id of that diff,
# where the pre-commit hook looks for it. A failing review is recorded too, so a change can be committed
# once the review limit in CLAUDE.md is reached, with its remaining findings noted. Exits 0 only when the review passes.

[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

$utf8 = [System.Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = $utf8
$OutputEncoding = $utf8

Set-Location -LiteralPath (git rev-parse --show-toplevel)

$diff = (git diff --cached) -join "`n"
if ([string]::IsNullOrWhiteSpace($diff)) {
    throw "Nothing is staged. Stage the change to review with git add first."
}

# cmd pipes the diff byte for byte, as the hook's shell does, so both compute the same patch id.
$patchId = ((cmd /c "git diff --cached | git patch-id --stable") -split " ")[0]

$prompt = Get-Content -LiteralPath (Join-Path $PSScriptRoot "review-prompt.md") -Raw -Encoding UTF8
$review = ($diff | claude -p $prompt --allowedTools "Read,Grep,Glob") -join "`n"
if ($LASTEXITCODE -ne 0) {
    throw "claude exited with code $LASTEXITCODE."
}
Write-Output $review

$recordDirectory = Join-Path (git rev-parse --git-common-dir) "quality-gate"
New-Item -ItemType Directory -Path $recordDirectory -Force | Out-Null
Set-Content -LiteralPath (Join-Path $recordDirectory $patchId) -Value $review -Encoding UTF8

if (($review -split "`n", 2)[0].Trim() -ne "PASS") {
    exit 1
}
exit 0
