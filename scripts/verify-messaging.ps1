param(
    [string]$GatewayUrl='http://localhost:8088',
    [ValidatePattern('^enterprise-pets-lab11(?:-[a-z0-9][a-z0-9-]*)?$')]
    [string]$ExpectedProjectName='enterprise-pets-lab11'
)
$ErrorActionPreference='Stop'
. "$PSScriptRoot/messaging-functions.ps1"
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $configuration = (& docker compose config --format json | ConvertFrom-Json)
    if ($LASTEXITCODE -ne 0 -or $configuration.name -ne $ExpectedProjectName) {
        throw 'Проверка предназначена только для собственного стенда работы 11.'
    }
    $session = & "$PSScriptRoot/open-course-session.ps1" -GatewayUrl $GatewayUrl
    $normal = & "$PSScriptRoot/new-demo-pet.ps1" -GatewayUrl $GatewayUrl -Session $session
    $first = Wait-CourseDelivery $normal.id
    try {
        & docker compose stop rabbitmq | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Не удалось остановить учебный брокер' }
        $offline = & "$PSScriptRoot/new-demo-pet.ps1" -GatewayUrl $GatewayUrl -Session $session
        $pending = Get-CourseEvent $offline.id
        if ($pending.published_at) { throw 'Во время остановки брокера ожидалась pending-запись' }
    } finally {
        & docker compose start rabbitmq | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Не удалось восстановить учебный брокер' }
    }
    $recovered = Wait-CourseDelivery $offline.id
    $duplicatesBefore = Get-CourseDuplicateCount
    Send-CourseEvent $recovered.payload
    Send-CourseEvent $recovered.payload
    $deadline = [datetime]::UtcNow.AddSeconds(20)
    while ((Get-CourseDuplicateCount) -lt ($duplicatesBefore+2) -and [datetime]::UtcNow -lt $deadline) {
        Start-Sleep -Milliseconds 500
    }
    if ((Get-CourseDuplicateCount) -lt ($duplicatesBefore+2) -or (Get-CourseAuditCount $recovered.id) -ne 1) {
        throw 'Повторы не подтверждены или дали более одного эффекта'
    }
    $queueUrl = 'http://localhost:15672/api/queues/%2F/pets.audit.dlq.v1'
    $before = (Invoke-RestMethod $queueUrl -Headers (Get-CourseRabbitHeaders)).messages
    Send-CourseEvent '{"invalid":true}'
    $deadline = [datetime]::UtcNow.AddSeconds(25)
    do {
        Start-Sleep -Seconds 1
        $after = (Invoke-RestMethod $queueUrl -Headers (Get-CourseRabbitHeaders)).messages
    } while ($after -le $before -and [datetime]::UtcNow -lt $deadline)
    if ($after -le $before) { throw 'Некорректное сообщение не обнаружено в DLQ' }
    [pscustomobject]@{Status='OK';NormalEvent=$first.id;RecoveredEvent=$recovered.id;OutagePet=$offline.id;
        AuditRows=(Get-CourseAuditCount $recovered.id);DuplicatesObserved=2;DlqIncrease=($after-$before)}
} finally { Pop-Location }