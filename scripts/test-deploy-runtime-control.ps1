#Requires -Version 5.1

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest
. (Join-Path $PSScriptRoot "deploy-runtime-control.ps1")

$testsPassed = 0
$testDirectories = [System.Collections.Generic.List[string]]::new()

function Assert-Equal {
    param(
        [Parameter(Mandatory = $true)]$Expected,
        [Parameter(Mandatory = $true)]$Actual,
        [Parameter(Mandatory = $true)][string]$Message
    )

    if ($Expected -ne $Actual) {
        throw "$Message Expected '$Expected' but got '$Actual'."
    }
}

function Assert-Throws {
    param(
        [Parameter(Mandatory = $true)][scriptblock]$Operation,
        [Parameter(Mandatory = $true)][string]$Pattern
    )

    try {
        & $Operation
    } catch {
        if ($_.Exception.Message -notlike $Pattern) {
            throw "Expected error '$Pattern' but got '$($_.Exception.Message)'."
        }
        return
    }
    throw "Expected operation to fail with '$Pattern'."
}

function Invoke-Test {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][scriptblock]$Test
    )

    & $Test
    $script:testsPassed++
    Write-Host "PASS $Name"
}

function New-TestProcess {
    param(
        [Parameter(Mandatory = $true)][int]$ProcessId,
        [Parameter(Mandatory = $true)][int]$ParentProcessId,
        [string]$Repository = "C:\homeServers"
    )

    return [pscustomobject]@{
        ProcessId = $ProcessId
        ParentProcessId = $ParentProcessId
        ExecutablePath = "$Repository\runtime\process-$ProcessId.exe"
        CommandLine = "$Repository\runtime\process-$ProcessId.exe serve"
    }
}

function New-TestDirectory {
    $path = Join-Path ([System.IO.Path]::GetTempPath()) "deploy-test-$([guid]::NewGuid())"
    New-Item -ItemType Directory -Path $path | Out-Null
    $script:testDirectories.Add($path)
    return $path
}

function New-TestRelease {
    param(
        [Parameter(Mandatory = $true)][string]$ReleasesPath,
        [Parameter(Mandatory = $true)][string]$Sha,
        [datetime]$CreatedAt = [DateTime]::UtcNow
    )

    $release = New-Item -ItemType Directory -Path (Join-Path $ReleasesPath $Sha) -Force
    Set-Content -LiteralPath (Join-Path $release.FullName "release.txt") -Value $Sha
    $release.CreationTimeUtc = $CreatedAt
}

function Get-CurrentReleaseSha {
    param([Parameter(Mandatory = $true)][string]$CurrentPath)

    return (Get-Content -LiteralPath (Join-Path $CurrentPath "release.txt")).Trim()
}

function New-TestDatabaseFile {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Content,
        [datetime]$CreatedAt = [DateTime]::UtcNow
    )

    New-Item -ItemType Directory -Path (Split-Path -Parent $Path) -Force | Out-Null
    Set-Content -LiteralPath $Path -Value $Content
    (Get-Item -LiteralPath $Path).CreationTimeUtc = $CreatedAt
}

function Install-TestRelease {
    param(
        [Parameter(Mandatory = $true)][string]$Root,
        [Parameter(Mandatory = $true)][string]$Sha,
        [Parameter(Mandatory = $true)][AllowEmptyString()][string]$PreviousSha,
        [Parameter(Mandatory = $true)][scriptblock]$TestHealth,
        [Parameter(Mandatory = $true)][hashtable]$State,
        [scriptblock]$OnStart = { }
    )

    Install-Release `
        -ReleasesPath (Join-Path $Root "releases") `
        -CurrentPath (Join-Path $Root "current") `
        -DatabasePath (Join-Path $Root "db\homeAssistant.sqlite") `
        -Sha $Sha `
        -PreviousSha $PreviousSha `
        -StopRuntime { } `
        -StartRuntime {
            $State.Starts++
            & $OnStart
        }.GetNewClosure() `
        -TestHealth $TestHealth `
        -WriteLog { param([string]$Message) }
}

Invoke-Test "selects only the root of one runtime process tree" {
    $processes = @(
        New-TestProcess -ProcessId 100 -ParentProcessId 50
        New-TestProcess -ProcessId 200 -ParentProcessId 100
        New-TestProcess -ProcessId 300 -ParentProcessId 100
    )

    $roots = @(Select-RuntimeProcessRoots -Processes $processes)

    Assert-Equal 1 $roots.Count "Exactly one root should be selected."
    Assert-Equal 100 $roots[0].ProcessId "The parent listener should be the root."
}

Invoke-Test "stops a parent tree only once when it owns child listeners" {
    $processes = @(
        New-TestProcess -ProcessId 100 -ParentProcessId 50
        New-TestProcess -ProcessId 200 -ParentProcessId 100
        New-TestProcess -ProcessId 300 -ParentProcessId 100
    )
    $state = @{
        Existing = @{ 100 = $true; 200 = $true; 300 = $true }
        Calls = [System.Collections.Generic.List[int]]::new()
    }
    $processExists = {
        param([int]$ProcessId)
        return $state.Existing.ContainsKey($ProcessId)
    }.GetNewClosure()
    $stopTree = {
        param([int]$ProcessId)
        $state.Calls.Add($ProcessId)
        $state.Existing.Clear()
        return [pscustomobject]@{ ExitCode = 0; Output = @("stopped") }
    }.GetNewClosure()

    Stop-ProjectRuntimeProcessTrees `
        -Processes $processes `
        -Repository "C:\homeServers" `
        -ProcessExists $processExists `
        -StopProcessTree $stopTree `
        -WriteLog { param([string]$Message) }

    Assert-Equal 1 $state.Calls.Count "Only one tree stop should run."
    Assert-Equal 100 $state.Calls[0] "The root process should be stopped."
}

