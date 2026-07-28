[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
$scriptDirectory = $PSScriptRoot
$projectDirectory = Split-Path -Parent $scriptDirectory
$backupDirectory = Join-Path $scriptDirectory "backups"
$timestamp = [DateTime]::UtcNow.ToString("yyyyMMddTHHmmssZ")
$finalPath = Join-Path $backupDirectory "nextstop-$timestamp.dump"
$temporaryPath = "$finalPath.partial"
$containerTemporaryPath = "/tmp/nextstop-$timestamp.dump"
$retentionDays = if ($env:BACKUP_RETENTION_DAYS) {
    [Math]::Max(1, [int]$env:BACKUP_RETENTION_DAYS)
} else {
    7
}

New-Item -ItemType Directory -Path $backupDirectory -Force | Out-Null

if ((Test-Path -LiteralPath $finalPath) -or (Test-Path -LiteralPath $temporaryPath)) {
    throw "Refusing to overwrite an existing backup: $finalPath"
}

try {
    $composePrefix = @(
        "compose",
        "--project-directory", $projectDirectory,
        "-f", (Join-Path $projectDirectory "docker-compose.yml")
    )
    $dumpArguments = $composePrefix + @(
        "exec", "-T", "postgres",
        "sh", "-ec",
        "exec pg_dump --format=custom --no-owner --no-privileges " +
        '--username="$POSTGRES_USER" --dbname="$POSTGRES_DB" ' +
        "--file='$containerTemporaryPath'"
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

    Move-Item -LiteralPath $temporaryPath -Destination $finalPath
    Write-Output "Backup created: $finalPath"

    $resolvedBackupDirectory = (Resolve-Path -LiteralPath $backupDirectory).Path
    Get-ChildItem -LiteralPath $resolvedBackupDirectory -Filter "nextstop-*.dump" -File |
        Where-Object {
            $_.FullName.StartsWith(
                $resolvedBackupDirectory + [IO.Path]::DirectorySeparatorChar,
                [StringComparison]::OrdinalIgnoreCase
            ) -and $_.LastWriteTimeUtc -lt [DateTime]::UtcNow.AddDays(-$retentionDays)
        } |
        ForEach-Object {
            Remove-Item -LiteralPath $_.FullName -Force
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
}
