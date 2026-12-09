<#
.SYNOPSIS
    Creates an isolated disposable PostgreSQL cluster and runs full verification.

.DESCRIPTION
    The verify action creates a unique, explicitly owned cluster and database,
    applies all migrations to an empty schema, runs `mvn -B clean verify`, and
    stops only the PostgreSQL process started by this invocation. Failed runs
    retain cluster data, logs and test reports for diagnosis. No development,
    production, pre-existing or merely test-named database is reset or deleted.

    Every cluster has cluster-specific data/log paths. An atomic per-root lock
    rejects overlapping verify runs. Database names are restricted to the
    explicitly disposable `estatevista_test` namespace. An ownership sentinel,
    actual database name, actual data directory and disposable cluster directory
    are checked before startup, shutdown or verification.

    No output requires secrets. The generated cluster uses localhost trust
    authentication, has no development data, and is never adopted implicitly.

.PARAMETER Action
    verify  Create a unique disposable cluster and run full Maven verification.
    start   Start/create an explicitly disposable cluster and leave it running.
    stop    Stop an explicitly owned disposable cluster.
    status  Report cluster ownership and running status.

.PARAMETER Port
    Localhost PostgreSQL port. Default 55433. Conflicting listeners are rejected.

.PARAMETER PostgresBin
    PostgreSQL bin directory. Otherwise PATH, then Windows PostgreSQL installs.

.PARAMETER ClusterDir
    Explicit disposable cluster directory. Verify creates a unique child only
    when this is omitted; an existing target is rejected rather than cleaned.

.PARAMETER Database
    Explicit disposable database name. Must equal estatevista_test or begin
    estatevista_test_. Default estatevista_test.

.PARAMETER MavenCommand
    Maven executable. Default mvn.

.EXAMPLE
    ./scripts/postgres-test-cluster.ps1 -Action verify

.EXAMPLE
    ./scripts/postgres-test-cluster.ps1 -Action verify -ClusterDir .test-postgres-verify/my-run
#>
[CmdletBinding()]
param(
    [ValidateSet('verify', 'start', 'stop', 'status')]
    [string]$Action = 'verify',
    [int]$Port = 55433,
    [string]$PostgresBin,
    [string]$ClusterDir,
    [string]$Database = 'estatevista_test',
    [string]$MavenCommand = 'mvn'
)

$ErrorActionPreference = 'Stop'
$script:ToolSuffix = if ([System.Environment]::OSVersion.Platform -eq [System.PlatformID]::Win32NT) { '.exe' } else { '' }
$script:IsWindows = [System.Environment]::OSVersion.Platform -eq [System.PlatformID]::Win32NT
$script:SentinelName = '.estatevista-disposable-test'
$script:SentinelMagic = 'EstateVista disposable PostgreSQL test cluster v1'
$script:RunId = [Guid]::NewGuid().ToString('N').Substring(0, 12)
$script:BackendRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$script:VerifyRoot = [System.IO.Path]::GetFullPath((Join-Path $script:BackendRoot '.test-postgres-verify'))
$script:ClusterDirSupplied = $PSBoundParameters.ContainsKey('ClusterDir')
$script:ClusterDir = if ($ClusterDir) {
    [System.IO.Path]::GetFullPath($ClusterDir)
} else {
    [System.IO.Path]::GetFullPath((Join-Path $script:BackendRoot '.test-postgres'))
}