Invoke-Test "stops a remaining child when its parent already disappeared" {
    $processes = @(
        New-TestProcess -ProcessId 100 -ParentProcessId 50
        New-TestProcess -ProcessId 200 -ParentProcessId 100
    )
    $state = @{
        Existing = @{ 200 = $true }
        Calls = [System.Collections.Generic.List[int]]::new()
    }
    $processExists = {
        param([int]$ProcessId)
        return $state.Existing.ContainsKey($ProcessId)
    }.GetNewClosure()
    $stopTree = {
        param([int]$ProcessId)
        $state.Calls.Add($ProcessId)
        $state.Existing.Remove($ProcessId)
        return [pscustomobject]@{ ExitCode = 0; Output = @("stopped") }
    }.GetNewClosure()

    Stop-ProjectRuntimeProcessTrees `
        -Processes $processes `
        -Repository "C:\homeServers" `
        -ProcessExists $processExists `
        -StopProcessTree $stopTree `
        -WriteLog { param([string]$Message) }

    Assert-Equal 1 $state.Calls.Count "Only the remaining child should be stopped."
    Assert-Equal 200 $state.Calls[0] "The remaining child process should be stopped."
}

Invoke-Test "accepts a nonzero stop result when the process disappeared" {
    $process = New-TestProcess -ProcessId 100 -ParentProcessId 50
    $state = @{ Existing = $true; Calls = 0 }
    $processExists = {
        param([int]$ProcessId)
        return $state.Existing
    }.GetNewClosure()
    $stopTree = {
        param([int]$ProcessId)
        $state.Calls++
        $state.Existing = $false
        return [pscustomobject]@{ ExitCode = 128; Output = @("process not found") }
    }.GetNewClosure()

    Stop-ProjectRuntimeProcessTrees `
        -Processes @($process) `
        -Repository "C:\homeServers" `
        -ProcessExists $processExists `
        -StopProcessTree $stopTree `
        -WriteLog { param([string]$Message) }

    Assert-Equal 1 $state.Calls "The process tree stop should be attempted once."
}

Invoke-Test "captures taskkill stderr and exit code without terminating early" {
    $result = Invoke-TaskKillProcessTree -ProcessId ([int]::MaxValue)

    if ($result.ExitCode -eq 0) {
        throw "taskkill should report a nonzero exit code for a nonexistent PID."
    }
    if (@($result.Output).Count -eq 0) {
        throw "taskkill diagnostic output should be captured."
    }
}

Invoke-Test "rejects a nonzero stop result when the process remains" {
    $process = New-TestProcess -ProcessId 100 -ParentProcessId 50
    $processExists = { param([int]$ProcessId) return $true }
    $stopTree = {
        param([int]$ProcessId)
        return [pscustomobject]@{ ExitCode = 1; Output = @("access denied") }
    }

    Assert-Throws -Pattern "Failed to stop project runtime PID 100.*" -Operation {
        Stop-ProjectRuntimeProcessTrees `
            -Processes @($process) `
            -Repository "C:\homeServers" `
            -ProcessExists $processExists `
            -StopProcessTree $stopTree `
            -WriteLog { param([string]$Message) }
    }
}

Invoke-Test "refuses to stop a process outside the repository" {
    $process = New-TestProcess -ProcessId 100 -ParentProcessId 50 -Repository "C:\other"

    Assert-Throws -Pattern "Refusing to stop PID 100*" -Operation {
        Stop-ProjectRuntimeProcessTrees `
            -Processes @($process) `
            -Repository "C:\homeServers" `
            -ProcessExists { param([int]$ProcessId) return $true } `
            -StopProcessTree { throw "must not be called" } `
            -WriteLog { param([string]$Message) }
    }
}

