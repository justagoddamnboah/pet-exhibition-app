param([string]$GatewayUrl = 'http://localhost:8088',
    [string]$ReviewUrl = $(if ($env:COURSE_REVIEW_PORT) { "http://localhost:$env:COURSE_REVIEW_PORT" } else { 'http://localhost:8083' }))
$ErrorActionPreference = 'Stop'
$urls = @(
    "$GatewayUrl/livez", "$GatewayUrl/readyz",
    'http://localhost:8080/livez', 'http://localhost:8080/readyz',
    "$ReviewUrl/livez", "$ReviewUrl/readyz",
    'http://localhost:9088/actuator/prometheus',
    'http://localhost:9080/actuator/prometheus',
    'http://localhost:9083/actuator/prometheus',
    'http://localhost:8081/livez', 'http://localhost:8081/readyz',
    'http://localhost:9081/actuator/prometheus',
    'http://localhost:9090/-/ready', 'http://localhost:9093/-/ready',
    'http://localhost:3100/ready', 'http://localhost:3200/ready',
    'http://localhost:3000/api/health'
)
foreach ($url in $urls) {
    $deadline=[datetime]::UtcNow.AddSeconds(30)
    do {
        $response=$null
        try { $response=Invoke-WebRequest -Uri $url -TimeoutSec 3 -SkipHttpErrorCheck } catch { }
        if ($response -and $response.StatusCode -eq 200) { break }
        if ($response -and $response.StatusCode -in @(401,403,404)) { throw "Неверный доступ или путь: $url ($($response.StatusCode))" }
        if ([datetime]::UtcNow -ge $deadline) { throw "Не готов за 30 секунд: $url" }
        Start-Sleep -Seconds 1
    } while ($true)
    [pscustomobject]@{Url=$url; Status=[int]$response.StatusCode}
}
