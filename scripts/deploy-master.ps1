#Requires -Version 5.1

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
# The same database path as dbPath in app/src/main/resources/application.yaml, which the runtime resolves against the
# repository it starts in.
$configuredDatabasePath = if ([string]::IsNullOrWhiteSpace($env:DB_PATH)) { "db\homeAssistant.sqlite" } else { $env:DB_PATH }
$databasePath = [System.IO.Path]::Combine($repository, $configuredDatabasePath)
$deployDirectory = Join-Path $repository "runtime\deploy"
$logPath = Join-Path $deployDirectory "deploy.log"
$lockPath = Join-Path $deployDirectory "deploy.lock"
$deployedShaPath = Join-Path $deployDirectory "deployed-sha.txt"
$releasesPath = Join-Path $repository "runtime\releases"
$currentPath = Join-Path $repository "runtime\current"
$gradle = Join-Path $repository "gradlew.bat"
$lockHandle = $null
$exitCode = 0

New-Item -ItemType Directory -Path $deployDirectory -Force | Out-Null

$writeLog = {
    param([Parameter(Mandatory = $true)][AllowEmptyString()][string]$Message)

    Write-DeployLog -LogPath $logPath -Message $Message
}

function Invoke-LoggedCommand {
    param(
        [Parameter(Mandatory = $true)][string]$FilePath,
        [Parameter(Mandatory = $true)][string[]]$Arguments
    )

    & $writeLog "Running: $FilePath $($Arguments -join ' ')"
    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        $output = & $FilePath @Arguments 2>&1
        $commandExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    foreach ($line in $output) {
        & $writeLog $line.ToString()
    }
    if ($commandExitCode -ne 0) {
        throw "Command failed with exit code ${commandExitCode}: $FilePath $($Arguments -join ' ')"
    }
    return ($output -join [Environment]::NewLine).Trim()
}

function Invoke-Git {
    param([Parameter(Mandatory = $true)][string[]]$Arguments)

    return Invoke-LoggedCommand -FilePath "git" -Arguments (@("-C", $repository) + $Arguments)
}

$stopRuntime = {
    Stop-RuntimeTask -TaskName $RuntimeTaskName -Ports $RuntimePorts -Repository $repository -WriteLog $writeLog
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

    & $writeLog "Checking origin/master for deployment."

    if (-not (Test-Path -LiteralPath $gradle -PathType Leaf)) {
        throw "Gradle wrapper was not found: $gradle"
    }

    $repositoryTopLevel = Invoke-Git -Arguments @("rev-parse", "--show-toplevel")
    if ([System.IO.Path]::GetFullPath($repositoryTopLevel) -ne [System.IO.Path]::GetFullPath($repository)) {
        throw "RepositoryPath must point to the Git worktree root: $repository"
    }

    $branch = Invoke-Git -Arguments @("branch", "--show-current")
    if ($branch -ne "master") {
        throw "Automatic deployment requires the master branch; current branch is '$branch'."
    }

    $worktreeStatus = Invoke-Git -Arguments @("status", "--porcelain", "--untracked-files=normal")
    if (-not [string]::IsNullOrWhiteSpace($worktreeStatus)) {
        throw "The worktree is not clean. Commit or remove local changes before automatic deployment."
    }

    $null = Invoke-Git -Arguments @("fetch", "--prune", "origin", "master")
    $localSha = Invoke-Git -Arguments @("rev-parse", "HEAD")
    $remoteSha = Invoke-Git -Arguments @("rev-parse", "origin/master")
    $deployedSha = if (Test-Path -LiteralPath $deployedShaPath) {
        (Get-Content -LiteralPath $deployedShaPath -Raw).Trim()
    } else {
        ""
    }

    if ($localSha -ne $remoteSha) {
        & git -C $repository merge-base --is-ancestor $localSha $remoteSha
        if ($LASTEXITCODE -ne 0) {
            throw "Local master is not a strict fast-forward of origin/master. Resolve it manually."
        }

        $null = Get-RuntimeTask -TaskName $RuntimeTaskName
        $null = Invoke-Git -Arguments @("merge", "--ff-only", "origin/master")
        $localSha = Invoke-Git -Arguments @("rev-parse", "HEAD")
    }

    if ($deployedSha -eq $localSha) {
        & $writeLog "No new commit to deploy ($localSha)."
        return
    }

    $null = Get-RuntimeTask -TaskName $RuntimeTaskName
    Push-Location -LiteralPath $repository
    try {
        $null = Invoke-LoggedCommand -FilePath $gradle -Arguments @("--no-daemon", "test", "check")
    } finally {
        Pop-Location
    }

    Push-Location -LiteralPath $repository
    try {
        $null = Invoke-LoggedCommand -FilePath $gradle -Arguments @("--no-daemon", ":app:installDist")
    } finally {
        Pop-Location
    }
    Publish-Release -InstallPath (Join-Path $repository "app\build\install\app") -ReleasesPath $releasesPath -Sha $localSha

    Install-Release `
        -ReleasesPath $releasesPath `
        -CurrentPath $currentPath `
        -DatabasePath $databasePath `
        -Sha $localSha `
        -PreviousSha $deployedSha `
        -StopRuntime $stopRuntime `
        -StartRuntime $startRuntime `
        -TestHealth $testHealth `
        -WriteLog $writeLog

    $temporaryShaPath = "$deployedShaPath.tmp"
    Set-Content -LiteralPath $temporaryShaPath -Value $localSha -Encoding ASCII
    Move-Item -LiteralPath $temporaryShaPath -Destination $deployedShaPath -Force
    Remove-OldReleases -ReleasesPath $releasesPath -Count 3 -Keep @($localSha, $deployedSha)
    & $writeLog "Deployment completed successfully: $localSha"
} catch {
    $exitCode = 1
    & $writeLog "Deployment failed: $($_.Exception.Message)"
    Write-Error $_
} finally {
    if ($null -ne $lockHandle) {
        $lockHandle.Dispose()
    }
}

exit $exitCode
