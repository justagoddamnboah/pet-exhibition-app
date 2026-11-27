param(
    [ValidateSet('NORMAL','LATENCY','DISCONNECT')][string]$Mode = 'NORMAL',
    [ValidateRange(0,10000)][int]$LatencyMs = 1300,
    [ValidateRange(0,1000)][int]$JitterMs = 100,
    [string]$ProxyApi = 'http://localhost:8474',
    [ValidateRange(1024,65535)][int]$ReviewPort = $(if ($env:COURSE_REVIEW_PORT) { [int]$env:COURSE_REVIEW_PORT } else { 8083 })
)
$ErrorActionPreference = 'Stop'
$uri = "$ProxyApi/proxies/review"
$proxy = Invoke-RestMethod $uri -UserAgent 'sop-lab10'
if ($proxy.upstream -ne "host.docker.internal:$ReviewPort" -or $proxy.listen -notin @('0.0.0.0:8666','[::]:8666')) {
    throw 'Параметры proxy отличаются от учебного стенда; изменение отменено.'
}
$toxicName = 'course-lab10-latency'
if (@($proxy.toxics | Where-Object name -eq $toxicName).Count) {
    $null = Invoke-RestMethod -Method Delete "$uri/toxics/$toxicName" -UserAgent 'sop-lab10'
}
$body = @{name='review';listen=$proxy.listen;upstream=$proxy.upstream;enabled=($Mode -ne 'DISCONNECT')} | ConvertTo-Json
$null = Invoke-RestMethod -Method Post -Uri $uri -ContentType 'application/json' -Body $body -UserAgent 'sop-lab10'
if ($Mode -eq 'LATENCY') {
    $body = @{name=$toxicName;type='latency';stream='downstream';toxicity=1.0;
        attributes=@{latency=$LatencyMs;jitter=$JitterMs}} | ConvertTo-Json -Depth 4
    $null = Invoke-RestMethod -Method Post -Uri "$uri/toxics" -ContentType 'application/json' -Body $body -UserAgent 'sop-lab10'
}
Invoke-RestMethod $uri -UserAgent 'sop-lab10' | Select-Object name,enabled,toxics