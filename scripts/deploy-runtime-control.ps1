function Select-RuntimeProcessRoots {
    param([Parameter(Mandatory = $true)][AllowEmptyCollection()][object[]]$Processes)

    $processIds = @{}
    foreach ($process in $Processes) {
        $processIds[[int]$process.ProcessId] = $true
    }

    return @($Processes | Where-Object {
        -not $processIds.ContainsKey([int]$_.ParentProcessId)
    })
}

function Invoke-TaskKillProcessTree {
    param([Parameter(Mandatory = $true)][int]$ProcessId)

    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        $output = @(& taskkill.exe /PID $ProcessId /T /F 2>&1)
        $commandExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }

    return [pscustomobject]@{
        ExitCode = $commandExitCode
        Output = $output
    }
}

function Stop-ProjectRuntimeProcessTrees {
    param(
        [Parameter(Mandatory = $true)][AllowEmptyCollection()][object[]]$Processes,
        [Parameter(Mandatory = $true)][string]$Repository,
        [scriptblock]$ProcessExists = {
            param([int]$ProcessId)
            return $null -ne (Get-Process -Id $ProcessId -ErrorAction SilentlyContinue)
        },
        [scriptblock]$StopProcessTree = {
            param([int]$ProcessId)
            return Invoke-TaskKillProcessTree -ProcessId $ProcessId
        },
        [scriptblock]$WriteLog = {
            param([string]$Message)
            Write-Host $Message
        }
    )

    foreach ($process in $Processes) {
        $evidence = "$($process.ExecutablePath) $($process.CommandLine)"
        if ($evidence.IndexOf($Repository, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
            throw "Refusing to stop PID $($process.ProcessId) because it is not owned by repository '$Repository'."
        }
    }

    $rootProcesses = @(Select-RuntimeProcessRoots -Processes $Processes)
    $rootProcessIds = @{}
    foreach ($process in $rootProcesses) {
        $rootProcessIds[[int]$process.ProcessId] = $true
    }
    $orderedProcesses = @($rootProcesses) + @($Processes | Where-Object {
        -not $rootProcessIds.ContainsKey([int]$_.ProcessId)
    })

    foreach ($process in $orderedProcesses) {
        $processId = [int]$process.ProcessId
        if (-not (& $ProcessExists $processId)) {
            continue
        }

        & $WriteLog "Stopping project runtime process tree PID $processId."
        $result = & $StopProcessTree $processId
        foreach ($line in @($result.Output)) {
            & $WriteLog $line.ToString()
        }
        if ($result.ExitCode -ne 0 -and (& $ProcessExists $processId)) {
            throw "Failed to stop project runtime PID $processId."
        }
    }
}

function Restore-RuntimeAfterFailure {
    param(
        [Parameter(Mandatory = $true)][string]$RuntimeTaskName,
        [Parameter(Mandatory = $true)][scriptblock]$GetTaskState,
        [Parameter(Mandatory = $true)][scriptblock]$StartTask,
        [Parameter(Mandatory = $true)][scriptblock]$TestHealth,
        [scriptblock]$WriteLog = {
            param([string]$Message)
            Write-Host $Message
        }
    )

    $state = & $GetTaskState
    if ($state -ne "Running") {
        & $WriteLog "Recovering scheduled task '$RuntimeTaskName' after a failed restart."
        & $StartTask
    }
    if (-not (& $TestHealth)) {
        throw "Scheduled task '$RuntimeTaskName' recovery did not become healthy."
    }
    & $WriteLog "Scheduled task '$RuntimeTaskName' recovered after a failed restart."
}

# Writes a timestamped line to the console and to the deployment log.
function Write-DeployLog {
    param(
        [Parameter(Mandatory = $true)][string]$LogPath,
        [Parameter(Mandatory = $true)][AllowEmptyString()][string]$Message
    )

    $line = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $Message"
    Write-Host $line
    Add-Content -LiteralPath $LogPath -Value $line -Encoding UTF8
}

# Opens the lock file exclusively, so a deployment and a restart never run at the same time.
# Throws an IOException while another process holds it.
function Open-DeployLock {
    param([Parameter(Mandatory = $true)][string]$Path)

    return [System.IO.File]::Open(
        $Path,
        [System.IO.FileMode]::OpenOrCreate,
        [System.IO.FileAccess]::ReadWrite,
        [System.IO.FileShare]::None
    )
}

# Returns whether the runtime reports status ok at the health URL within the timeout.
function Test-Health {
    param(
        [Parameter(Mandatory = $true)][string]$HealthUrl,
        [Parameter(Mandatory = $true)][int]$TimeoutSeconds,
        [Parameter(Mandatory = $true)][scriptblock]$WriteLog
    )

    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    do {
        try {
            $response = Invoke-RestMethod -Method Get -Uri $HealthUrl -TimeoutSec 5
            if ($response.status -eq "ok") {
                return $true
            }
        } catch {
            & $WriteLog "Health check pending: $($_.Exception.Message)"
        }
        Start-Sleep -Seconds 2
    } while ([DateTime]::UtcNow -lt $deadline)

    return $false
}

# Returns the runtime scheduled task, and throws when it is not registered.
function Get-RuntimeTask {
    param([Parameter(Mandatory = $true)][string]$TaskName)

    return Get-ScheduledTask -TaskName $TaskName -TaskPath "\" -ErrorAction Stop
}

# Stops the runtime scheduled task and the project processes still listening on its ports.
function Stop-RuntimeTask {
    param(
        [Parameter(Mandatory = $true)][string]$TaskName,
        [Parameter(Mandatory = $true)][int[]]$Ports,
        [Parameter(Mandatory = $true)][string]$Repository,
        [Parameter(Mandatory = $true)][scriptblock]$WriteLog
    )

    $task = Get-RuntimeTask -TaskName $TaskName
    if ($task.State -eq "Running") {
        & $WriteLog "Stopping scheduled task '$TaskName'."
        Stop-ScheduledTask -TaskName $TaskName -TaskPath "\"

        $deadline = [DateTime]::UtcNow.AddSeconds(30)
        do {
            Start-Sleep -Milliseconds 500
            $task = Get-RuntimeTask -TaskName $TaskName
        } while ($task.State -eq "Running" -and [DateTime]::UtcNow -lt $deadline)

        if ($task.State -eq "Running") {
            throw "Scheduled task '$TaskName' did not stop within 30 seconds."
        }
    }

    Start-Sleep -Seconds 2
    $listeners = @(Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
        Where-Object { $_.LocalPort -in $Ports })
    $processIds = @($listeners | Select-Object -ExpandProperty OwningProcess -Unique)
    $runtimeProcesses = @()

    foreach ($processId in $processIds) {
        $process = Get-CimInstance Win32_Process -Filter "ProcessId = $processId" -ErrorAction SilentlyContinue
        if ($null -ne $process) {
            $runtimeProcesses += $process
        }
    }

    Stop-ProjectRuntimeProcessTrees `
        -Processes $runtimeProcesses `
        -Repository $Repository `
        -WriteLog $WriteLog

    $deadline = [DateTime]::UtcNow.AddSeconds(30)
    do {
        $listeners = @(Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
            Where-Object { $_.LocalPort -in $Ports })
        if ($listeners.Count -eq 0) {
            break
        }
        Start-Sleep -Milliseconds 500
    } while ([DateTime]::UtcNow -lt $deadline)

    if ($listeners.Count -ne 0) {
        throw "Project runtime ports remained open after shutdown: $($listeners.LocalPort -join ',')."
    }
}

# Starts the runtime scheduled task without waiting for it to become healthy.
function Start-RuntimeTask {
    param(
        [Parameter(Mandatory = $true)][string]$TaskName,
        [Parameter(Mandatory = $true)][scriptblock]$WriteLog
    )

    & $WriteLog "Starting scheduled task '$TaskName'."
    Start-ScheduledTask -TaskName $TaskName -TaskPath "\"
}

# Copies the installed distribution to the release folder of the commit, replacing an earlier copy of it.
function Publish-Release {
    param(
        [Parameter(Mandatory = $true)][string]$InstallPath,
        [Parameter(Mandatory = $true)][string]$ReleasesPath,
        [Parameter(Mandatory = $true)][string]$Sha
    )

    $releasePath = Join-Path $ReleasesPath $Sha
    if (Test-Path -LiteralPath $releasePath) {
        Remove-Item -LiteralPath $releasePath -Recurse -Force
    }
    New-Item -ItemType Directory -Path $ReleasesPath -Force | Out-Null
    Copy-Item -LiteralPath $InstallPath -Destination $releasePath -Recurse
}

# Points the current junction, which the runtime runs from, at the release folder.
function Switch-CurrentRelease {
    param(
        [Parameter(Mandatory = $true)][string]$CurrentPath,
        [Parameter(Mandatory = $true)][string]$ReleasePath
    )

    if (Test-Path -LiteralPath $CurrentPath) {
        # Deleting the junction itself leaves the release it points at untouched.
        [System.IO.Directory]::Delete($CurrentPath)
    }
    New-Item -ItemType Junction -Path $CurrentPath -Target $ReleasePath | Out-Null
}

# Restores the database from the earliest backup taken since the given time, which the application took before the
# failed release migrated the database, and keeps the failed database as <name>-failed-<sha>.sqlite beside the
# backups. Returns what was done.
function Restore-DatabaseBackup {
    param(
        [Parameter(Mandatory = $true)][string]$DatabasePath,
        [Parameter(Mandatory = $true)][datetime]$Since,
        [Parameter(Mandatory = $true)][string]$FailedSha,
        [Parameter(Mandatory = $true)][scriptblock]$WriteLog
    )

    $backupsPath = Join-Path (Split-Path -Parent $DatabasePath) "backups"
    $databaseName = [System.IO.Path]::GetFileNameWithoutExtension($DatabasePath)
    $backups = if (Test-Path -LiteralPath $backupsPath) {
        Get-ChildItem -Path (Join-Path $backupsPath "$databaseName-pre-V*.sqlite") -File
    } else {
        @()
    }
    $earliestBackup = $backups |
        Where-Object { $_.CreationTimeUtc -ge $Since.ToUniversalTime() } |
        Sort-Object CreationTimeUtc |
        Select-Object -First 1
    if ($null -eq $earliestBackup) {
        return "The database was not migrated."
    }

    & $WriteLog "Restoring the database from $($earliestBackup.Name)."
    Move-Item -LiteralPath $DatabasePath -Destination (Join-Path $backupsPath "$databaseName-failed-$FailedSha.sqlite") -Force
    Copy-Item -LiteralPath $earliestBackup.FullName -Destination $DatabasePath
    foreach ($journal in @("$DatabasePath-wal", "$DatabasePath-shm")) {
        if (Test-Path -LiteralPath $journal) {
            Remove-Item -LiteralPath $journal -Force
        }
    }
    return "Restored the database from $($earliestBackup.Name)."
}

# Stops the runtime, starts it again from the previous release with the database restored to before the failed
# release migrated it, or from the same release when there is no previous one, and returns what the recovery achieved.
function Restore-PreviousRelease {
    param(
        [Parameter(Mandatory = $true)][string]$ReleasesPath,
        [Parameter(Mandatory = $true)][string]$CurrentPath,
        [Parameter(Mandatory = $true)][string]$DatabasePath,
        [Parameter(Mandatory = $true)][string]$FailedSha,
        [Parameter(Mandatory = $true)][AllowEmptyString()][string]$PreviousSha,
        [Parameter(Mandatory = $true)][datetime]$DeploymentStartedAt,
        [Parameter(Mandatory = $true)][scriptblock]$StopRuntime,
        [Parameter(Mandatory = $true)][scriptblock]$StartRuntime,
        [Parameter(Mandatory = $true)][scriptblock]$TestHealth,
        [Parameter(Mandatory = $true)][scriptblock]$WriteLog
    )

    try {
        & $StopRuntime
        if ($PreviousSha -ne "" -and (Test-Path -LiteralPath (Join-Path $ReleasesPath $PreviousSha))) {
            & $WriteLog "Rolling back to release $PreviousSha."
            Switch-CurrentRelease -CurrentPath $CurrentPath -ReleasePath (Join-Path $ReleasesPath $PreviousSha)
            $databaseRestore = Restore-DatabaseBackup `
                -DatabasePath $DatabasePath `
                -Since $DeploymentStartedAt `
                -FailedSha $FailedSha `
                -WriteLog $WriteLog
            $recovery = "Rolled back to $PreviousSha. $databaseRestore"
        } else {
            & $WriteLog "No previous release to roll back to; restarting the failed release."
            $recovery = "Restarted the failed release, as there is no previous one."
        }
        & $StartRuntime
        if (-not (& $TestHealth)) {
            return "Recovery did not become healthy."
        }
        return $recovery
    } catch {
        return "Recovery failed: $($_.Exception.Message)"
    }
}

# Stops the runtime and starts it from the release of the commit. When that fails or the release does not become
# healthy, restores the previous release and the database it ran on, and throws with the failure and what the
# recovery achieved.
function Install-Release {
    param(
        [Parameter(Mandatory = $true)][string]$ReleasesPath,
        [Parameter(Mandatory = $true)][string]$CurrentPath,
        [Parameter(Mandatory = $true)][string]$DatabasePath,
        [Parameter(Mandatory = $true)][string]$Sha,
        [Parameter(Mandatory = $true)][AllowEmptyString()][string]$PreviousSha,
        [Parameter(Mandatory = $true)][scriptblock]$StopRuntime,
        [Parameter(Mandatory = $true)][scriptblock]$StartRuntime,
        [Parameter(Mandatory = $true)][scriptblock]$TestHealth,
        [Parameter(Mandatory = $true)][scriptblock]$WriteLog
    )

    # The old release never migrates while it stops, so a backup taken after this moment belongs to the new release.
    $deploymentStartedAt = [DateTime]::UtcNow
    try {
        & $StopRuntime
        Switch-CurrentRelease -CurrentPath $CurrentPath -ReleasePath (Join-Path $ReleasesPath $Sha)
        & $StartRuntime
        if (-not (& $TestHealth)) {
            throw "Release $Sha did not become healthy."
        }
    } catch {
        $failure = $_.Exception.Message
        & $WriteLog "Release $Sha failed: $failure"
        $recovery = Restore-PreviousRelease `
            -ReleasesPath $ReleasesPath `
            -CurrentPath $CurrentPath `
            -DatabasePath $DatabasePath `
            -FailedSha $Sha `
            -PreviousSha $PreviousSha `
            -DeploymentStartedAt $deploymentStartedAt `
            -StopRuntime $StopRuntime `
            -StartRuntime $StartRuntime `
            -TestHealth $TestHealth `
            -WriteLog $WriteLog
        throw "$failure $recovery"
    }
}

# Deletes the oldest releases until the given count remains, never deleting the kept ones.
function Remove-OldReleases {
    param(
        [Parameter(Mandatory = $true)][string]$ReleasesPath,
        [Parameter(Mandatory = $true)][int]$Count,
        [Parameter(Mandatory = $true)][AllowEmptyString()][string[]]$Keep
    )

    $releases = @(Get-ChildItem -LiteralPath $ReleasesPath -Directory | Sort-Object CreationTimeUtc -Descending)
    $keptCount = @($releases | Where-Object { $_.Name -in $Keep }).Count
    $releases |
        Where-Object { $_.Name -notin $Keep } |
        Select-Object -Skip ([Math]::Max(0, $Count - $keptCount)) |
        Remove-Item -Recurse -Force
}

# Returns the commit recorded in the file, or an empty string when nothing is recorded yet.
function Read-RecordedSha {
    param([Parameter(Mandatory = $true)][string]$Path)

    if (-not (Test-Path -LiteralPath $Path)) {
        return ""
    }
    return (Get-Content -LiteralPath $Path -Raw).Trim()
}

# Records the commit in the file, replacing it whole so that a reader never sees a partial write.
function Write-RecordedSha {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Sha
    )

    $temporaryPath = "$Path.tmp"
    Set-Content -LiteralPath $temporaryPath -Value $Sha -Encoding ASCII
    Move-Item -LiteralPath $temporaryPath -Destination $Path -Force
}

# Returns whether the commit is neither deployed already nor recorded as a failed deployment.
function Test-ShaAwaitsDeployment {
    param(
        [Parameter(Mandatory = $true)][string]$Sha,
        [Parameter(Mandatory = $true)][AllowEmptyString()][string]$DeployedSha,
        [Parameter(Mandatory = $true)][AllowEmptyString()][string]$FailedSha
    )

    return $Sha -ne $DeployedSha -and $Sha -ne $FailedSha
}

# Calls the GitHub REST API with the deploy token, sending the body as JSON when there is one, and returns the parsed
# response.
function Invoke-GitHubApi {
    param(
        [Parameter(Mandatory = $true)][string]$Method,
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Token,
        [hashtable]$Body = @{}
    )

    $request = @{
        Method = $Method
        Uri = "https://api.github.com$Path"
        Headers = @{
            Authorization = "Bearer $Token"
            Accept = "application/vnd.github+json"
            "X-GitHub-Api-Version" = "2022-11-28"
        }
    }
    if ($Body.Count -gt 0) {
        $request.Body = ConvertTo-Json -InputObject $Body -Compress
        $request.ContentType = "application/json"
    }
    return Invoke-RestMethod @request
}

# Returns the newest master commit whose push run of the CI workflow succeeded.
function Get-LatestPassedMasterSha {
    param(
        [Parameter(Mandatory = $true)][string]$Repository,
        [Parameter(Mandatory = $true)][string]$Token
    )

    $runs = Invoke-GitHubApi -Method Get -Token $Token `
        -Path "/repos/$Repository/actions/workflows/ci.yml/runs?branch=master&event=push&status=success&per_page=1"
    if ($runs.workflow_runs.Count -eq 0) {
        throw "No master commit has passed CI yet."
    }
    return $runs.workflow_runs[0].head_sha
}

# Records a deployment of the commit to the production environment on GitHub and returns its id.
function New-GitHubDeployment {
    param(
        [Parameter(Mandatory = $true)][string]$Repository,
        [Parameter(Mandatory = $true)][string]$Token,
        [Parameter(Mandatory = $true)][string]$Sha
    )

    $deployment = Invoke-GitHubApi -Method Post -Token $Token -Path "/repos/$Repository/deployments" -Body @{
        ref = $Sha
        environment = "production"
        auto_merge = $false
        required_contexts = @()
    }
    return $deployment.id
}

# Sets the state of the GitHub deployment, with the description cut to the 140 characters GitHub accepts. A failure
# is logged rather than thrown, since the deployment it reports on goes ahead or has already happened either way.
function Set-GitHubDeploymentStatus {
    param(
        [Parameter(Mandatory = $true)][string]$Repository,
        [Parameter(Mandatory = $true)][string]$Token,
        [Parameter(Mandatory = $true)][long]$DeploymentId,
        [Parameter(Mandatory = $true)][ValidateSet("in_progress", "success", "failure")][string]$State,
        [Parameter(Mandatory = $true)][string]$Description,
        [Parameter(Mandatory = $true)][scriptblock]$WriteLog
    )

    $maximumLength = 140
    if ($Description.Length -gt $maximumLength) {
        $Description = $Description.Substring(0, $maximumLength - 3) + "..."
    }
    try {
        $null = Invoke-GitHubApi -Method Post -Token $Token -Path "/repos/$Repository/deployments/$DeploymentId/statuses" -Body @{
            state = $State
            description = $Description
        }
    } catch {
        & $WriteLog "Recording the $State state of the deployment on GitHub failed: $($_.Exception.Message)"
    }
}
