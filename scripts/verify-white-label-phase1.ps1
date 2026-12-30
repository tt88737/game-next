# Spec 48: 白标多客户全后台可配置化 Phase 1 端到端接口验收脚本
# 验证完成后自动恢复默认 black-gold + CNY ¥ + 全功能开启配置

$ErrorActionPreference = "Stop"
$base = "http://127.0.0.1:8810/api/v1"
$passed = 0
$failed = 0

function Assert-Check($name, $cond, $detail = "") {
    if ($cond) {
        Write-Host "[PASS] $name" -ForegroundColor Green
        $script:passed++
    } else {
        Write-Host "[FAIL] $name $detail" -ForegroundColor Red
        $script:failed++
    }
}

Write-Host "=== Spec 48 白标 Phase 1 端到端接口验收 ===" -ForegroundColor Cyan

# 1. 健康检查
$health = Invoke-RestMethod -Uri "$base/health" -Method Get
Assert-Check "1. 后端健康检查 UP" ($health.code -eq 0 -or $health.status -eq "UP" -or $health.data.status -eq "UP") ($health | ConvertTo-Json -Compress)

# 2. 管理员登录（使用本地默认账号）
$adminUser = if ($env:ADMIN_USER) { $env:ADMIN_USER } else { "admin" }
$adminPass = if ($env:ADMIN_PASS) { $env:ADMIN_PASS } else { "Admin@123" }
$loginResp = Invoke-RestMethod -Uri "$base/admin/auth/login" -Method Post -ContentType "application/json" -Body (@{ username = $adminUser; password = $adminPass } | ConvertTo-Json)
$adminToken = $loginResp.data.accessToken
if (-not $adminToken) { $adminToken = $loginResp.data.token }
Assert-Check "2. 管理员登录获取 JWT" ([string]::IsNullOrEmpty($adminToken) -eq $false)

$adminHeaders = @{ Authorization = "Bearer $adminToken" }

# 3. 读取原始站点配置与开站自检清单
function Invoke-Utf8Json($Method, $Uri, $Headers = @{}, $BodyObj = $null) {
    $params = @{
        Uri = $Uri
        Method = $Method
        Headers = $Headers
        UseBasicParsing = $true
    }
    if ($null -ne $BodyObj) {
        $json = $BodyObj | ConvertTo-Json -Depth 6
        $params["ContentType"] = "application/json;charset=UTF-8"
        $params["Body"] = [System.Text.Encoding]::UTF8.GetBytes($json)
    }
    $web = Invoke-WebRequest @params
    $text = [System.Text.Encoding]::UTF8.GetString($web.RawContentStream.ToArray())
    return @{
        StatusCode = [int]$web.StatusCode
        Headers = $web.Headers
        Text = $text
        Json = ($text | ConvertFrom-Json)
    }
}

$origCfgWrap = Invoke-Utf8Json "GET" "$base/admin/system/site-config" $adminHeaders
$origCfg = $origCfgWrap.Json.data
Assert-Check "3. GET /admin/system/site-config 默认值" ($origCfg.brand.siteName -ne $null -and $origCfg.currency.code -ne $null -and $origCfg.theme.preset -ne $null)

$checklistWrap = Invoke-Utf8Json "GET" "$base/admin/system/site-config/checklist" $adminHeaders
Assert-Check "4. GET /admin/system/site-config/checklist 返回6项" ($checklistWrap.Json.data.totalCount -eq 6) ("total=$($checklistWrap.Json.data.totalCount)")

# 3.1 在默认配置（允许免邀请码注册）下准备临时 H5 测试 JWT
$h5Token = $null
$tmpAccount = "wlchk$(Get-Random -Minimum 10000 -Maximum 99999)"
try {
    $regTmp = Invoke-RestMethod -Uri "$base/h5/auth/register" -Method Post -ContentType "application/json" -Body (@{ account = $tmpAccount; password = "Password123" } | ConvertTo-Json)
    $h5Token = $regTmp.data.accessToken
    if (-not $h5Token) { $h5Token = $regTmp.data.token }
} catch {}