function Resolve-PostgresBin {
    param([string]$Requested)

    if ($Requested) {
        if (-not (Test-Path (Join-Path $Requested ("pg_ctl" + $script:ToolSuffix)))) {
            throw "PostgreSQL bin directory does not contain pg_ctl$($script:ToolSuffix): $Requested"
        }
        return (Resolve-Path $Requested).Path
    }

    $onPath = Get-Command ("pg_ctl" + $script:ToolSuffix) -ErrorAction SilentlyContinue
    if ($onPath) { return (Split-Path $onPath.Source -Parent) }

    if ($script:IsWindows) {
        $installRoot = 'C:\Program Files\PostgreSQL'
        if (Test-Path $installRoot) {
            $candidate = Get-ChildItem $installRoot -Directory |
                Sort-Object { [int]($_.Name -replace '\D', '') } -Descending |
                ForEach-Object { Join-Path $_.FullName 'bin' } |
                Where-Object { Test-Path (Join-Path $_ ("pg_ctl" + $script:ToolSuffix)) } |
                Select-Object -First 1
            if ($candidate) { return $candidate }
        }
    }
    throw 'PostgreSQL bin directory not found. Install PostgreSQL 18 or pass -PostgresBin.'
}

function Invoke-Pg {
    param([string]$Tool, [string[]]$Arguments)
    & (Join-Path $script:Bin ($Tool + $script:ToolSuffix)) @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Tool failed with exit code $LASTEXITCODE. Arguments: $($Arguments -join ' ')"
    }
}

