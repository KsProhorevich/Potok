param(
    [Parameter(Mandatory = $true)]
    [string]$File
)
$ErrorActionPreference = "Stop"
if (-not (Test-Path $File)) {
    throw "Файл резервной копии не найден: $File"
}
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
Write-Host "Остановите запись в базу: docker compose stop backend"
docker compose stop backend
Get-Content $File -Raw | docker compose exec -T postgres psql -U $user -d $db
docker compose start backend
Write-Host "Восстановление завершено, backend запущен снова."
