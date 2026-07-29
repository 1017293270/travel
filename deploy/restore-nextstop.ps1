[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateNotNullOrEmpty()]
    [string]$DatabaseBackup,

    [Parameter(Mandatory)]
    [ValidateNotNullOrEmpty()]
    [string]$AvatarBackup,

    [switch]$VerifyOnly,

    [string]$ConfirmRestore = ""
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

$scriptDirectory = $PSScriptRoot
$projectDirectory = Split-Path -Parent $scriptDirectory
$composeFile = Join-Path $projectDirectory "docker-compose.yml"
$composePrefix = @(
    "compose",
    "--project-directory", $projectDirectory,
    "-f", $composeFile
)
$productionComposeFile = Join-Path $projectDirectory "docker-compose.production.yml"
if (Test-Path -LiteralPath $productionComposeFile -PathType Leaf) {
    $composePrefix += @("-f", $productionComposeFile)
}
$restoreId = [Guid]::NewGuid().ToString("N")
$containerDatabasePath = "/tmp/nextstop-restore-$restoreId.dump"
$workRoot = Join-Path ([IO.Path]::GetTempPath()) "nextstop-restore-$restoreId"
$avatarExtractRoot = Join-Path $workRoot "avatar-extract"
$writersWereRunning = @()
$writersStopped = $false
$restoreSucceeded = $false
$databaseCopied = $false
$stagingCleanupNeeded = $false
$databaseSwitched = $false
$databaseSuffix = $restoreId.Substring(0, 16)
$stagingDatabase = "nextstop_stage_$databaseSuffix"
$preRestoreDatabase = "nextstop_before_$databaseSuffix"

function Invoke-Docker {
    param(
        [Parameter(Mandatory)]
        [string[]]$Arguments,
        [Parameter(Mandatory)]
        [string]$FailureMessage
    )

    & docker @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$FailureMessage (exit code $LASTEXITCODE)"
    }
}

function Invoke-DockerCapture {
    param(
        [Parameter(Mandatory)]
        [string[]]$Arguments,
        [Parameter(Mandatory)]
        [string]$FailureMessage
    )

    $output = & docker @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$FailureMessage (exit code $LASTEXITCODE)"
    }
    return (($output | ForEach-Object { "$_" }) -join "`n").Trim()
}

function Resolve-BackupPath {
    param(
        [Parameter(Mandatory)]
        [string]$Path,
        [Parameter(Mandatory)]
        [string]$Label
    )

    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw "$Label does not exist or is not a file: $Path"
    }

    $resolved = (Resolve-Path -LiteralPath $Path).Path
    if ((Get-Item -LiteralPath $resolved).Length -eq 0) {
        throw "$Label is empty: $resolved"
    }
    return $resolved
}

