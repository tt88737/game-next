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
        return @{ Status = [int]$resp.StatusCode; Json = ($text | ConvertFrom-Json); RawText = $text }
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

$adminLogin = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/admin/auth/login" -Body @{ username = 'admin'; password = 'Admin@123' }
$adminToken = $adminLogin.Json.data.token
if (-not $adminToken) { $adminToken = $adminLogin.Json.data.accessToken }
$adminHdr = @{ Authorization = "Bearer $adminToken" }
Assert-Check '2. Admin login' ($adminLogin.Json.code -eq 0 -and [string]::IsNullOrWhiteSpace($adminToken) -eq $false)

# Backup compliance config & first-loss-back config (for rollback test)
$origCompliance = (Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/system/compliance-config" -Headers $adminHdr).Json.data
$origFlb = (Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/activity/first-loss-back/config" -Headers $adminHdr).Json.data

try {
    # 3. Admin profile 2FA warning fields
    $profile = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/auth/profile" -Headers $adminHdr
    Assert-Check '3. Admin profile exposes roleCodes & highRiskRoleWithout2fa' (
        $profile.Json.code -eq 0 -and
        $null -ne $profile.Json.data.roleCodes -and
        $null -ne $profile.Json.data.highRiskRoleWithout2fa
    ) "roles=$($profile.Json.data.roleCodes -join ',') warn=$($profile.Json.data.highRiskRoleWithout2fa)"

    # 4. Trigger high-risk config change (ACTIVITY_FIRST_LOSS) -> snapshot Diff -> rollback
    $newMax = if ([double]$origFlb.maxAmount -eq 199.0) { 211.0 } else { 199.0 }
    $saveFlb = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/activity/first-loss-back/config" -Headers $adminHdr -Body @{
        enabled            = $origFlb.enabled
        minRecharge        = $origFlb.minRecharge
        minLoss            = $origFlb.minLoss
        rate               = $origFlb.rate
        maxAmount          = $newMax
        turnoverMultiplier = $origFlb.turnoverMultiplier
        autoPayoutEnabled  = $origFlb.autoPayoutEnabled
    }
    Assert-Check '4. Update first-loss-back to create snapshot' ($saveFlb.Json.code -eq 0)

    $auditPage = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/system/audit-logs?targetType=ACTIVITY_FIRST_LOSS&hasSnapshot=true&pageNo=1&pageSize=5" -Headers $adminHdr
    $snapId = $auditPage.Json.data.records[0].id
    Assert-Check '5. Snapshot audit log recorded' ($auditPage.Json.code -eq 0 -and $null -ne $snapId) "auditId=$snapId"

    $diff = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/system/audit-logs/$snapId/diff" -Headers $adminHdr
    Assert-Check '6. Diff endpoint returns field changes & canRollback' (
        $diff.Json.code -eq 0 -and
        $diff.Json.data.canRollback -eq $true -and
        $diff.Json.data.diffs.Count -ge 1
    ) "diffs=$($diff.Json.data.diffs.Count)"

    $rb = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/admin/system/audit-logs/$snapId/rollback" -Headers $adminHdr -Body @{
        confirm = $true
        reason  = 'QA E2E rollback test'
    }
    $afterRbFlb = (Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/activity/first-loss-back/config" -Headers $adminHdr).Json.data
    Assert-Check '7. Super admin rollback restores original value' (
        $rb.Json.code -eq 0 -and
        [double]$afterRbFlb.maxAmount -eq [double]$origFlb.maxAmount
    ) "restored=$($afterRbFlb.maxAmount)"

    # 5. Legal docs public endpoint (fallback & 4 types)
    $docs = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/h5/public/legal-docs?locale=pt-BR"
    Assert-Check '8. Public legal-docs returns 4 types for pt-BR' ($docs.Json.code -eq 0 -and $docs.Json.data.Count -ge 4) "count=$($docs.Json.data.Count)"

    # 6. Enable requireAgeTerms=true and verify registration enforcement
    $enableTerms = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/system/compliance-config" -Headers $adminHdr -Body @{
        adminRequire2faHighRisk = $origCompliance.adminRequire2faHighRisk
        requireAgeTerms         = $true
        enableCookieBanner      = $origCompliance.enableCookieBanner
        enableResponsibleGaming = $origCompliance.enableResponsibleGaming
        requireKycForWithdraw   = $true
    }
    Assert-Check '9. Enable requireAgeTerms + requireKycForWithdraw' ($enableTerms.Json.code -eq 0)

    $ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    $acct = "wl53_$ts"
    $regNoTerms = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/auth/register" -Body @{
        account  = $acct
        password = 'Password@123'
    }
    Assert-Check '10. Register without acceptTerms blocked (40001)' ($regNoTerms.Json.code -eq 40001) "code=$($regNoTerms.Json.code)"

    $regOk = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/auth/register" -Body @{
        account     = $acct
        password    = 'Password@123'
        acceptTerms = $true
        locale      = 'zh-CN'
    }
    $h5Token = $regOk.Json.data.token
    if (-not $h5Token) { $h5Token = $regOk.Json.data.accessToken }
    $h5Hdr = @{ Authorization = "Bearer $h5Token" }
    Assert-Check '11. Register with acceptTerms=true succeeds' ($regOk.Json.code -eq 0 -and [string]::IsNullOrWhiteSpace($h5Token) -eq $false)

    # 7. Anonymous access to /uploads/kyc/** MUST be denied (401/403)
    $anonKyc = Invoke-Utf8Json -Method GET -Url "$BaseUrl/uploads/kyc/test-probe.png"
    Assert-Check '12. Anonymous /uploads/kyc/** blocked' ($anonKyc.Status -eq 401 -or $anonKyc.Status -eq 403) "http=$($anonKyc.Status)"

    # 8. Responsible gaming set deposit limit & verify immediate tighten
    $rgSave = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/h5/member/responsible-gaming" -Headers $h5Hdr -Body @{
        dailyDepositLimit = 200
    }
    $rgGet = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/h5/member/responsible-gaming" -Headers $h5Hdr
    Assert-Check '13. RG dailyDepositLimit tighten applies immediately' ($rgSave.Json.code -eq 0 -and [double]$rgGet.Json.data.dailyDepositLimit -eq 200.0)

    # 9. KYC external URL rejected (40001)
    $badKyc = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/member/kyc/submit" -Headers $h5Hdr -Body @{
        realName      = 'Test User'
        idType        = 'ID_CARD'
        idNumber      = '110101199001011234'
        frontImageUrl = 'https://evil.example.com/fake.png'
        selfieUrl     = '/uploads/kyc/self.png'
    }
    Assert-Check '14. KYC external image URL blocked (40001)' ($badKyc.Json.code -eq 40001) "code=$($badKyc.Json.code)"
}
finally {
    if ($null -ne $origCompliance) {
        [void](Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/system/compliance-config" -Headers $adminHdr -Body $origCompliance)
    }
    if ($null -ne $origFlb) {
        [void](Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/activity/first-loss-back/config" -Headers $adminHdr -Body $origFlb)
    }
    Write-Host '[RESTORE] wave3 configs restored' -ForegroundColor Cyan
}

Write-Host "SUMMARY: PASS=$Pass FAIL=$Fail"
if ($Fail -gt 0) { exit 1 }
