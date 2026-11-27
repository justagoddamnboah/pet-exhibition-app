## Быстрый запуск

```powershell
docker compose up -d
.\mvnw.cmd -DskipTests install
```

Каждая следующая команда выполняется в отдельном терминале:

```powershell
.\mvnw.cmd -pl review-service spring-boot:run
```

```powershell
.\mvnw.cmd -pl exhibition-service spring-boot:run
```

```powershell
.\mvnw.cmd -pl gateway-service spring-boot:run
```

После готовности инфраструктуры и приложений:

```powershell
.\scripts\smoke-health.ps1
.\scripts\invoke-review.ps1 | Format-List
.\scripts\verify-resilience.ps1 | Format-List
.\scripts\verify-idempotency.ps1 | Format-List
.\scripts\verify-tracing.ps1 | Format-List
.\mvnw.cmd test
```

Tempo и Loki после первого обращения к ready могут ещё выдерживать начальный интервал готовности. Если они сообщают о 15 секундах ожидания, повторите smoke-health через 20 секунд. Не меняйте настройки безопасности из-за этого ответа.

## Если порты заняты

Для BFF задайте в его терминале `$env:SERVER_PORT='18088'` перед запуском. Проверочным скриптам передавайте `-GatewayUrl http://localhost:18088`.

Для отзывов задайте в их терминале `$env:SERVER_PORT='18083'` перед запуском. В терминале проверок после запуска Toxiproxy:

```powershell
.\scripts\set-review-port.ps1 -Port 18083
.\scripts\smoke-health.ps1 -GatewayUrl http://localhost:18088
.\scripts\verify-resilience.ps1 -GatewayUrl http://localhost:18088
```

## Восстановление, остановка и данные

```powershell
.\scripts\set-network-fault.ps1 -Mode NORMAL
.\scripts\set-diagnostic-mode.ps1 -Mode NORMAL
```
