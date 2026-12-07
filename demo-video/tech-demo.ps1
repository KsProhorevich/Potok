$ErrorActionPreference = "Stop"
$host.UI.RawUI.WindowTitle = "Potok technical check"
"started" | Set-Content -LiteralPath "D:\4 курс\Курсач\App\App\demo-video\tech-started.txt"
Start-Sleep -Seconds 2
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

function Read-EnvValue([string]$file, [string]$key) {
    foreach ($line in Get-Content -LiteralPath $file -Encoding UTF8) {
        if ($line -match "^$([regex]::Escape($key))=(.*)$") {
            $value = $Matches[1].Trim()
            if ($value.Length -ge 2 -and $value.StartsWith('"') -and $value.EndsWith('"')) {
                $value = $value.Substring(1, $value.Length - 2)
            }
            return $value
        }
    }
    throw "missing $key"
}

function Write-Utf8([string]$file, [string]$text) {
    $utf8 = New-Object System.Text.UTF8Encoding $false
    [System.IO.File]::WriteAllText($file, $text, $utf8)
}

function Show-JsonStatus([string]$json) {
    try {
        $data = $json | ConvertFrom-Json
        if ($data.status) { Write-Host ("status=" + $data.status) }
        if ($data.message) { Write-Host ("message=" + $data.message) }
        if ($data.fields) { $data.fields.PSObject.Properties | ForEach-Object { Write-Host ($_.Name + ": " + $_.Value) } }
    } catch {
        Write-Host $json
    }
}

Set-Location -LiteralPath "D:\4 курс\Курсач\App\App"
Write-Host "Поток. Техническая проверка"
Write-Host "Каталог проекта: App"
Write-Host ""
Write-Host "--- Контейнеры ---"
docker compose ps
Start-Sleep -Seconds 8

Write-Host ""
Write-Host "--- Сервис анализа из сети Compose ---"
docker exec app-backend-1 curl -fsS http://ai:8090/health
Write-Host ""
Start-Sleep -Seconds 5

Write-Host ""
Write-Host "--- /api/health ---"
curl.exe -sS http://localhost:3001/api/health
Write-Host ""
Start-Sleep -Seconds 5

$adminEmail = Read-EnvValue ".\.env" "ADMIN_EMAIL"
$adminPassword = Read-EnvValue ".\.env" "ADMIN_PASSWORD"
$loginFile = Join-Path $env:TEMP "potok-login.json"
Write-Utf8 $loginFile (@{ email = $adminEmail; password = $adminPassword } | ConvertTo-Json)
$loginRaw = curl.exe -sS -H "Content-Type: application/json" --data-binary "@$loginFile" http://localhost:3001/api/auth/login
Remove-Item -LiteralPath $loginFile -Force
$login = $loginRaw | ConvertFrom-Json
Write-Host ""
Write-Host ("Вход администратора выполнен, роль " + $login.user.role)
Start-Sleep -Seconds 3

$ext = "demo-video-" + [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$eventFile = Join-Path $env:TEMP "potok-event.json"
@{
    externalId = $ext
    processCode = "order-processing"
    metricCode = "order_processing_time"
    sourceCode = "ingest-api"
    eventTime = [DateTime]::UtcNow.ToString("yyyy-MM-ddTHH:mm:ssZ")
    eventType = "DEMO"
    value = 42.5
    unit = "s"
} | ConvertTo-Json | ForEach-Object { Write-Utf8 $eventFile $_ }

Write-Host ""
Write-Host "--- POST /api/events, новое событие ---"
$created = curl.exe -sS -w "`nHTTP %{http_code}`n" -H "Authorization: Bearer $($login.accessToken)" -H "Content-Type: application/json" --data-binary "@$eventFile" http://localhost:3001/api/events
Show-JsonStatus (($created -split "`n")[0])
Write-Host (($created -split "`n") | Where-Object { $_ -like "HTTP *" })
Start-Sleep -Seconds 5

Write-Host ""
Write-Host "--- Повтор с тем же externalId ---"
$duplicate = curl.exe -sS -w "`nHTTP %{http_code}`n" -H "Authorization: Bearer $($login.accessToken)" -H "Content-Type: application/json" --data-binary "@$eventFile" http://localhost:3001/api/events
Show-JsonStatus (($duplicate -split "`n")[0])
Write-Host (($duplicate -split "`n") | Where-Object { $_ -like "HTTP *" })
Remove-Item -LiteralPath $eventFile -Force
Start-Sleep -Seconds 5

Write-Host ""
Write-Host "--- Пустое тело ---"
$emptyFile = Join-Path $env:TEMP "potok-empty.json"
Write-Utf8 $emptyFile "{}"
$invalid = curl.exe -sS -w "`nHTTP %{http_code}`n" -H "Authorization: Bearer $($login.accessToken)" -H "Content-Type: application/json" --data-binary "@$emptyFile" http://localhost:3001/api/events
Show-JsonStatus (($invalid -split "`n")[0])
Write-Host (($invalid -split "`n") | Where-Object { $_ -like "HTTP *" })
Remove-Item -LiteralPath $emptyFile -Force
Start-Sleep -Seconds 5

Write-Host ""
Write-Host "--- Без авторизации ---"
$anon = curl.exe -sS -o NUL -w "HTTP %{http_code}`n" http://localhost:3001/api/events
Write-Host $anon
Start-Sleep -Seconds 4

$observerFile = Join-Path $env:TEMP "potok-observer.json"
Write-Utf8 $observerFile (@{ email = "observer.demo.potok@example.com"; password = "Observe-demo-1" } | ConvertTo-Json)
$observerRaw = curl.exe -sS -H "Content-Type: application/json" --data-binary "@$observerFile" http://localhost:3001/api/auth/login
Remove-Item -LiteralPath $observerFile -Force
$observer = $observerRaw | ConvertFrom-Json
$again = Join-Path $env:TEMP "potok-observer-event.json"
@{
    externalId = "observer-denied-" + [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    processCode = "order-processing"
    metricCode = "order_processing_time"
    sourceCode = "ingest-api"
    eventTime = [DateTime]::UtcNow.ToString("yyyy-MM-ddTHH:mm:ssZ")
    eventType = "DEMO"
    value = 1
} | ConvertTo-Json | ForEach-Object { Write-Utf8 $again $_ }
Write-Host ""
Write-Host "--- Наблюдатель отправляет событие ---"
$denied = curl.exe -sS -w "`nHTTP %{http_code}`n" -H "Authorization: Bearer $($observer.accessToken)" -H "Content-Type: application/json" --data-binary "@$again" http://localhost:3001/api/events
Show-JsonStatus (($denied -split "`n")[0])
Write-Host (($denied -split "`n") | Where-Object { $_ -like "HTTP *" })
Remove-Item -LiteralPath $again -Force
Start-Sleep -Seconds 6
Write-Host ""
Write-Host "Проверка закончена. Рабочие ряды не удалялись."
Start-Sleep -Seconds 12
