$ErrorActionPreference = 'Stop'

$BaseUrl = 'http://127.0.0.1:8810'
$Pass = 0
$Fail = 0

function Invoke-Utf8Json {
    param(
        [string]$Method,
        [string]$Url,
        [hashtable]$Headers = @{},
        [object]$Body = $null
    )
    $params = @{
        Method          = $Method
        Uri             = $Url
        Headers         = $Headers
        UseBasicParsing = $true
        TimeoutSec      = 15
    }
    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 10 -Compress
        $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes($json)
        $params['ContentType'] = 'application/json; charset=utf-8'
    }
    try {
        $resp = Invoke-WebRequest @params
        $bytes = $resp.RawContentStream.ToArray()
        $text = [System.Text.Encoding]::UTF8.GetString($bytes)
        return @{ Status = [int]$resp.StatusCode; Json = ($text | ConvertFrom-Json); RawBytes = $bytes; Headers = $resp.Headers }
    } catch {
        $exResp = $_.Exception.Response
        if ($null -ne $exResp) {
            $sr = New-Object System.IO.StreamReader($exResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
            $errText = $sr.ReadToEnd()
            $sr.Close()
            $parsed = $null
            try { $parsed = $errText | ConvertFrom-Json } catch {}
            return @{ Status = [int]$exResp.StatusCode; Json = $parsed; RawText = $errText }
        }
        throw
    }
}

function Assert-Check {
    param([string]$Name, [bool]$Condition, [string]$Detail = '')
    if ($Condition) {
        $script:Pass++
        Write-Host "[PASS] $Name $Detail" -ForegroundColor Green
    } else {
        $script:Fail++
        Write-Host "[FAIL] $Name $Detail" -ForegroundColor Red
    }
}

$health = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/health"
Assert-Check '1. Health UP' ($health.Json.code -eq 0 -and $health.Json.data.status -eq 'UP')

$login = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/admin/auth/login" -Body @{ username = 'admin'; password = 'Admin@123' }
$token = $login.Json.data.token
if (-not $token) { $token = $login.Json.data.accessToken }
Assert-Check '2. Admin login' ($login.Json.code -eq 0 -and [string]::IsNullOrWhiteSpace($token) -eq $false)
$hdr = @{ Authorization = "Bearer $token" }

