param(
    [string]$GatewayUrl='http://localhost:8088',
    [Microsoft.PowerShell.Commands.WebRequestSession]$Session
)
$ErrorActionPreference='Stop'
if (-not $Session) { $Session = & "$PSScriptRoot/open-course-session.ps1" -GatewayUrl $GatewayUrl }
$csrf = Invoke-RestMethod -WebSession $Session "$GatewayUrl/bff/csrf"
try {
    $headers = @{$csrf.headerName=$csrf.token}
    $owner = Invoke-RestMethod -WebSession $Session -Method Post -Uri "$GatewayUrl/api/owners" `
        -ContentType 'application/json' -Headers $headers -Body '{"name":"Outbox Demo Owner","age":25}'
    $body = @{petName='Outbox Demo Pet';ageMonths=10;sex="FEMALE";species="FOX";breed="This breed";
        ownerId=$owner.id} | ConvertTo-Json
    Invoke-RestMethod -WebSession $Session -Method Post -Uri "$GatewayUrl/api/pets" `
        -ContentType 'application/json' -Headers $headers -Body $body
} finally {
    $null = $Session.Headers.Remove($csrf.headerName)
}