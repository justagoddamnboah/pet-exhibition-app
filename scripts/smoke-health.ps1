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
    'http://localhost:9090/-/ready', 'http://localhost:9093/-/ready',
    'http://localhost:3100/ready', 'http://localhost:3200/ready',
    'http://localhost:3000/api/health'
)
foreach ($url in $urls) {
    $response = Invoke-WebRequest -Uri $url -TimeoutSec 10
    if ($response.StatusCode -ne 200) { throw "Не готов: $url" }
    [pscustomobject]@{Url=$url; Status=[int]$response.StatusCode}
}