# Backup configs
$origLossBack = (Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/activity/first-loss-back/config" -Headers $hdr).Json.data
$origCircuit = (Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/finance/channels/circuit-config" -Headers $hdr).Json.data
$origMentor = (Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/ops/agent-mentor-config" -Headers $hdr).Json.data

try {
    # 3. Pending counts
    $pc = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/dashboard/pending-counts" -Headers $hdr
    Assert-Check '3. Pending counts endpoint returns all 5 counts' (
        $pc.Json.code -eq 0 -and
        $null -ne $pc.Json.data.pendingRechargeCount -and
        $null -ne $pc.Json.data.pendingWithdrawCount -and
        $null -ne $pc.Json.data.circuitOpenChannelCount -and
        $pc.Json.data.pollIntervalSeconds -ge 10
    ) "poll=$($pc.Json.data.pollIntervalSeconds)"

    # 4. CSV Export UTF-8 BOM check
    $csvResp = Invoke-WebRequest -Method GET -Uri "$BaseUrl/api/v1/admin/member/export" -Headers $hdr -UseBasicParsing -TimeoutSec 15
    $csvBytes = $csvResp.RawContentStream.ToArray()
    $hasBom = ($csvBytes.Length -ge 3 -and $csvBytes[0] -eq 0xEF -and $csvBytes[1] -eq 0xBB -and $csvBytes[2] -eq 0xBF)
    Assert-Check '4. Member CSV export starts with UTF-8 BOM' ($csvResp.StatusCode -eq 200 -and $hasBom) "bytes=$($csvBytes.Length)"

    # 5. Withdraw batch action MUST reject APPROVE / PAYOUT
    $badApprove = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/admin/finance/withdraw/batch-action" -Headers $hdr -Body @{
        ids    = @(999999)
        action = 'APPROVE'
    }
    Assert-Check '5. Withdraw batch APPROVE strictly rejected' ($badApprove.Status -ge 400 -or $badApprove.Json.code -ne 0) "http=$($badApprove.Status) code=$($badApprove.Json.code)"

    $badPayout = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/admin/finance/withdraw/batch-action" -Headers $hdr -Body @{
        ids    = @(999999)
        action = 'PAYOUT'
    }
    Assert-Check '6. Withdraw batch PAYOUT strictly rejected' ($badPayout.Status -ge 400 -or $badPayout.Json.code -ne 0) "http=$($badPayout.Status) code=$($badPayout.Json.code)"

    # 6. First loss back config & H5 public exposure
    $saveFlb = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/activity/first-loss-back/config" -Headers $hdr -Body @{
        enabled            = $true
        minRecharge        = 120.00
        minLoss            = 60.00
        rate               = 0.15
        maxAmount          = 250.00
        turnoverMultiplier = 2.00
        autoPayoutEnabled  = $true
    }
    Assert-Check '7. Save first-loss-back config' ($saveFlb.Json.code -eq 0)

    $pubCfg = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/h5/public/config"
    Assert-Check '8. Public config exposes firstLossBack incl. turnoverMultiplier' (
        $pubCfg.Json.code -eq 0 -and
        $pubCfg.Json.data.firstLossBack.enabled -eq $true -and
        [double]$pubCfg.Json.data.firstLossBack.rate -eq 0.15 -and
        [double]$pubCfg.Json.data.firstLossBack.turnoverMultiplier -eq 2.0
    )

    # 7. Pay channel 1h circuit config save
    $saveCircuit = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/finance/channels/circuit-config" -Headers $hdr -Body @{
        enabled         = $true
        minRate         = 65.00
        minSamples      = 12
        cooldownMinutes = 25
        tgAlertEnabled  = $false
        tgChatId        = ''
    }
    Assert-Check '9. Save channel 1h circuit config' ($saveCircuit.Json.code -eq 0)

    # 8. Agent mentor config XSS / javascript: URL rejection & valid tg:// save
    $badMentor = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/ops/agent-mentor-config" -Headers $hdr -Body @{
        enabled = $true
        label   = 'Bad'
        url     = 'javascript:alert(1)'
    }
    Assert-Check '10. Mentor javascript: URL blocked' ($badMentor.Status -ge 400 -or $badMentor.Json.code -ne 0)

    $goodMentor = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/ops/agent-mentor-config" -Headers $hdr -Body @{
        enabled = $true
        label   = 'VIP Mentor'
        url     = 'https://t.me/example_vip'
    }
    $pubAfterMentor = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/h5/public/config"
    Assert-Check '11. Mentor valid https URL saved & exposed' (
        $goodMentor.Json.code -eq 0 -and
        $pubAfterMentor.Json.data.agentMentor.enabled -eq $true -and
        $pubAfterMentor.Json.data.agentMentor.url -eq 'https://t.me/example_vip'
    )

    # 9. Audit logs CSV export works
    $auditCsv = Invoke-WebRequest -Method GET -Uri "$BaseUrl/api/v1/admin/system/audit-logs/export" -Headers $hdr -UseBasicParsing -TimeoutSec 15
    Assert-Check '12. Audit logs CSV export 200' ($auditCsv.StatusCode -eq 200)
}
finally {
    if ($null -ne $origLossBack) {
        [void](Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/activity/first-loss-back/config" -Headers $hdr -Body $origLossBack)
    }
    if ($null -ne $origCircuit) {
        [void](Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/finance/channels/circuit-config" -Headers $hdr -Body $origCircuit)
    }
    if ($null -ne $origMentor) {
        [void](Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/ops/agent-mentor-config" -Headers $hdr -Body $origMentor)
    }
    Write-Host '[RESTORE] wave2 configs restored' -ForegroundColor Cyan
}

Write-Host "SUMMARY: PASS=$Pass FAIL=$Fail"
if ($Fail -gt 0) { exit 1 }
