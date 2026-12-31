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
    $resp = Invoke-WebRequest @params
    $bytes = $resp.RawContentStream.ToArray()
    $text = [System.Text.Encoding]::UTF8.GetString($bytes)
    return $text | ConvertFrom-Json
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

# 1. Health check
$health = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/health"
Assert-Check '1. Health UP' ($health.code -eq 0 -and $health.data.status -eq 'UP')

# 2. Admin login
$adminLogin = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/admin/auth/login" -Body @{
    username = 'admin'
    password = 'Admin@123'
}
$adminToken = $adminLogin.data.token
if (-not $adminToken) { $adminToken = $adminLogin.data.accessToken }
Assert-Check '2. Admin login' ($adminLogin.code -eq 0 -and [string]::IsNullOrWhiteSpace($adminToken) -eq $false)
$adminHeaders = @{ Authorization = "Bearer $adminToken" }

# Backup original site config
$origCfgRes = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/admin/system/site-config" -Headers $adminHeaders
Assert-Check '3. Fetch original site-config' ($origCfgRes.code -eq 0)
$origCfg = $origCfgRes.data
$origRate = $origCfg.currency.usdtExchangeRate
$origWithdrawTypes = @($origCfg.features.enabledWithdrawTypes)
$origCode = $origCfg.currency.code
$origSymbol = $origCfg.currency.symbol

