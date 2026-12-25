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
        & $WriteLog "Recovering scheduled task '$RuntimeTaskName' after a failed deployment or restart."
        & $StartTask
    }
    if (-not (& $TestHealth)) {
        throw "Scheduled task '$RuntimeTaskName' recovery did not become healthy."
    }
    & $WriteLog "Scheduled task '$RuntimeTaskName' recovered after a failed deployment or restart."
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