Invoke-Test "starts a stopped runtime during failure recovery" {
    $state = @{ TaskState = "Ready"; Starts = 0; HealthChecks = 0 }
    $getTaskState = { return $state.TaskState }.GetNewClosure()
    $startTask = {
        $state.Starts++
        $state.TaskState = "Running"
    }.GetNewClosure()
    $testHealth = {
        $state.HealthChecks++
        return $true
    }.GetNewClosure()

    Restore-RuntimeAfterFailure `
        -RuntimeTaskName "HomeSecondBrain" `
        -GetTaskState $getTaskState `
        -StartTask $startTask `
        -TestHealth $testHealth `
        -WriteLog { param([string]$Message) }

    Assert-Equal 1 $state.Starts "A stopped task should be started once."
    Assert-Equal 1 $state.HealthChecks "Recovery should verify health."
}

Invoke-Test "does not start an already running runtime during failure recovery" {
    $state = @{ Starts = 0 }
    $startTask = { $state.Starts++ }.GetNewClosure()

    Restore-RuntimeAfterFailure `
        -RuntimeTaskName "HomeSecondBrain" `
        -GetTaskState { return "Running" } `
        -StartTask $startTask `
        -TestHealth { return $true } `
        -WriteLog { param([string]$Message) }

    Assert-Equal 0 $state.Starts "A running task should not be started again."
}

