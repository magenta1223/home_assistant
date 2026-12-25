#Requires -Version 5.1

[CmdletBinding()]
param(
    [string]$RepositoryPath,
    [string]$RuntimeTaskName = "HomeSecondBrain",
    [string]$HealthUrl = "http://127.0.0.1:8080/health",
    [int[]]$RuntimePorts = @(8080, 11435),
    [ValidateRange(10, 600)][int]$HealthTimeoutSeconds = 180,
    [string]$GitHubRepository = "magenta1223/home_assistant"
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
$failedShaPath = Join-Path $deployDirectory "failed-sha.txt"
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

    if ([string]::IsNullOrWhiteSpace($env:GITHUB_DEPLOY_TOKEN)) {
        throw "GITHUB_DEPLOY_TOKEN is not set, so the commits that passed CI cannot be looked up and deployments cannot be recorded."
    }
    $token = $env:GITHUB_DEPLOY_TOKEN
    $sha = Get-LatestPassedMasterSha -Repository $GitHubRepository -Token $token
    $deployedSha = Read-RecordedSha -Path $deployedShaPath
    $failedSha = Read-RecordedSha -Path $failedShaPath
    # Runs every few minutes, so a run with nothing to deploy leaves no log line.
    if (-not (Test-ShaAwaitsDeployment -Sha $sha -DeployedSha $deployedSha -FailedSha $failedSha)) {
        return
    }

    & $writeLog "Deploying $sha, the latest master commit that passed CI."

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
    & git -C $repository merge-base --is-ancestor HEAD $sha
    if ($LASTEXITCODE -ne 0) {
        throw "Commit $sha is not a fast-forward of local master. Resolve it manually."
    }

    $null = Get-RuntimeTask -TaskName $RuntimeTaskName
    $null = Invoke-Git -Arguments @("merge", "--ff-only", $sha)

    $deploymentId = New-GitHubDeployment -Repository $GitHubRepository -Token $token -Sha $sha
    Set-GitHubDeploymentStatus -Repository $GitHubRepository -Token $token -DeploymentId $deploymentId `
        -State in_progress -Description "Building and starting $sha." -WriteLog $writeLog
    try {
        Push-Location -LiteralPath $repository
        try {
            $null = Invoke-LoggedCommand -FilePath $gradle -Arguments @("--no-daemon", ":app:installDist")
        } finally {
            Pop-Location
        }
        Publish-Release -InstallPath (Join-Path $repository "app\build\install\app") -ReleasesPath $releasesPath -Sha $sha

        Install-Release `
            -ReleasesPath $releasesPath `
            -CurrentPath $currentPath `
            -DatabasePath $databasePath `
            -Sha $sha `
            -PreviousSha $deployedSha `
            -StopRuntime $stopRuntime `
            -StartRuntime $startRuntime `
            -TestHealth $testHealth `
            -WriteLog $writeLog
    } catch {
        # Recorded so that the next run waits for a newer passing commit instead of taking the runtime down again.
        Write-RecordedSha -Path $failedShaPath -Sha $sha
        Set-GitHubDeploymentStatus -Repository $GitHubRepository -Token $token -DeploymentId $deploymentId `
            -State failure -Description $_.Exception.Message -WriteLog $writeLog
        throw
    }

    Write-RecordedSha -Path $deployedShaPath -Sha $sha
    Set-GitHubDeploymentStatus -Repository $GitHubRepository -Token $token -DeploymentId $deploymentId `
        -State success -Description "Deployed $sha." -WriteLog $writeLog
    Remove-OldReleases -ReleasesPath $releasesPath -Count 3 -Keep @($sha, $deployedSha)
    & $writeLog "Deployment completed successfully: $sha"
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