function Test-AvatarArchive {
    param(
        [Parameter(Mandatory)]
        [string]$ArchivePath,
        [Parameter(Mandatory)]
        [string]$ExpectedTimestamp
    )

    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [IO.Compression.ZipFile]::OpenRead($ArchivePath)
    $topLevelNames = [Collections.Generic.HashSet[string]]::new(
        [StringComparer]::OrdinalIgnoreCase
    )
    $manifestContent = $null
    try {
        foreach ($entry in $archive.Entries) {
            $entryName = $entry.FullName.Replace("\", "/")
            if ([string]::IsNullOrWhiteSpace($entryName)) {
                continue
            }
            if ($entryName.StartsWith("/") -or
                $entryName -match "^[A-Za-z]:" -or
                $entryName -match "(^|/)\.\.(/|$)") {
                throw "Avatar archive contains an unsafe path: $entryName"
            }

            $unixMode = (($entry.ExternalAttributes -shr 16) -band 0xF000)
            if ($unixMode -eq 0xA000) {
                throw "Avatar archive contains a symbolic link: $entryName"
            }

            $segments = @($entryName.Split("/", [StringSplitOptions]::RemoveEmptyEntries))
            if ($segments.Count -gt 0) {
                [void]$topLevelNames.Add($segments[0])
            }
            if ($segments.Count -eq 1 -and -not $entryName.EndsWith("/")) {
                throw "Avatar archive contains a file outside its top-level directory: $entryName"
            }
            if ($entryName -ceq "avatars/.nextstop-backup-manifest") {
                $stream = $entry.Open()
                $reader = [IO.StreamReader]::new($stream, [Text.Encoding]::ASCII)
                try {
                    $manifestContent = $reader.ReadToEnd()
                }
                finally {
                    $reader.Dispose()
                    $stream.Dispose()
                }
            }
        }
    }
    finally {
        $archive.Dispose()
    }

    if ($topLevelNames.Count -ne 1 -or
        -not $topLevelNames.Contains("avatars")) {
        throw "Avatar archive must contain exactly one 'avatars/' top-level directory."
    }
    if ([string]::IsNullOrWhiteSpace($manifestContent)) {
        throw "Avatar archive is missing its backup manifest."
    }
    $manifestLines = @(
        $manifestContent -split "\r?\n" |
            Where-Object { -not [string]::IsNullOrWhiteSpace($_) }
    )
    if ($manifestLines -notcontains "format=nextstop-avatar-backup-v1" -or
        $manifestLines -notcontains "timestamp=$ExpectedTimestamp") {
        throw "Avatar backup manifest is invalid or has a mismatched timestamp."
    }
    return "avatars"
}

$databasePath = Resolve-BackupPath -Path $DatabaseBackup -Label "Database backup"
$avatarPath = Resolve-BackupPath -Path $AvatarBackup -Label "Avatar backup"
$databaseName = [IO.Path]::GetFileName($databasePath)
$avatarName = [IO.Path]::GetFileName($avatarPath)
$databaseMatch = [regex]::Match(
    $databaseName,
    "^nextstop-(?<timestamp>\d{8}T\d{6}Z)\.dump$"
)
$avatarMatch = [regex]::Match(
    $avatarName,
    "^nextstop-(?<timestamp>\d{8}T\d{6}Z)-avatars\.zip$"
)

if (-not $databaseMatch.Success) {
    throw "Unexpected database backup name: $databaseName"
}
if (-not $avatarMatch.Success) {
    throw "Unexpected avatar backup name: $avatarName"
}
if ($databaseMatch.Groups["timestamp"].Value -ne
    $avatarMatch.Groups["timestamp"].Value) {
    throw "Database and avatar backups are not the same timestamped pair."
}

try {
    New-Item -ItemType Directory -Path $workRoot -Force | Out-Null
    $databaseSnapshotPath = Join-Path $workRoot $databaseName
    $avatarSnapshotPath = Join-Path $workRoot $avatarName
    Copy-Item -LiteralPath $databasePath -Destination $databaseSnapshotPath
    Copy-Item -LiteralPath $avatarPath -Destination $avatarSnapshotPath
    $avatarTopLevelName = Test-AvatarArchive `
        -ArchivePath $avatarSnapshotPath `
        -ExpectedTimestamp $databaseMatch.Groups["timestamp"].Value

    Invoke-Docker `
        -Arguments ($composePrefix + @("config", "--quiet")) `
        -FailureMessage "Docker Compose configuration is invalid"
    $null = Invoke-DockerCapture `
        -Arguments @(
            "run", "--rm",
            "--volume", "$databaseSnapshotPath`:/restore/backup.dump:ro",
            "postgres:17-alpine",
            "pg_restore", "--list", "/restore/backup.dump"
        ) `
        -FailureMessage "PostgreSQL rejected the custom backup archive"

    Write-Output "Verified database archive: $databasePath"
    Write-Output "Verified avatar archive: $avatarPath"

    if ($VerifyOnly) {
        Write-Output "Verification completed; no service or persistent data was changed."
        return
    }

    if ($ConfirmRestore -cne "RESTORE_LIVE") {
        throw "Live restore requires -ConfirmRestore RESTORE_LIVE."
    }

    Invoke-Docker `
        -Arguments ($composePrefix + @("up", "-d", "--wait", "postgres")) `
        -FailureMessage "PostgreSQL could not be started"
    Invoke-Docker `
        -Arguments ($composePrefix + @(
            "cp", $databaseSnapshotPath, "postgres:$containerDatabasePath"
        )) `
        -FailureMessage "Could not copy the database backup into PostgreSQL"
    $databaseCopied = $true

    New-Item -ItemType Directory -Path $avatarExtractRoot -Force | Out-Null
    Expand-Archive `
        -LiteralPath $avatarSnapshotPath `
        -DestinationPath $avatarExtractRoot
    $avatarSource = Join-Path $avatarExtractRoot $avatarTopLevelName
    if (-not (Test-Path -LiteralPath $avatarSource -PathType Container)) {
        throw "Avatar archive did not extract to the expected directory."
    }
    $extractedManifest = Join-Path $avatarSource ".nextstop-backup-manifest"
    if (-not (Test-Path -LiteralPath $extractedManifest -PathType Leaf)) {
        throw "Avatar backup manifest disappeared during extraction."
    }
    Remove-Item -LiteralPath $extractedManifest -Force

    $prepareStagingCommand = @'
set -eu
staging="$1"
dump_path="$2"
dropdb \
  --if-exists \
  --force \
  --maintenance-db=template1 \
  --username="$POSTGRES_USER" \
  "$staging"
createdb \
  --maintenance-db=template1 \
  --username="$POSTGRES_USER" \
  --owner="$POSTGRES_USER" \
  "$staging"
pg_restore \
  --exit-on-error \
  --single-transaction \
  --no-owner \
  --no-privileges \
  --username="$POSTGRES_USER" \
  --dbname="$staging" \
  "$dump_path"
exec psql \
  --no-psqlrc \
  --set=ON_ERROR_STOP=1 \
  --username="$POSTGRES_USER" \
  --dbname="$staging" \
  --command="SELECT 1"
'@
    $stagingCleanupNeeded = $true
    Invoke-Docker `
        -Arguments ($composePrefix + @(
            "exec", "-T", "postgres",
            "sh", "-ec", $prepareStagingCommand,
            "nextstop-restore", $stagingDatabase, $containerDatabasePath
        )) `
        -FailureMessage (
            "Backup could not be fully restored into a staging database; " +
            "the live database was not changed"
        )

    $targetDatabase = Invoke-DockerCapture `
        -Arguments ($composePrefix + @(
            "exec", "-T", "postgres",
            "sh", "-ec", 'printf "%s" "$POSTGRES_DB"'
        )) `
        -FailureMessage "Could not determine the live PostgreSQL database"
    if ([string]::IsNullOrWhiteSpace($targetDatabase)) {
        throw "The live PostgreSQL database name is empty."
    }
    if ($targetDatabase -eq "template0" -or
        $targetDatabase -eq "template1" -or
        $targetDatabase -eq $stagingDatabase -or
        $targetDatabase -eq $preRestoreDatabase) {
        throw "The configured live PostgreSQL database name is unsafe to switch."
    }

    $runningServicesText = Invoke-DockerCapture `
        -Arguments ($composePrefix + @(
            "ps", "--status", "running", "--services"
        )) `
        -FailureMessage "Could not inspect running Compose services"
    $runningServices = @(
        $runningServicesText -split "\r?\n" |
            Where-Object { -not [string]::IsNullOrWhiteSpace($_) }
    )
    $writersWereRunning = @(
        "api", "web", "nginx", "caddy" |
            Where-Object { $runningServices -contains $_ }
    )

    Write-Warning "Replacing live database '$targetDatabase' and the avatar_data volume."
    if ($writersWereRunning.Count -gt 0) {
        $writersStopped = $true
        Invoke-Docker `
            -Arguments ($composePrefix + @("stop") + $writersWereRunning) `
            -FailureMessage "Could not stop application writers"
    }

    $switchDatabaseCommand = @'
set -eu
live="$POSTGRES_DB"
staging="$1"
rollback="$2"
if psql \
  --no-psqlrc \
  --tuples-only \
  --no-align \
  --username="$POSTGRES_USER" \
  --dbname=template1 \
  --command="SELECT 1 FROM pg_database WHERE datname = '$rollback'" |
  grep -q 1; then
  echo "Pre-restore database already exists: $rollback" >&2
  exit 1
fi
psql \
  --no-psqlrc \
  --set=ON_ERROR_STOP=1 \
  --set=live="$live" \
  --set=rollback="$rollback" \
  --username="$POSTGRES_USER" \
  --dbname=template1 <<'SQL'
SELECT pg_terminate_backend(pid)
FROM pg_stat_activity
WHERE datname = :'live' AND pid <> pg_backend_pid();
ALTER DATABASE :"live" RENAME TO :"rollback";
SQL
if ! psql \
  --no-psqlrc \
  --set=ON_ERROR_STOP=1 \
  --set=staging="$staging" \
  --set=live="$live" \
  --username="$POSTGRES_USER" \
  --dbname=template1 <<'SQL'
ALTER DATABASE :"staging" RENAME TO :"live";
SQL
then
  psql \
    --no-psqlrc \
    --set=ON_ERROR_STOP=1 \
    --set=rollback="$rollback" \
    --set=live="$live" \
    --username="$POSTGRES_USER" \
    --dbname=template1 <<'SQL'
ALTER DATABASE :"rollback" RENAME TO :"live";
SQL
  exit 1
fi
'@
    Invoke-Docker `
        -Arguments ($composePrefix + @(
            "exec", "-T", "postgres",
            "sh", "-ec", $switchDatabaseCommand,
            "nextstop-restore", $stagingDatabase, $preRestoreDatabase
        )) `
        -FailureMessage "Database switch failed; application writers remain stopped"
    $databaseSwitched = $true
    $stagingCleanupNeeded = $false

    $avatarMount = "$avatarSource`:/restore:ro"
    $restoreAvatarCommand = @'
set -eu
stage="/data/avatars/.nextstop-restore-stage"
rm -rf -- "$stage"
mkdir -p -- "$stage"
cp -a /restore/. "$stage/"
find /data/avatars -mindepth 1 -maxdepth 1 \
  ! -name ".nextstop-restore-stage" -exec rm -rf -- {} +
cp -a "$stage/." /data/avatars/
rm -rf -- "$stage"
chown -R 10001:10001 /data/avatars
find /data/avatars -type d -exec chmod 700 -- {} +
find /data/avatars -type f -exec chmod 600 -- {} +
'@
    Invoke-Docker `
        -Arguments ($composePrefix + @(
            "run", "--rm", "--no-deps", "-T",
            "--user", "0:0",
            "--volume", $avatarMount,
            "--entrypoint", "sh", "api",
            "-ec", $restoreAvatarCommand
        )) `
        -FailureMessage "Avatar restore failed; application writers remain stopped"

    if ($writersWereRunning.Count -gt 0) {
        Invoke-Docker `
            -Arguments (
                $composePrefix +
                @("up", "-d", "--no-deps", "--wait") +
                $writersWereRunning
            ) `
            -FailureMessage "Data was restored but application services could not be restarted"
        $writersStopped = $false
    }

    $restoreSucceeded = $true
    Write-Output "Restore completed from pair $($databaseMatch.Groups['timestamp'].Value)."
    Write-Output "Database restored: $targetDatabase"
    Write-Output "Avatar volume restored: avatar_data"
    Write-Output "Pre-restore database retained for rollback: $preRestoreDatabase"
}
finally {
    if ($databaseCopied) {
        $cleanupArguments = $composePrefix + @(
            "exec", "-T", "postgres",
            "rm", "-f", "--", $containerDatabasePath
        )
        & docker @cleanupArguments 2>$null | Out-Null
    }

    if ($stagingCleanupNeeded) {
        $cleanupStagingArguments = $composePrefix + @(
            "exec", "-T", "postgres",
            "sh", "-ec",
            'dropdb --if-exists --force --maintenance-db=template1 --username="$POSTGRES_USER" "$1"',
            "nextstop-cleanup", $stagingDatabase
        )
        & docker @cleanupStagingArguments 2>$null | Out-Null
    }

    if (Test-Path -LiteralPath $workRoot) {
        $resolvedWorkRoot = (Resolve-Path -LiteralPath $workRoot).Path
        $resolvedTempRoot = (Resolve-Path -LiteralPath ([IO.Path]::GetTempPath())).Path
        if ($resolvedWorkRoot.StartsWith(
            $resolvedTempRoot + [IO.Path]::DirectorySeparatorChar,
            [StringComparison]::OrdinalIgnoreCase
        ) -and [IO.Path]::GetFileName($resolvedWorkRoot).StartsWith(
            "nextstop-restore-",
            [StringComparison]::Ordinal
        )) {
            Remove-Item -LiteralPath $resolvedWorkRoot -Recurse -Force
        }
    }

    if ($writersStopped -and -not $restoreSucceeded) {
        Write-Warning (
            "Restore did not complete. Application writers were intentionally left " +
            "stopped; fix the cause and rerun the restore before starting api/web/nginx."
        )
        if ($databaseSwitched) {
            Write-Warning "The previous live database is available as $preRestoreDatabase."
        }
    }
}
