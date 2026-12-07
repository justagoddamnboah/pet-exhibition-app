param([string]$GatewayUrl = 'http://localhost:8088')
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/protection-functions.ps1"
$proxy = Invoke-RestMethod http://localhost:8474/proxies/review -UserAgent 'sop-lab11'
if (@($proxy.toxics | Where-Object name -ne 'course-lab11-latency').Count) {
    throw 'В proxy есть чужие вмешательства. Проверка не изменяет их.'
}
$session = & "$PSScriptRoot/open-course-session.ps1" -GatewayUrl $GatewayUrl -Session $session
$pet = & "$PSScriptRoot/get-demo-pet.ps1" -Session $session -GatewayUrl $GatewayUrl
function Call-Journey {
    & "$PSScriptRoot/invoke-review.ps1" -GatewayUrl $GatewayUrl -Session $session -PetId $pet.id
}
$null = Wait-ProtectionRecovery -GatewayUrl $GatewayUrl -Session $session -PetId $pet.id
$null = & "$PSScriptRoot/set-diagnostic-mode.ps1" -Mode NORMAL
$null = & "$PSScriptRoot/set-network-fault.ps1" -Mode NORMAL
foreach ($i in 1..10) {
    $normal = Call-Journey
    if ($normal.StatusCode -ne 200 -or $normal.Body.degraded) { throw 'Нормальный путь деградирует. Не используйте профиль limiter-demo.' }
}
try {
    $null = & "$PSScriptRoot/set-network-fault.ps1" -Mode LATENCY
    $slow = Call-Journey
    if ($slow.StatusCode -ne 200 -or $slow.Body.reason -ne 'DEPENDENCY_TIMEOUT' -or (Get-JourneyAttempts $slow.RequestId) -ne 2) {
        throw 'Задержка должна дать явную деградацию после двух попыток.'
    }
} finally {
    $null = & "$PSScriptRoot/set-network-fault.ps1" -Mode NORMAL
}
try {
    $null = & "$PSScriptRoot/set-diagnostic-mode.ps1" -Mode FAIL -Seconds 90
    for ($i=0; $i -lt 12 -and (Get-ProtectionState) -ne 'open'; $i++) { $null = Call-Journey }
    if ((Get-ProtectionState) -ne 'open') { throw 'Breaker не открылся.' }
    $blocked = Call-Journey
    if ($blocked.Body.reason -ne 'CIRCUIT_OPEN' -or (Get-JourneyAttempts $blocked.RequestId) -ne 0) {
        throw 'OPEN должен возвращать CIRCUIT_OPEN без сетевой попытки.'
    }
    $health = Invoke-RestMethod "$GatewayUrl/livez"
    $catalogHealth = Invoke-RestMethod http://localhost:8080/livez
    if ($health.status -ne 'UP' -or $catalogHealth.status -ne 'UP') { throw 'OPEN не должен ломать liveness.' }
} finally { $null = & "$PSScriptRoot/set-diagnostic-mode.ps1" -Mode NORMAL }
Start-Sleep -Seconds 11
$probe1 = Call-Journey
$halfOpen = Get-ProtectionState
$probe2 = Call-Journey
if ($probe1.Body.degraded -or $probe2.Body.degraded -or $halfOpen -ne 'half_open' -or (Get-ProtectionState) -ne 'closed') {
    throw 'Ожидались HALF_OPEN после первой успешной пробы и CLOSED после второй.'
}
try {
    $null = & "$PSScriptRoot/set-diagnostic-mode.ps1" -Mode SLOW -Seconds 30
    $burst = @(& "$PSScriptRoot/invoke-review-burst.ps1" -GatewayUrl $GatewayUrl -Session $session -PetId $pet.id)
    $rejected = @($burst | Where-Object Reason -eq 'CAPACITY_LIMIT').Count
    if ($rejected -eq 0 -or @($burst | Where-Object StatusCode -ne 200).Count) {
        throw 'Не обнаружена контролируемая деградация при заполнении bulkhead.'
    }
} finally { $null = & "$PSScriptRoot/set-diagnostic-mode.ps1" -Mode NORMAL }
$recovered = Wait-ProtectionRecovery -GatewayUrl $GatewayUrl -Session $session -PetId $pet.id
[pscustomobject]@{Status='OK';TimeoutReason=$slow.Body.reason;TimeoutAttempts=2;OpenReason=$blocked.Body.reason;
    OpenAttempts=0;FirstProbeState=$halfOpen;FinalState=(Get-ProtectionState);CapacityRejected=$rejected;
    RecoveredDegraded=$recovered.Body.degraded;TimeoutTraceId=$slow.TraceId}