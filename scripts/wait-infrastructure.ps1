param([int]$TimeoutSeconds=120)
$ErrorActionPreference='Stop'
$deadline=[datetime]::UtcNow.AddSeconds($TimeoutSeconds)
do {
    $ready=$true
    foreach($service in @('postgres','audit-postgres','rabbitmq','redis')) {
        $container = & docker compose ps -q $service
        if (-not $container) { $ready=$false; continue }
        $health = & docker inspect --format '{{.State.Health.Status}}' $container
        if ($LASTEXITCODE -ne 0 -or $health -ne 'healthy') { $ready=$false }
    }
    try {
        $discovery=Invoke-RestMethod 'http://localhost:8085/realms/course/.well-known/openid-configuration' -TimeoutSec 3
        if ($discovery.issuer -ne 'http://localhost:8085/realms/course') { $ready=$false }
    } catch { $ready=$false }
    if ($ready) { return [pscustomobject]@{Status='OK';OidcIssuer=$discovery.issuer} }
    Start-Sleep -Seconds 1
} while([datetime]::UtcNow -lt $deadline)
throw 'Инфраструктура не готова. Проверьте docker compose ps и журналы своих контейнеров, не отключая безопасность.'