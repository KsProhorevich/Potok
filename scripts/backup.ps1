$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
if (Test-Path .env) {
    Get-Content .env | ForEach-Object {
        if ($_ -match '^\s*([^#=]+)=(.*)$') {
            [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), "Process")
        }
    }
}
$db = if ($env:POSTGRES_DB) { $env:POSTGRES_DB } else { "process_analytics" }
$user = if ($env:POSTGRES_USER) { $env:POSTGRES_USER } else { "analytics" }
$dir = if ($env:BACKUP_DIR) { $env:BACKUP_DIR } else { ".\backups" }
New-Item -ItemType Directory -Force -Path $dir | Out-Null
$file = Join-Path $dir ("process-analytics-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".sql")
docker compose exec -T postgres pg_dump -U $user -d $db --clean --if-exists | Set-Content -Encoding utf8 $file
Write-Host "Резервная копия сохранена: $file"