try {
    # 4. 切换为模拟客户 B：RoyalWin India（INR ₹ + emerald-light + 关闭保险箱/商城 + 强制邀请码）
    $clientB = @{
        brand = @{
            siteName = "RoyalWin India"
            brandTagline = "Fast Payout · Live Gaming"
            siteLogoUrl = "/icons/icon-192.png"
            siteFaviconUrl = "/icons/icon-192.png"
            copyright = "© 2026 RoyalWin India"
            pwaAppName = "RoyalWin"
            pwaShortName = "RoyalWin"
            pwaThemeColor = "#059669"
            pwaBgColor = "#f4f7f5"
            pwaIcon192Url = "/icons/icon-192.png"
            pwaIcon512Url = "/icons/icon-512.png"
        }
        currency = @{
            code = "INR"
            symbol = "₹"
            decimals = 2
            position = "PREFIX"
            quickRechargeAmounts = @(100, 500, 1000, 3000)
            quickBetAmounts = @(10, 50, 100, 500)
        }
        theme = @{
            preset = "emerald-light"
            tokens = @{
                primaryColor = "#059669"
                accentColor = "#10b981"
                cardRadius = 16
            }
        }
        features = @{
            enableLottery = $true
            enableThirdGames = $true
            enableSafe = $false
            enableMall = $false
            enableChampionship = $true
            enableAgentApply = $true
            enablePwaBanner = $true
            enableLiveChat = $true
            registerMode = "ALL"
            requireInviteCode = $true
            enabledWithdrawTypes = @("UPI", "BANK_CARD")
        }
        serviceUrl = $origCfg.serviceUrl
        apkDownloadUrl = $origCfg.apkDownloadUrl
    } | ConvertTo-Json -Depth 6

    $saveWrap = Invoke-Utf8Json "PUT" "$base/admin/system/site-config" $adminHeaders ($clientB | ConvertFrom-Json)
    Assert-Check "5. PUT 保存客户B白标配置成功" (($saveWrap.Json.code -eq 0 -or $saveWrap.Json.code -eq 200) -and $saveWrap.Json.data.currency.symbol -eq "₹") ("code=$($saveWrap.Json.code) sym=$($saveWrap.Json.data.currency.symbol)")

    # 5. 验证 C 端公开配置下发
    $pubWrap = Invoke-Utf8Json "GET" "$base/h5/public/config"
    $pub = $pubWrap.Json.data
    Assert-Check "6. public/config 兼容旧字段且含新白标对象" ($pub.siteName -eq "RoyalWin India" -and $pub.currency.code -eq "INR" -and $pub.currency.symbol -eq "₹" -and $pub.theme.preset -eq "emerald-light" -and $pub.features.enableSafe -eq $false -and $pub.features.requireInviteCode -eq $true) ("site=$($pub.siteName) sym=$($pub.currency.symbol)")

    # 6. 验证动态 PWA Manifest
    $manifestWrap = Invoke-Utf8Json "GET" "$base/h5/public/manifest.webmanifest"
    $manifestCt = $manifestWrap.Headers["Content-Type"]
    $manifestJson = $manifestWrap.Json
    Assert-Check "7. manifest.webmanifest 动态响应与 Content-Type" ($manifestCt -match "manifest\+json" -and $manifestJson.name -eq "RoyalWin" -and $manifestJson.theme_color -eq "#059669") ("ct=$manifestCt name=$($manifestJson.name)")

    # 等待拦截器 500ms 短缓存刷新
    Start-Sleep -Milliseconds 700

    # 7. 验证强制邀请码注册拦截（返回 40001）
    $regErrCode = 0
    try {
        $regBody = @{ account = "wltest$(Get-Random -Maximum 99999)"; password = "Password123" } | ConvertTo-Json
        $regResp = Invoke-RestMethod -Uri "$base/h5/auth/register" -Method Post -ContentType "application/json" -Body $regBody
        $regErrCode = $regResp.code
    } catch {
        $body = $_.ErrorDetails.Message | ConvertFrom-Json
        $regErrCode = $body.code
    }
    Assert-Check "8. requireInviteCode=true 拒绝无邀请码注册 (40001)" ($regErrCode -eq 40001) ("got=$regErrCode")

    # 8. 使用提前准备的 H5 测试 JWT 验证服务端功能开关 403 拦截
    if (-not $h5Token) {
        try {
            $h5Login = Invoke-RestMethod -Uri "$base/h5/auth/login" -Method Post -ContentType "application/json" -Body (@{ account = "demo1"; password = "Password123" } | ConvertTo-Json)
            $h5Token = $h5Login.data.accessToken
        } catch {}
    }

    if ($h5Token) {
        $h5Headers = @{ Authorization = "Bearer $h5Token" }
        $safeStatus = 200
        try {
            Invoke-WebRequest -Uri "$base/h5/safe/info" -Method Get -Headers $h5Headers -UseBasicParsing | Out-Null
        } catch {
            $safeStatus = [int]$_.Exception.Response.StatusCode
        }
        Assert-Check "9. enableSafe=false 拦截 /h5/safe/info 返回 403" ($safeStatus -eq 403) ("got=$safeStatus")

        $mallStatus = 200
        try {
            Invoke-WebRequest -Uri "$base/h5/mall/products" -Method Get -Headers $h5Headers -UseBasicParsing | Out-Null
        } catch {
            $mallStatus = [int]$_.Exception.Response.StatusCode
        }
        Assert-Check "10. enableMall=false 拦截 /h5/mall/products 返回 403" ($mallStatus -eq 403) ("got=$mallStatus")
    } else {
        Write-Host "[WARN] 未能登录 demo1/player001，跳过带 token 的 403 校验（将用浏览器或带测试号再测）" -ForegroundColor Yellow
    }

    # 9. 安全拦截校验：拒绝 javascript: URL
    $badStatus = 0
    $badJson = @{ brand = @{ siteLogoUrl = "javascript:alert(1)" } } | ConvertTo-Json
    try {
        $badResp = Invoke-RestMethod -Uri "$base/admin/system/site-config" -Method Put -Headers $adminHeaders -ContentType "application/json" -Body $badJson
        $badStatus = $badResp.code
    } catch {
        $badStatus = ($_.ErrorDetails.Message | ConvertFrom-Json).code
    }
    Assert-Check "11. 非法 javascript: Logo URL 被拒绝 (40001)" ($badStatus -eq 40001) ("got=$badStatus")
} finally {
    # 还原默认配置
    $restoreBody = $origCfg | ConvertTo-Json -Depth 6
    Invoke-RestMethod -Uri "$base/admin/system/site-config" -Method Put -Headers $adminHeaders -ContentType "application/json;charset=UTF-8" -Body ([System.Text.Encoding]::UTF8.GetBytes($restoreBody)) | Out-Null
    Write-Host "[INFO] 已还原站点白标默认配置" -ForegroundColor Cyan
}

Write-Host "=== 验收统计：PASS=$passed FAIL=$failed ===" -ForegroundColor Cyan
if ($failed -gt 0) { exit 1 }