function Invoke-PsqlQuery {
    param([string]$Sql, [string]$TargetDatabase = 'postgres')
    $output = & (Join-Path $script:Bin ("psql" + $script:ToolSuffix)) `
        -X -w -h localhost -p $Port -U postgres -d $TargetDatabase -tAc $Sql
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL query failed.' }
    return (($output | Out-String).Trim())
}

function Confirm-DatabaseName {
    if ($Database.Length -lt 1 -or $Database.Length -gt 63 -or $Database -notmatch '^[A-Za-z_][A-Za-z0-9_]*$') {
        throw "Unsafe or ambiguous test database name. Use a simple estatevista_test or estatevista_test_* name."
    }
    $lower = $Database.ToLowerInvariant()
    $forbidden = @('postgres', 'template0', 'template1', 'estatevista', 'estatevista_dev',
        'estatevista_development', 'estatevista_prod', 'estatevista_production',
        'dev', 'development', 'prod', 'production')
    if ($forbidden -contains $lower) { throw "Refusing protected database target." }
    if ($lower -ne 'estatevista_test' -and -not $lower.StartsWith('estatevista_test_')) {
        throw "Database must equal estatevista_test or begin estatevista_test_."
    }
}

function Get-CanonicalPath {
    param([string]$Path)
    $full = [System.IO.Path]::GetFullPath($Path)
    if (Test-Path $full) { $full = (Resolve-Path $full).Path }
    return $full.TrimEnd([char]'/', [char]'\')
}

function Confirm-PathEquals {
    param([string]$Left, [string]$Right)
    $comparison = if ($script:IsWindows) { [System.StringComparison]::OrdinalIgnoreCase } else { [System.StringComparison]::Ordinal }
    return (Get-CanonicalPath $Left).Equals((Get-CanonicalPath $Right), $comparison)
}

function Get-SentinelPath {
    return (Join-Path $script:ClusterDir $script:SentinelName)
}

function Confirm-OwnedCluster {
    $sentinelPath = Get-SentinelPath
    if (-not (Test-Path $sentinelPath)) { throw "Cluster ownership sentinel is missing; refusing disposable operation." }
    try { $sentinel = Get-Content -Raw $sentinelPath | ConvertFrom-Json } catch { throw "Cluster ownership sentinel is invalid." }
    if ($sentinel.magic -ne $script:SentinelMagic -or -not $sentinel.disposable) { throw "Cluster is not explicitly disposable." }
    if (-not (Confirm-PathEquals $sentinel.clusterDir $script:ClusterDir)) { throw "Cluster ownership directory does not match." }
    if (-not (Confirm-PathEquals $script:ClusterDir $script:ClusterDir)) { throw "Unsafe cluster directory." }
}

function Confirm-NotInsideRepoDevelopmentData {
    $canonical = Get-CanonicalPath $script:ClusterDir
    $root = Get-CanonicalPath $script:BackendRoot
    $comparison = if ($script:IsWindows) { [System.StringComparison]::OrdinalIgnoreCase } else { [System.StringComparison]::Ordinal }
    # Disposable clusters may live in an explicitly created subdirectory, but
    # never replace repository roots or source/development cluster locations.
    if ($canonical.Equals($root, $comparison)) { throw "Refusing repository root as test cluster." }
    if (Confirm-PathEquals $script:ClusterDir (Join-Path $script:BackendRoot '.test-postgres') -and (Test-Path (Join-Path $script:ClusterDir 'PG_VERSION')) -and -not (Test-Path (Get-SentinelPath))) {
        throw "Refusing pre-existing cluster without disposable ownership sentinel."
    }
}

function Write-OwnershipSentinel {
    $sentinel = [ordered]@{
        magic = $script:SentinelMagic
        disposable = $true
        clusterDir = [System.IO.Path]::GetFullPath($script:ClusterDir)
        runId = $script:RunId
        pid = $PID
        createdAtUtc = [DateTime]::UtcNow.ToString('o')
        port = $Port
    }
    $sentinel | ConvertTo-Json | Set-Content -Path (Get-SentinelPath) -Encoding UTF8
}

function Test-ClusterRunning {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'SilentlyContinue'
    try {
        & (Join-Path $script:Bin ("pg_ctl" + $script:ToolSuffix)) -D $script:ClusterDir status *> $null
        return ($LASTEXITCODE -eq 0)
    } finally { $ErrorActionPreference = $previous }
}

function Clear-StalePostmasterPid {
    $pidFile = Join-Path $script:ClusterDir 'postmaster.pid'
    if (-not (Test-Path $pidFile)) { return }
    $firstLine = @(Get-Content -TotalCount 1 $pidFile -ErrorAction SilentlyContinue)
    if ($firstLine.Count -eq 0) { return }
    $processId = 0
    if (-not [int]::TryParse($firstLine[0].Trim(), [ref]$processId) -or $processId -le 0) { return }
    if (Get-Process -Id $processId -ErrorAction SilentlyContinue) { return }
    # Owned disposable cluster + verified stale PID + no running pg_ctl server.
    Remove-Item $pidFile -Force
    Write-Host "Removed stale postmaster.pid for stopped owned test cluster."
}

function Confirm-ClusterIdentity {
    if (-not (Test-ClusterRunning)) { return }
    $actualDataDir = Invoke-PsqlQuery "select current_setting('data_directory')"
    if (-not (Confirm-PathEquals $actualDataDir $script:ClusterDir)) {
        throw "Connected PostgreSQL data_directory does not match owned cluster directory."
    }
}

function Test-WindowsAdministrator {
    if (-not $script:IsWindows) { return $false }
    try {
        $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
        return ([Security.Principal.WindowsPrincipal]$identity).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
    } catch { return $false }
}

function Start-Cluster {
    Confirm-DatabaseName
    Confirm-NotInsideRepoDevelopmentData

    if (Test-ClusterRunning) {
        Confirm-OwnedCluster
        Confirm-ClusterIdentity
        Write-Host "PostgreSQL test cluster already running on port $Port."
        return
    }

    $directoryExists = Test-Path $script:ClusterDir
    if ($directoryExists -and (Test-Path (Join-Path $script:ClusterDir 'PG_VERSION'))) {
        Confirm-OwnedCluster
    } else {
        if ($directoryExists) {
            $children = @(Get-ChildItem -Force $script:ClusterDir)
            if ($children.Count -gt 0) { throw "Cluster directory exists and is not an owned disposable cluster." }
        } else {
            New-Item -ItemType Directory -Force -Path $script:ClusterDir | Out-Null
        }
        if (-not (Test-Path (Join-Path $script:ClusterDir 'PG_VERSION'))) {
            if (Test-WindowsAdministrator) {
                throw "PostgreSQL refuses initdb as Administrator on Windows. Run verification as a non-administrator or use an already-owned disposable cluster."
            }
            Write-Host "Initialising throwaway PostgreSQL cluster at $script:ClusterDir ..."
            Invoke-Pg 'initdb' @('-D', $script:ClusterDir, '-U', 'postgres', '-A', 'trust', '-E', 'UTF8', '--no-locale')
            Write-OwnershipSentinel
            Add-Content -Path (Join-Path $script:ClusterDir 'postgresql.conf') -Value @(
                '', '# EstateVista disposable test cluster overrides',
                "port = $Port", "listen_addresses = 'localhost'", 'max_connections = 50'
            )
        }
    }

    Confirm-OwnedCluster
    $logFile = Join-Path $script:ClusterDir 'postgres.log'
    Write-Host "Starting PostgreSQL test cluster on localhost:$Port ..."
    Write-Host "PostgreSQL log: $logFile"
    Write-Host "Cluster data directory: $script:ClusterDir"
    Clear-StalePostmasterPid
    try {
        Invoke-Pg 'pg_ctl' @('-D', $script:ClusterDir, '-l', $logFile, '-w', 'start')
    } catch {
        Write-Host "Cluster diagnostic log retained at: $logFile"
        throw
    }

    Confirm-ClusterIdentity
    $ready = Join-Path $script:Bin ("pg_isready" + $script:ToolSuffix)
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'SilentlyContinue'
    try {
        for ($attempt = 1; $attempt -le 20; $attempt++) {
            & $ready -h localhost -p $Port -U postgres *> $null
            if ($LASTEXITCODE -eq 0) { break }
            Start-Sleep -Milliseconds 250
        }
        if ($LASTEXITCODE -ne 0) { throw "PostgreSQL test cluster did not become ready. See $logFile." }
    } finally { $ErrorActionPreference = $previous }

    Confirm-ClusterIdentity
    $exists = Invoke-PsqlQuery "select 1 from pg_database where datname = '$Database'"
    if ($exists -ne '1') {
        Write-Host "Creating disposable database $Database ..."
        Invoke-Pg 'createdb' @('-h', 'localhost', '-p', "$Port", '-U', 'postgres', $Database)
    }
    $currentDatabase = Invoke-PsqlQuery 'select current_database()' -TargetDatabase $Database
    if ($currentDatabase -ne $Database) { throw "Actual database identity does not match requested disposable database." }
}

function Stop-Cluster {
    Confirm-DatabaseName
    Confirm-OwnedCluster
    if (-not (Test-ClusterRunning)) {
        Clear-StalePostmasterPid
        Write-Host 'PostgreSQL test cluster is not running.'
        return
    }
    Confirm-ClusterIdentity
    Write-Host 'Stopping owned PostgreSQL test cluster ...'
    Invoke-Pg 'pg_ctl' @('-D', $script:ClusterDir, '-m', 'fast', '-w', 'stop')
}

function Enter-VerificationLock {
    New-Item -ItemType Directory -Force -Path $script:VerifyRoot | Out-Null
    $lockPath = Join-Path $script:VerifyRoot '.verify.lock'
    if (Test-Path $lockPath) {
        $stale = $false
        try {
            $content = Get-Content -Raw $lockPath | ConvertFrom-Json
            $processId = [int]$content.pid
            if ($processId -le 0 -or -not (Get-Process -Id $processId -ErrorAction SilentlyContinue)) { $stale = $true }
        } catch { $stale = $true }
        if (-not $stale) { throw "Another verification run holds the disposable verification lock." }
        Remove-Item $lockPath -Force
    }
    $ownsLock = $false
    $stream = $null
    try {
        $stream = [System.IO.File]::Open($lockPath, [System.IO.FileMode]::CreateNew, [System.IO.FileAccess]::Write, [System.IO.FileShare]::None)
        $ownsLock = $true
        $payload = @{ pid = $PID; runId = $script:RunId; startedAtUtc = [DateTime]::UtcNow.ToString('o') } | ConvertTo-Json
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($payload)
        $stream.Write($bytes, 0, $bytes.Length)
        $stream.Dispose()
        $stream = $null
    } catch {
        if ($stream) { $stream.Dispose(); $stream = $null }
        if ($ownsLock) {
            if (Test-Path $lockPath) { Remove-Item $lockPath -Force }
            throw
        }
        if (Test-Path $lockPath) { throw "Another verification run holds the disposable verification lock." }
        throw
    }
    return $lockPath
}

function Exit-VerificationLock {
    param([string]$LockPath)
    if ($LockPath -and (Test-Path $LockPath)) { Remove-Item $LockPath -Force }
}

$script:Bin = Resolve-PostgresBin -Requested $PostgresBin
Confirm-DatabaseName
$connectionUrl = "jdbc:postgresql://localhost:$Port/$Database"

switch ($Action) {
    'start' {
        Start-Cluster
        Write-Host "Test cluster ready: $connectionUrl"
        Write-Host '  TEST_DB_USERNAME=postgres'
        Write-Host '  TEST_DB_PASSWORD='
    }
    'stop' { Stop-Cluster }
    'status' {
        if (-not (Test-Path (Get-SentinelPath))) { Write-Host 'No explicitly owned disposable cluster at this directory.'; return }
        Confirm-OwnedCluster
        if (Test-ClusterRunning) { Confirm-ClusterIdentity; Write-Host "Owned test cluster is running on localhost:$Port." } else { Write-Host 'Owned test cluster is not running.' }
    }
    'verify' {
        $lockPath = $null
        $verificationFailed = $true
        $stopClusterOnExit = $false
        $verifyClusterRoot = $script:ClusterDir
        try {
            $lockPath = Enter-VerificationLock
            if (-not $script:ClusterDirSupplied) {
                $script:ClusterDir = [System.IO.Path]::GetFullPath(
                    (Join-Path $script:VerifyRoot ("run-" + $script:RunId)))
                $verifyClusterRoot = $script:ClusterDir
            } elseif (Test-Path $script:ClusterDir) {
                throw "Explicit verify cluster directory already exists; refusing to reuse or clear it."
            }

            $stopClusterOnExit = $true
            Start-Cluster
            $env:TEST_DB_URL = $connectionUrl
            $env:TEST_DB_USERNAME = 'postgres'
            $env:TEST_DB_PASSWORD = ''
            $env:SPRING_TEST_CONTEXT_CACHE_MAXSIZE = '8'

            # Confirm an appropriately clean schema, not merely a clean name.
            $schemaObjects = [int](Invoke-PsqlQuery -TargetDatabase $Database `
                "select count(*) from pg_tables where schemaname = 'public'")
            if ($schemaObjects -ne 0) { throw "Verification database schema is not empty; refusing contaminated target." }

            Write-Host ''
            Write-Host "Running full verification against $connectionUrl ..."
            Write-Host 'Spring test-context cache maximum: 8; per-context pool maximum: 5 (application-test profile).'
            & $MavenCommand -B clean verify '-Dspring.test.context.cache.maxSize=8'
            $mavenExitCode = $LASTEXITCODE
            if ($mavenExitCode -ne 0) { throw "Maven verification failed with exit code $mavenExitCode." }
            $verificationFailed = $false
            Write-Host ''
            Write-Host 'Full verification passed.'
            Write-Host "Cluster diagnostic directory retained at: $verifyClusterRoot"
        } finally {
            try {
                if ($stopClusterOnExit -and (Test-ClusterRunning)) {
                    try {
                        Confirm-OwnedCluster
                        Stop-Cluster
                    } catch {
                        Write-Host "Owned cluster shutdown failed; diagnostics retained at $script:ClusterDir"
                        $verificationFailed = $true
                        throw
                    }
                }
            } finally {
                Exit-VerificationLock -LockPath $lockPath
                if ($verificationFailed) {
                    Write-Host "Verification failed or stopped; diagnostics retained at $script:ClusterDir"
                    Write-Host "PostgreSQL log (if created): $(Join-Path $script:ClusterDir 'postgres.log')"
                }
            }
        }
    }
}