Invoke-Test "reports recovery failure when health remains unavailable" {
    Assert-Throws -Pattern "Scheduled task 'HomeSecondBrain' recovery did not become healthy.*" -Operation {
        Restore-RuntimeAfterFailure `
            -RuntimeTaskName "HomeSecondBrain" `
            -GetTaskState { return "Ready" } `
            -StartTask { } `
            -TestHealth { return $false } `
            -WriteLog { param([string]$Message) }
    }
}

Invoke-Test "runs the new release when it becomes healthy" {
    $root = New-TestDirectory
    New-TestRelease -ReleasesPath "$root\releases" -Sha "old"
    New-TestRelease -ReleasesPath "$root\releases" -Sha "new"
    Switch-CurrentRelease -CurrentPath "$root\current" -ReleasePath "$root\releases\old"
    $state = @{ Starts = 0 }

    Install-TestRelease -Root $root -Sha "new" -PreviousSha "old" -TestHealth { return $true } -State $state

    Assert-Equal "new" (Get-CurrentReleaseSha -CurrentPath "$root\current") "The new release should run."
    Assert-Equal 1 $state.Starts "The runtime should start once."
}

Invoke-Test "rolls back to the previous release when the new one is unhealthy" {
    $root = New-TestDirectory
    New-TestRelease -ReleasesPath "$root\releases" -Sha "old"
    New-TestRelease -ReleasesPath "$root\releases" -Sha "new"
    Switch-CurrentRelease -CurrentPath "$root\current" -ReleasePath "$root\releases\old"
    $state = @{ Starts = 0 }
    $testHealth = { return $state.Starts -gt 1 }.GetNewClosure()

    Assert-Throws -Pattern "Release new did not become healthy. Rolled back to old.*" -Operation {
        Install-TestRelease -Root $root -Sha "new" -PreviousSha "old" -TestHealth $testHealth -State $state
    }

    Assert-Equal "old" (Get-CurrentReleaseSha -CurrentPath "$root\current") "The previous release should run."
    Assert-Equal 2 $state.Starts "The runtime should start again from the previous release."
}

Invoke-Test "restarts the failed release when there is no previous one" {
    $root = New-TestDirectory
    New-TestRelease -ReleasesPath "$root\releases" -Sha "new"
    $state = @{ Starts = 0 }

    Assert-Throws -Pattern "*Recovery did not become healthy." -Operation {
        Install-TestRelease -Root $root -Sha "new" -PreviousSha "" -TestHealth { return $false } -State $state
    }

    Assert-Equal "new" (Get-CurrentReleaseSha -CurrentPath "$root\current") "The failed release should be restarted."
    Assert-Equal 2 $state.Starts "The runtime should be started again."
}

Invoke-Test "keeps the named releases and fills the count with the newest others" {
    $root = New-TestDirectory
    $now = [DateTime]::UtcNow
    New-TestRelease -ReleasesPath "$root\releases" -Sha "current" -CreatedAt $now.AddDays(-9)
    New-TestRelease -ReleasesPath "$root\releases" -Sha "previous" -CreatedAt $now.AddDays(-8)
    New-TestRelease -ReleasesPath "$root\releases" -Sha "oldest" -CreatedAt $now.AddDays(-7)
    New-TestRelease -ReleasesPath "$root\releases" -Sha "older" -CreatedAt $now.AddDays(-6)
    New-TestRelease -ReleasesPath "$root\releases" -Sha "newest" -CreatedAt $now.AddDays(-5)

    Remove-OldReleases -ReleasesPath "$root\releases" -Count 3 -Keep @("current", "previous")

    $remaining = (Get-ChildItem -LiteralPath "$root\releases" -Directory | Sort-Object Name).Name -join ","
    Assert-Equal "current,newest,previous" $remaining "Only the kept releases and the newest one should remain."
}

Invoke-Test "restores the backup the failed release took before migrating and keeps the failed database" {
    $root = New-TestDirectory
    New-TestRelease -ReleasesPath "$root\releases" -Sha "old"
    New-TestRelease -ReleasesPath "$root\releases" -Sha "new"
    Switch-CurrentRelease -CurrentPath "$root\current" -ReleasePath "$root\releases\old"
    New-TestDatabaseFile -Path "$root\db\homeAssistant.sqlite" -Content "before"
    New-TestDatabaseFile -Path "$root\db\backups\homeAssistant-pre-V3-20261201-040000.sqlite" -Content "earlier deployment" `
        -CreatedAt ([DateTime]::UtcNow.AddDays(-1))
    $state = @{ Starts = 0 }
    $testHealth = { return $state.Starts -gt 1 }.GetNewClosure()
    $migrate = {
        if ($state.Starts -eq 1) {
            New-TestDatabaseFile -Path "$root\db\backups\homeAssistant-pre-V4-20261225-040000.sqlite" -Content "before"
            Set-Content -LiteralPath "$root\db\homeAssistant.sqlite" -Value "after V4"
            Set-Content -LiteralPath "$root\db\homeAssistant.sqlite-wal" -Value "after V4 journal"
        }
    }.GetNewClosure()

    Assert-Throws -Pattern "*Rolled back to old. Restored the database from homeAssistant-pre-V4-*" -Operation {
        Install-TestRelease -Root $root -Sha "new" -PreviousSha "old" -TestHealth $testHealth -State $state -OnStart $migrate
    }

    Assert-Equal "before" (Get-Content -LiteralPath "$root\db\homeAssistant.sqlite") "The database should be restored."
    Assert-Equal $false (Test-Path -LiteralPath "$root\db\homeAssistant.sqlite-wal") "The failed journal should be removed."
    Assert-Equal "after V4" (Get-Content -LiteralPath "$root\db\backups\homeAssistant-failed-new.sqlite") `
        "The failed database should be kept."
}

Invoke-Test "leaves the database alone when the failed release did not migrate it" {
    $root = New-TestDirectory
    New-TestRelease -ReleasesPath "$root\releases" -Sha "old"
    New-TestRelease -ReleasesPath "$root\releases" -Sha "new"
    Switch-CurrentRelease -CurrentPath "$root\current" -ReleasePath "$root\releases\old"
    New-TestDatabaseFile -Path "$root\db\homeAssistant.sqlite" -Content "current"
    New-TestDatabaseFile -Path "$root\db\backups\homeAssistant-pre-V3-20261201-040000.sqlite" -Content "earlier deployment" `
        -CreatedAt ([DateTime]::UtcNow.AddDays(-1))
    $state = @{ Starts = 0 }
    $testHealth = { return $state.Starts -gt 1 }.GetNewClosure()

    Assert-Throws -Pattern "*Rolled back to old. The database was not migrated." -Operation {
        Install-TestRelease -Root $root -Sha "new" -PreviousSha "old" -TestHealth $testHealth -State $state
    }

    Assert-Equal "current" (Get-Content -LiteralPath "$root\db\homeAssistant.sqlite") "The database should be untouched."
}

Invoke-Test "deploys a commit that passed CI and is new" {
    Assert-Equal $true (Test-ShaAwaitsDeployment -Sha "new" -DeployedSha "old" -FailedSha "broken") "A new commit should be deployed."
}

Invoke-Test "does not deploy the commit that is already deployed" {
    Assert-Equal $false (Test-ShaAwaitsDeployment -Sha "old" -DeployedSha "old" -FailedSha "") "A deployed commit should not be deployed again."
}

Invoke-Test "does not retry the commit whose deployment failed" {
    Assert-Equal $false (Test-ShaAwaitsDeployment -Sha "broken" -DeployedSha "old" -FailedSha "broken") "A failed commit should not be retried."
}

foreach ($directory in $testDirectories) {
    # rmdir removes the current junction without following it.
    & cmd.exe /c rmdir /s /q "$directory"
}

Write-Host "$testsPassed deployment runtime control tests passed."
