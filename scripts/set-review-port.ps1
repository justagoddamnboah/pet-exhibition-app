param([ValidateRange(1024,65535)][int]$Port=8083)
$ErrorActionPreference='Stop'
$uri='http://localhost:8474/proxies/review'
$proxy=Invoke-RestMethod $uri -UserAgent 'sop-lab11'
if ($proxy.listen -notin @('0.0.0.0:8666','[::]:8666') -or $proxy.upstream -notmatch '^host\.docker\.internal:\d+$') {
    throw 'Это не ожидаемый локальный proxy отзывов.'
}
if (@($proxy.toxics).Count) { throw 'Сначала выключите сетевые вмешательства.' }
$body=@{name='review';listen=$proxy.listen;upstream="host.docker.internal:$Port";enabled=$true} | ConvertTo-Json
$null=Invoke-RestMethod -Method Post -Uri $uri -ContentType 'application/json' -Body $body -UserAgent 'sop-lab11'
$env:COURSE_REview_PORT=[string]$Port
[pscustomobject]@{Proxy='review';ServicePort=$Port;Note='Порт приложения задаётся отдельно в его терминале через SERVER_PORT.'}