try {
    # 3. D-03 Dynamic FX rate check
    $savePayload = @{
        currency = @{
            code                 = 'BRL'
            symbol               = 'R$'
            decimals             = 2
            position             = 'PREFIX'
            quickRechargeAmounts = @($origCfg.currency.quickRechargeAmounts)
            quickBetAmounts      = @($origCfg.currency.quickBetAmounts)
            usdtExchangeRate     = 5.65
        }
        features = @{
            enableSafe           = $origCfg.features.enableSafe
            enableMall           = $origCfg.features.enableMall
            enableLottery        = $origCfg.features.enableLottery
            enableThirdGames     = $origCfg.features.enableThirdGames
            enableAgentApply     = $origCfg.features.enableAgentApply
            registerMode         = $origCfg.features.registerMode
            enabledWithdrawTypes = @('BANK_CARD', 'UPI', 'PIX', 'GCASH', 'PAYMAYA', 'USDT_TRC20')
        }
    }
    $saveRes = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/system/site-config" -Headers $adminHeaders -Body $savePayload
    Assert-Check '4. Save BRL + FX 5.65 + GCASH/PAYMAYA' ($saveRes.code -eq 0)

    $pubRes = Invoke-Utf8Json -Method GET -Url "$BaseUrl/api/v1/h5/public/config"
    Assert-Check '5. H5 public config exposes dynamic FX & timestamp' (
        $pubRes.code -eq 0 -and
        $pubRes.data.currency.code -eq 'BRL' -and
        [double]$pubRes.data.currency.usdtExchangeRate -eq 5.65 -and
        [string]::IsNullOrWhiteSpace($pubRes.data.currency.usdtRateUpdatedAt) -eq $false
    ) "rate=$($pubRes.data.currency.usdtExchangeRate) updated=$($pubRes.data.currency.usdtRateUpdatedAt)"

    # 4. Register temporary H5 user for D-01 & D-02 checks
    $randSuffix = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    $username = "wl51_$randSuffix"
    $fp = "devfp_$randSuffix"
    $regRes = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/auth/register" -Body @{
        account  = $username
        password = 'Password@123'
        deviceFp = $fp
    }
    Assert-Check '6. Register H5 test user' ($regRes.code -eq 0)
    $h5Token = $regRes.data.token
    if (-not $h5Token) { $h5Token = $regRes.data.accessToken }

    # 5. D-01 Browser request MUST be blocked with 40001
    $claimBrowser = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/activity/app-install-bonus/claim" -Headers @{
        Authorization   = "Bearer $h5Token"
        'X-Client-Mode' = 'browser'
        'X-Device-Fp'   = $fp
    }
    Assert-Check '7. D-01 browser claim blocked (40001)' ($claimBrowser.code -eq 40001) "code=$($claimBrowser.code) msg=$($claimBrowser.message)"

    # 6. D-01 Valid PWA request succeeds
    $claimPwa = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/activity/app-install-bonus/claim" -Headers @{
        Authorization   = "Bearer $h5Token"
        'X-Client-Mode' = 'pwa-standalone'
        'X-Device-Fp'   = $fp
    }
    Assert-Check '8. D-01 pwa-standalone claim allowed' ($claimPwa.code -eq 0) "code=$($claimPwa.code) amount=$($claimPwa.data.amount)"

    # 7. D-01 Same user second claim blocked with 50001
    $claimDup = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/activity/app-install-bonus/claim" -Headers @{
        Authorization   = "Bearer $h5Token"
        'X-Client-Mode' = 'pwa-standalone'
        'X-Device-Fp'   = $fp
    }
    Assert-Check '9. D-01 duplicate user claim blocked (50001)' ($claimDup.code -eq 50001) "code=$($claimDup.code)"

    # 8. D-02 Invalid PIX CPF rejected with 40001
    $badPix = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/finance/bank-cards" -Headers @{
        Authorization = "Bearer $h5Token"
    } -Body @{
        accountType   = 'PIX'
        bankName      = 'PIX'
        accountName   = 'Carlos Silva'
        pixKeyType    = 'CPF'
        taxId         = '11111111111'
        walletAccount = '11111111111'
        cardNo        = '11111111111'
    }
    Assert-Check '10. D-02 invalid PIX CPF blocked (40001)' ($badPix.code -eq 40001) "code=$($badPix.code) msg=$($badPix.message)"

    # 9. D-02 Valid PIX CPF succeeds
    $goodPix = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/finance/bank-cards" -Headers @{
        Authorization = "Bearer $h5Token"
    } -Body @{
        accountType   = 'PIX'
        bankName      = 'PIX'
        accountName   = 'Carlos Silva'
        pixKeyType    = 'CPF'
        taxId         = '52998224725'
        walletAccount = '52998224725'
        cardNo        = '52998224725'
    }
    Assert-Check '11. D-02 valid PIX CPF saved' ($goodPix.code -eq 0) "code=$($goodPix.code) msg=$($goodPix.message) data=$($goodPix.data | ConvertTo-Json -Compress)"

    # 10. D-02 Valid GCASH succeeds
    $goodGcash = Invoke-Utf8Json -Method POST -Url "$BaseUrl/api/v1/h5/finance/bank-cards" -Headers @{
        Authorization = "Bearer $h5Token"
    } -Body @{
        accountType   = 'GCASH'
        bankName      = 'GCash'
        accountName   = 'Juan Cruz'
        walletAccount = '09171234567'
        cardNo        = '09171234567'
    }
    Assert-Check '12. D-02 valid GCash saved' ($goodGcash.code -eq 0) "code=$($goodGcash.code) msg=$($goodGcash.message) data=$($goodGcash.data | ConvertTo-Json -Compress)"

    # 11. D-02 Reject unsupported locale th-TH
    $badLang = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/system/site-config" -Headers $adminHeaders -Body @{
        locale = @{
            defaultLang  = 'zh-CN'
            enabledLangs = @('zh-CN', 'th-TH')
            timezone     = 'Asia/Shanghai'
        }
    }
    Assert-Check '13. Unsupported locale th-TH blocked (40001)' ($badLang.code -eq 40001) "code=$($badLang.code)"
}
finally {
    # Restore original currency & withdraw types
    $restorePayload = @{
        currency = @{
            code                 = $origCode
            symbol               = $origSymbol
            decimals             = $origCfg.currency.decimals
            position             = $origCfg.currency.position
            quickRechargeAmounts = @($origCfg.currency.quickRechargeAmounts)
            quickBetAmounts      = @($origCfg.currency.quickBetAmounts)
            usdtExchangeRate     = if ($null -ne $origRate) { $origRate } else { 7.25 }
        }
        features = @{
            enableSafe           = $origCfg.features.enableSafe
            enableMall           = $origCfg.features.enableMall
            enableLottery        = $origCfg.features.enableLottery
            enableThirdGames     = $origCfg.features.enableThirdGames
            enableAgentApply     = $origCfg.features.enableAgentApply
            registerMode         = $origCfg.features.registerMode
            enabledWithdrawTypes = $origWithdrawTypes
        }
    }
    $restoreRes = Invoke-Utf8Json -Method PUT -Url "$BaseUrl/api/v1/admin/system/site-config" -Headers $adminHeaders -Body $restorePayload
    Write-Host "[RESTORE] site-config restored code=$($restoreRes.code)" -ForegroundColor Cyan
}

Write-Host "SUMMARY: PASS=$Pass FAIL=$Fail"
if ($Fail -gt 0) { exit 1 }
