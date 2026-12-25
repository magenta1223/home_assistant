#Requires -Version 5.1

# Restarts the runtime scheduled task once a day to reset long-running state, and waits until it is healthy.

[CmdletBinding()]
param(
    [string]$RepositoryPath,
    [string]$RuntimeTaskName = "HomeSecondBrain",
    [string]$HealthUrl = "http://127.0.0.1:8080/health",
    [int[]]$RuntimePorts = @(8080, 11435),
    [ValidateRange(10, 600)][int]$HealthTimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
. (Join-Path $PSScriptRoot "deploy-runtime-control.ps1")

if ([string]::IsNullOrWhiteSpace($RepositoryPath)) {
    $RepositoryPath = Join-Path $PSScriptRoot ".."
}
$repository = (Resolve-Path -LiteralPath $RepositoryPath).Path
$deployDirectory = Join-Path $repository "runtime\deploy"
$logPath = Join-Path $deployDirectory "deploy.log"
$lockPath = Join-Path $deployDirectory "deploy.lock"
$lockHandle = $null
$exitCode = 0
$runtimeRecoveryRequired = $false

New-Item -ItemType Directory -Path $deployDirectory -Force | Out-Null

$writeLog = {
    param([Parameter(Mandatory = $true)][AllowEmptyString()][string]$Message)

    Write-DeployLog -LogPath $logPath -Message $Message
}
$startRuntime = { Start-RuntimeTask -TaskName $RuntimeTaskName -WriteLog $writeLog }
$testHealth = { Test-Health -HealthUrl $HealthUrl -TimeoutSeconds $HealthTimeoutSeconds -WriteLog $writeLog }

try {
    try {
        $lockHandle = Open-DeployLock -Path $lockPath
    } catch [System.IO.IOException] {
        Write-Host "Another deployment or restart is already running."
        return
    }

    $runtimeRecoveryRequired = $true
    Stop-RuntimeTask -TaskName $RuntimeTaskName -Ports $RuntimePorts -Repository $repository -WriteLog $writeLog
    & $startRuntime
    if (-not (& $testHealth)) {
        throw "Scheduled task '$RuntimeTaskName' did not become healthy within $HealthTimeoutSeconds seconds."
    }
    $runtimeRecoveryRequired = $false
    & $writeLog "Daily restart completed successfully."
} catch {
    $exitCode = 1
    $restartFailure = $_
    if ($runtimeRecoveryRequired) {
        try {
            Restore-RuntimeAfterFailure `
                -RuntimeTaskName $RuntimeTaskName `
                -GetTaskState { (Get-RuntimeTask -TaskName $RuntimeTaskName).State.ToString() } `
                -StartTask $startRuntime `
                -TestHealth $testHealth `
                -WriteLog $writeLog
        } catch {
            & $writeLog "Runtime recovery failed: $($_.Exception.Message)"
        }
    }
    & $writeLog "Daily restart failed: $($restartFailure.Exception.Message)"
    Write-Error $restartFailure
} finally {
    if ($null -ne $lockHandle) {
        $lockHandle.Dispose()
    }
}

exit $exitCode
