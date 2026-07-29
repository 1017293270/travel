[CmdletBinding()]
param(
    [ValidateRange(1, 3650)]
    [Nullable[int]]$RetentionDays = $null
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
$scriptDirectory = $PSScriptRoot
$projectDirectory = Split-Path -Parent $scriptDirectory
$backupDirectory = Join-Path $scriptDirectory "backups"
$timestamp = [DateTime]::UtcNow.ToString("yyyyMMddTHHmmssZ")
$finalPath = Join-Path $backupDirectory "nextstop-$timestamp.dump"
$temporaryPath = "$finalPath.partial"
$avatarFinalPath = Join-Path $backupDirectory "nextstop-$timestamp-avatars.zip"
$avatarTemporaryPath = Join-Path $backupDirectory "nextstop-$timestamp-avatars.partial.zip"
$avatarStagingRoot = Join-Path $backupDirectory "avatars-$timestamp.partial"
$avatarStagingDirectory = Join-Path $avatarStagingRoot "avatars"
$containerTemporaryPath = "/tmp/nextstop-$timestamp.dump"
$composePrefix = @(
    "compose",
    "--project-directory", $projectDirectory,
    "-f", (Join-Path $projectDirectory "docker-compose.yml")
)
$productionComposeFile = Join-Path $projectDirectory "docker-compose.production.yml"
if (Test-Path -LiteralPath $productionComposeFile -PathType Leaf) {
    $composePrefix += @("-f", $productionComposeFile)
}
$apiStoppedForBackup = $false
$backupCompleted = $false
$retentionDays = if ($null -ne $RetentionDays) {
    $RetentionDays.Value
} elseif ($env:BACKUP_RETENTION_DAYS) {
    [Math]::Max(1, [int]$env:BACKUP_RETENTION_DAYS)
} else {
    7
}

New-Item -ItemType Directory -Path $backupDirectory -Force | Out-Null

if ((Test-Path -LiteralPath $finalPath) -or
    (Test-Path -LiteralPath $temporaryPath) -or
    (Test-Path -LiteralPath $avatarFinalPath) -or
    (Test-Path -LiteralPath $avatarTemporaryPath) -or
    (Test-Path -LiteralPath $avatarStagingRoot)) {
    throw "Refusing to overwrite an existing backup: $finalPath"
}

try {
    $psArguments = $composePrefix + @(
        "ps", "--status", "running", "--services"
    )
    $runningServices = & docker @psArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Could not inspect running Compose services."
    }
    if (@($runningServices) -contains "api") {
        $apiStoppedForBackup = $true
        $stopApiArguments = $composePrefix + @("stop", "api")
        & docker @stopApiArguments
        if ($LASTEXITCODE -ne 0) {
            throw "Could not stop the API writer before backup."
        }
    }

    $dumpCommand = (
        "exec pg_dump --format=custom --no-owner --no-privileges " +
        '--username="$POSTGRES_USER" --dbname="$POSTGRES_DB" ' +
        "--file='$containerTemporaryPath'"
    )
    $dumpArguments = $composePrefix + @(
        "exec", "-T", "postgres",
        "sh", "-ec", $dumpCommand
    )

    & docker @dumpArguments
    if ($LASTEXITCODE -ne 0) {
        throw "pg_dump failed with exit code $LASTEXITCODE"
    }

    $copyArguments = $composePrefix + @(
        "cp", "postgres:$containerTemporaryPath", $temporaryPath
    )
    & docker @copyArguments
    if ($LASTEXITCODE -ne 0) {
        throw "docker compose cp failed with exit code $LASTEXITCODE"
    }

    $backupFile = Get-Item -LiteralPath $temporaryPath
    if ($backupFile.Length -eq 0) {
        throw "Backup is empty; no final backup was written."
    }

    New-Item -ItemType Directory -Path $avatarStagingDirectory -Force | Out-Null
    $avatarStagingMount = "$avatarStagingDirectory`:/backup"
    $avatarCopyArguments = $composePrefix + @(
        "run", "--rm", "--no-deps", "-T",
        "--user", "0:0",
        "--volume", $avatarStagingMount,
        "--entrypoint", "sh", "api",
        "-ec", "exec cp -a /data/avatars/. /backup/"
    )
    & docker @avatarCopyArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Avatar volume copy failed with exit code $LASTEXITCODE"
    }
    $avatarManifestPath = Join-Path $avatarStagingDirectory ".nextstop-backup-manifest"
    @(
        "format=nextstop-avatar-backup-v1"
        "timestamp=$timestamp"
    ) | Set-Content -LiteralPath $avatarManifestPath -Encoding Ascii
    Compress-Archive `
        -LiteralPath $avatarStagingDirectory `
        -DestinationPath $avatarTemporaryPath `
        -CompressionLevel Optimal
    Move-Item -LiteralPath $temporaryPath -Destination $finalPath
    Move-Item -LiteralPath $avatarTemporaryPath -Destination $avatarFinalPath
    $backupCompleted = $true
    Write-Output "Database backup created: $finalPath"
    Write-Output "Avatar backup created: $avatarFinalPath"

    $resolvedBackupDirectory = (Resolve-Path -LiteralPath $backupDirectory).Path
    Get-ChildItem -LiteralPath $resolvedBackupDirectory -Filter "nextstop-*.dump" -File |
        Where-Object {
            $_.FullName.StartsWith(
                $resolvedBackupDirectory + [IO.Path]::DirectorySeparatorChar,
                [StringComparison]::OrdinalIgnoreCase
            ) -and $_.LastWriteTimeUtc -lt [DateTime]::UtcNow.AddDays(-$retentionDays)
        } |
        ForEach-Object {
            $expiredMatch = [regex]::Match(
                $_.Name,
                "^nextstop-(?<timestamp>\d{8}T\d{6}Z)\.dump$"
            )
            if ($expiredMatch.Success) {
                $expiredAvatarPath = Join-Path $resolvedBackupDirectory (
                    "nextstop-$($expiredMatch.Groups['timestamp'].Value)-avatars.zip"
                )
                Remove-Item -LiteralPath $_.FullName -Force
                if (Test-Path -LiteralPath $expiredAvatarPath -PathType Leaf) {
                    Remove-Item -LiteralPath $expiredAvatarPath -Force
                }
            }
        }
}
finally {
    $cleanupArguments = $composePrefix + @(
        "exec", "-T", "postgres", "rm", "-f", "--", $containerTemporaryPath
    )
    & docker @cleanupArguments 2>$null | Out-Null

    if (Test-Path -LiteralPath $temporaryPath) {
        Remove-Item -LiteralPath $temporaryPath -Force
    }
    if (Test-Path -LiteralPath $avatarTemporaryPath) {
        Remove-Item -LiteralPath $avatarTemporaryPath -Force
    }
    if (Test-Path -LiteralPath $avatarStagingRoot) {
        Remove-Item -LiteralPath $avatarStagingRoot -Recurse -Force
    }
    if (-not $backupCompleted) {
        if (Test-Path -LiteralPath $finalPath) {
            Remove-Item -LiteralPath $finalPath -Force
        }
        if (Test-Path -LiteralPath $avatarFinalPath) {
            Remove-Item -LiteralPath $avatarFinalPath -Force
        }
    }
    if ($apiStoppedForBackup) {
        $startApiArguments = $composePrefix + @(
            "up", "-d", "--no-deps", "--wait", "api"
        )
        & docker @startApiArguments
        if ($LASTEXITCODE -ne 0) {
            Write-Warning "Backup finished, but the API service could not be restarted."
        } else {
            $apiStoppedForBackup = $false
        }
    }
}
