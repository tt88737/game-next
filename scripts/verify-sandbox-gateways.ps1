param(
    [string]$BaseUrl = "http://127.0.0.1:8810",
    [string]$SandboxUrl = "http://127.0.0.1:18999",
    [string]$AdminUser = "admin",
    [string]$AdminPass = "Admin@123"
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$script:Passed = 0
$script:Failed = 0
$script:Results = @()

function Record-Step {
    param([string]$Name, [bool]$Ok, [string]$Detail)
    if ($Ok) {
        $script:Passed++
        Write-Host "[PASS] $Name — $Detail" -ForegroundColor Green
    } else {
        $script:Failed++
        Write-Host "[FAIL] $Name — $Detail" -ForegroundColor Red
    }
    $script:Results += [PSCustomObject]@{ Step = $Name; Status = $(if ($Ok) { "PASS" } else { "FAIL" }); Detail = $Detail }
}

function Invoke-ApiJson {
    param(
        [string]$FullUrl = "",
        [string]$Method = "GET",
        [string]$Path = "",
        [string]$Token = "",
        $Body = $null
    )
    $url = if ($FullUrl) { $FullUrl } else { $BaseUrl.TrimEnd("/") + $Path }
    $headers = @{ "Accept" = "*/*" }
    if ($Token) { $headers["Authorization"] = "Bearer $Token" }
    $params = @{
        Uri             = $url
        Method          = $Method
        Headers         = $headers
        UseBasicParsing = $true
        TimeoutSec      = 25
    }
    if ($null -ne $Body) {
        $json = if ($Body -is [string]) { $Body } else { $Body | ConvertTo-Json -Depth 10 -Compress }
        $params["Body"] = [System.Text.Encoding]::UTF8.GetBytes($json)
        $params["ContentType"] = "application/json; charset=utf-8"
    }
    try {
        $resp = Invoke-WebRequest @params
        $raw = [System.Text.Encoding]::UTF8.GetString($resp.RawContentStream.ToArray())
        $parsed = $null
        try { if ($raw) { $parsed = $raw | ConvertFrom-Json } } catch {}
        return [PSCustomObject]@{ HttpStatus = [int]$resp.StatusCode; Json = $parsed; Raw = $raw }
    } catch {
        $exResp = $_.Exception.Response
        if ($null -ne $exResp) {
            $status = [int]$exResp.StatusCode
            $reader = New-Object System.IO.StreamReader($exResp.GetResponseStream(), [System.Text.Encoding]::UTF8)
            $raw = $reader.ReadToEnd()
            $reader.Close()
            $parsed = $null
            try { if ($raw) { $parsed = $raw | ConvertFrom-Json } } catch {}
            return [PSCustomObject]@{ HttpStatus = $status; Json = $parsed; Raw = $raw }
        }
        throw
    }
}

function Get-Md5HexLower {
    param([string]$Text)
    $md5 = [System.Security.Cryptography.MD5]::Create()
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($Text)
    $hash = $md5.ComputeHash($bytes)
    $md5.Dispose()
    return ([System.BitConverter]::ToString($hash) -replace "-", "").ToLowerInvariant()
}

function Get-Items {
    param($Data)
    if ($null -eq $Data) { return @() }
    if ($Data -is [System.Array]) { return $Data }
    if ($null -ne $Data.records) { return @($Data.records) }
    if ($null -ne $Data.list) { return @($Data.list) }
    return @()
}

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$mockScript = Join-Path $scriptDir "sandbox-gateway-mock.mjs"
$paySecret = "sandbox_pay_secret_2026"
$jiliAgentId = "JILI_SANDBOX_AG"
$jiliAgentKey = "jili_sandbox_key_2026"
$bukaApiKey = "buka_sandbox_key"
$bukaApiSecret = "buka_sandbox_secret"
$aliyunAk = "aliyun_sandbox_ak"
$aliyunSk = "aliyun_sandbox_secret"
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$sbAccount = "sb_user_$ts"
$sbWagerId = "900$ts"

Write-Host "=================================================================" -ForegroundColor Cyan
Write-Host " game-next 本地仿真沙箱网关实网联调 (4 大协议全真 HTTP 验签)" -ForegroundColor Cyan
Write-Host " Backend=$BaseUrl | Sandbox=$SandboxUrl" -ForegroundColor Cyan
Write-Host "=================================================================" -ForegroundColor Cyan

# 启动仿真沙箱网关进程
$mockProc = Start-Process -FilePath "node" -ArgumentList @($mockScript) -PassThru -WindowStyle Hidden
$origJili = $null
$origSmsChannels = @()
$origEmailChannels = @()
$sandboxPayChId = $null
$sandboxSmsChId = $null
$sandboxEmailChId = $null
$sbUserId = $null
$admToken = ""

try {
    # 等待沙箱就绪
    $ready = $false
    for ($i = 0; $i -lt 20; $i++) {
        try {
            $ping = Invoke-ApiJson -FullUrl "$SandboxUrl/sandbox/stats" -Method "GET"
            if ($ping.HttpStatus -eq 200) { $ready = $true; break }
        } catch {}
        Start-Sleep -Milliseconds 300
    }
    Record-Step "0.1 仿真沙箱网关启动就绪" $ready "url=$SandboxUrl, pid=$($mockProc.Id)"
    if (-not $ready) { throw "仿真沙箱网关启动失败" }

    # 管理员登录
    $login = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/auth/login" -Body @{ username = $AdminUser; password = $AdminPass }
    $admToken = $login.Json.data.token
    if (-not $admToken) { $admToken = $login.Json.data.accessToken }
    Record-Step "0.2 管理员登录获取 JWT" ([bool]$admToken) "code=$($login.Json.code)"

    # 注册沙箱 H5 测试会员
    $reg = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/auth/register" -Body @{
        account = $sbAccount; password = "SbPass@123"; nickname = "沙箱实测员"; channelCode = "default"
    }
    $sbToken = $reg.Json.data.token
    $sbUserId = $reg.Json.data.userId
    Record-Step "0.3 注册沙箱 H5 会员" ([bool]$sbToken) "userId=$sbUserId, account=$sbAccount"

    # 配置沙箱期望的 JILI 账号与注单号并清零计数
    $sbCfg = Invoke-ApiJson -FullUrl "$SandboxUrl/sandbox/config" -Method "POST" -Body @{
        jiliTestAccount = "sb$sbUserId"
        jiliWagerId     = $sbWagerId
        paySecret       = $paySecret
        jiliAgentId     = $jiliAgentId
        jiliAgentKey    = $jiliAgentKey
        bukaApiKey      = $bukaApiKey
        bukaApiSecret   = $bukaApiSecret
        aliyunSecret    = $aliyunSk
        resetStats      = $true
    }
    Record-Step "0.4 同步沙箱测试参数与清零统计" ($sbCfg.HttpStatus -eq 200) "jiliAccount=sb$sbUserId, wagerId=$sbWagerId"

    # ==================== 链路 A: AG_PAY 支付网关 ====================
    $payChList = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/finance/channels" -Token $admToken
    $existingAg = @(Get-Items $payChList.Json.data) | Where-Object { $_.channelCode -eq "SANDBOX_AG_PAY" } | Select-Object -First 1
    $payBody = @{
        channelCode       = "SANDBOX_AG_PAY"
        channelName       = "AG_PAY 本地仿真沙箱"
        channelType       = "FAST"
        bizScene          = "BOTH"
        gatewayCode       = "LEGACY_CONFIG"
        currency          = "INR"
        merchantId        = "MCH_SANDBOX_01"
        apiBaseUrl        = "$SandboxUrl/pay/ag"
        gatewayConfigJson = (@{ profileCode = "AG_PAY"; secret = $paySecret; dryRun = $false } | ConvertTo-Json -Compress)
        notifyUrl         = "$BaseUrl/api/v1/public/finance/notify/SANDBOX_AG_PAY"
        returnUrl         = "http://localhost:5175/recharge"
        minAmount         = 10
        maxAmount         = 50000
        bonusRate         = 0
        feeRate           = 0
        fixedFee          = 0
        dailyLimit        = 0
        weight            = 10
        failThreshold     = 5
        sortOrder         = 99
        status            = 1
        remark            = "本地仿真沙箱联调临时通道"
    }
    if ($existingAg) {
        $sandboxPayChId = $existingAg.id
        $payBody["id"] = $existingAg.id
        $chSave = Invoke-ApiJson -Method "PUT" -Path "/api/v1/admin/finance/channels/$($existingAg.id)" -Token $admToken -Body $payBody
    } else {
        $chSave = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/finance/channels" -Token $admToken -Body $payBody
        $sandboxPayChId = $chSave.Json.data
    }
    Record-Step "A.1 配置 SANDBOX_AG_PAY 在线通道 (dryRun=false)" ($chSave.HttpStatus -eq 200 -and $chSave.Json.code -eq 0) "channelId=$sandboxPayChId"

    $rcCreate = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/finance/recharge" -Token $sbToken -Body @{
        amount = 200.00; channelCode = "SANDBOX_AG_PAY"; channelName = "AG_PAY 本地仿真沙箱"; remark = "沙箱实网下单"
    }
    $rcOrderNo = $rcCreate.Json.data.orderNo
    $payUrl = $rcCreate.Json.data.payUrl
    $rcOk = ($rcCreate.HttpStatus -eq 200 -and $rcCreate.Json.code -eq 0 -and $payUrl -like "$SandboxUrl/cashier/*")
    Record-Step "A.2 出站实网下单 + 沙箱 MD5_ASCII 验签" $rcOk "orderNo=$rcOrderNo, payUrl=$payUrl, err=$($rcCreate.Json.message)"

    # 伪造签名回调测试（必须被拒绝且不加钱）
    $badNotify = @{
        notifyId = "N_BAD_$ts"; orderNo = $rcOrderNo; thirdPartyOrderNo = "AG_EXT_$rcOrderNo"
        amount = "200.00"; status = "SUCCESS"; sign = "deadbeef000000000000000000000000"
    }
    $badResp = Invoke-ApiJson -Method "POST" -Path "/api/v1/public/finance/notify/SANDBOX_AG_PAY" -Body $badNotify
    $wAfterBad = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet" -Token $sbToken
    $balBad = [decimal]$wAfterBad.Json.data.balance
    Record-Step "A.3 伪造签名回调被拒绝且不入账" ($badResp.Raw -eq "invalid_sign" -and $balBad -eq 0) "resp=$($badResp.Raw), balance=$balBad"

    # 合法 MD5_ASCII 签名回调
    $notifyParams = [ordered]@{
        amount            = "200.00"
        notifyId          = "N_OK_$ts"
        orderNo           = $rcOrderNo
        status            = "SUCCESS"
        thirdPartyOrderNo = "AG_EXT_$rcOrderNo"
    }
    $canonical = ($notifyParams.Keys | Sort-Object | ForEach-Object { "$_=$($notifyParams[$_])" }) -join "&"
    $goodSign = Get-Md5HexLower "$canonical&key=$paySecret"
    $goodNotify = @{
        notifyId = $notifyParams.notifyId; orderNo = $notifyParams.orderNo; thirdPartyOrderNo = $notifyParams.thirdPartyOrderNo
        amount = $notifyParams.amount; status = $notifyParams.status; sign = $goodSign
    }
    $goodResp = Invoke-ApiJson -Method "POST" -Path "/api/v1/public/finance/notify/SANDBOX_AG_PAY" -Body $goodNotify
    $wAfterGood = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet" -Token $sbToken
    $balGood = [decimal]$wAfterGood.Json.data.balance
    Record-Step "A.4 合法签名回调验签通过并自动入账" ($goodResp.Raw -eq "success" -and $balGood -ge 200) "resp=$($goodResp.Raw), balance=$balGood"

    # 重复回调幂等测试（严禁重复加钱）
    $dupResp = Invoke-ApiJson -Method "POST" -Path "/api/v1/public/finance/notify/SANDBOX_AG_PAY" -Body $goodNotify
    $wAfterDup = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet" -Token $sbToken
    $balDup = [decimal]$wAfterDup.Json.data.balance
    Record-Step "A.5 重复回调幂等防护（不重复入账）" ($balDup -eq $balGood) "resp=$($dupResp.Raw), balanceAfterDup=$balDup"

    $nLogs = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/finance/notify-logs?page=1&size=10&channelCode=SANDBOX_AG_PAY" -Token $admToken
    $nLogTotal = [int64]($nLogs.Json.data.total)
    Record-Step "A.6 支付回调审计日志落库核对" ($nLogs.Json.code -eq 0 -and $nLogTotal -ge 3) "notifyLogTotal=$nLogTotal"

    # ==================== 链路 B: JILI Transfer 实网联调 ====================
    $provResp = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/game/providers" -Token $admToken
    $origJili = @(Get-Items $provResp.Json.data) | Where-Object { $_.providerCode -eq "JILI" } | Select-Object -First 1
    if (-not $origJili) { throw "未找到 JILI 厂商配置" }

    $jiliExt = (@{ agentId = $jiliAgentId; agentKey = $jiliAgentKey; memberPrefix = "sb"; dryRun = $false } | ConvertTo-Json -Compress)
    $jiliUpdate = @{
        providerCode   = "JILI"
        providerName   = $origJili.providerName
        apiGateway     = "$SandboxUrl/game/jili"
        merchantCode   = $jiliAgentId
        feeRate        = $origJili.feeRate
        sortOrder      = $origJili.sortOrder
        status         = 1
        remark         = "本地仿真沙箱实网联调"
        walletMode     = "TRANSFER"
        appId          = $jiliAgentId
        apiSecret      = $jiliAgentKey
        callbackSecret = ""
        ipWhitelist    = ""
        currency       = "INR"
        lang           = "en"
        extConfig      = $jiliExt
    }
    $jiliSave = Invoke-ApiJson -Method "PUT" -Path "/api/v1/admin/game/providers/$($origJili.id)" -Token $admToken -Body $jiliUpdate
    Record-Step "B.1 切换 JILI 为 Transfer 实网沙箱 (dryRun=false)" ($jiliSave.Json.code -eq 0) "providerId=$($origJili.id)"

    $jiliConn = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/game/providers/JILI/test-connection" -Token $admToken -Body @{}
    $connOk = ($jiliConn.HttpStatus -eq 200 -and $jiliConn.Json.code -eq 0 -and $jiliConn.Json.data.connected -eq $true)
    Record-Step "B.2 JILI 连通性测试（KeyG UTC-4 MD5 真实签名）" $connOk "connected=$($jiliConn.Json.data.connected), msg=$($jiliConn.Json.data.message), latency=$($jiliConn.Json.data.latencyMs)ms"

    $jiliSync = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/game/providers/JILI/sync-games" -Token $admToken -Body @{}
    $syncedCnt = [int]($jiliSync.Json.data.syncedCount)
    Record-Step "B.3 JILI 游戏目录实网同步" ($jiliSync.Json.code -eq 0 -and $syncedCnt -ge 2) "synced=$syncedCnt, created=$($jiliSync.Json.data.createdCount), updated=$($jiliSync.Json.data.updatedCount)"

    $jiliPull1 = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/game/providers/JILI/pull-orders" -Token $admToken -Body @{}
    $ins1 = [int]($jiliPull1.Json.data.settledCount)
    $jiliPull2 = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/game/providers/JILI/pull-orders" -Token $admToken -Body @{}
    $ins2 = [int]($jiliPull2.Json.data.settledCount)
    $rawPull1 = $jiliPull1.Raw
    $rawPull2 = $jiliPull2.Raw
    Record-Step "B.4 JILI 游标拉单实网入库与二次幂等" ($jiliPull1.Json.code -eq 0 -and $jiliPull2.Json.code -eq 0 -and $ins1 -ge 1 -and $ins2 -eq 0) "pull1=$rawPull1 | pull2=$rawPull2"

    # ==================== 链路 C: BuKa 短信网关 (buka) ====================
    $ncList = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/system/notify-channels" -Token $admToken
    $allNc = @(Get-Items $ncList.Json.data)
    $origSmsChannels = @($allNc | Where-Object { $_.channelType -eq "SMS" -and $_.status -eq 1 })
    foreach ($ch in $origSmsChannels) {
        Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
            id = $ch.id; channelType = $ch.channelType; channelName = $ch.channelName; endpointConfig = $ch.endpointConfig; status = 0
        } | Out-Null
    }
    $bukaCfg = (@{
        provider = "buka"; endpoint = "$SandboxUrl/sms/buka/v3/sendSms"
        apiKey = $bukaApiKey; apiSecret = $bukaApiSecret; appId = "SB_APP_01"; dryRun = $false
    } | ConvertTo-Json -Compress)
    $smsSave = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
        channelType = "SMS"; channelName = "BuKa 仿真沙箱短信"; endpointConfig = $bukaCfg; status = 1
    }
    $sandboxSmsChId = $smsSave.Json.data
    $smsTest = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels/test" -Token $admToken -Body @{
        channelType = "SMS"; target = "919999999999"; content = "GameNext Sandbox OTP: 123456"
    }
    Record-Step "C.1 BuKa 短信实网发送 + MD5 请求头验签" ($smsTest.Json.code -eq 0 -and $smsTest.Json.data.sendStatus -eq "SUCCESS") "status=$($smsTest.Json.data.sendStatus), msgId=$($smsTest.Json.data.providerMsgId), err=$($smsTest.Json.data.errorMsg)"

    # ==================== 链路 D: 阿里云邮件 API (aliyun_dm) ====================
    $origEmailChannels = @($allNc | Where-Object { $_.channelType -eq "EMAIL" -and $_.status -eq 1 })
    foreach ($ch in $origEmailChannels) {
        Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
            id = $ch.id; channelType = $ch.channelType; channelName = $ch.channelName; endpointConfig = $ch.endpointConfig; status = 0
        } | Out-Null
    }
    $dmCfg = (@{
        provider = "aliyun_dm"; endpoint = "$SandboxUrl/email/aliyun-dm"
        accessKeyId = $aliyunAk; accessKeySecret = $aliyunSk; accountName = "noreply@sandbox.gamenext.test"
        subject = "GameNext 沙箱验签测试"; dryRun = $false
    } | ConvertTo-Json -Compress)
    $dmSave = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
        channelType = "EMAIL"; channelName = "阿里云DM 仿真沙箱邮件"; endpointConfig = $dmCfg; status = 1
    }
    $sandboxEmailChId = $dmSave.Json.data
    $dmTest = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels/test" -Token $admToken -Body @{
        channelType = "EMAIL"; target = "qa@sandbox.gamenext.test"; content = "<p>GameNext Aliyun DirectMail Sandbox OK</p>"
    }
    Record-Step "D.1 阿里云 DirectMail 实网发送 + HMAC-SHA1 验签" ($dmTest.Json.code -eq 0 -and $dmTest.Json.data.sendStatus -eq "SUCCESS") "status=$($dmTest.Json.data.sendStatus), msgId=$($dmTest.Json.data.providerMsgId), err=$($dmTest.Json.data.errorMsg)"

    # ==================== 沙箱服务端签名零错误核验 ====================
    $finalStats = Invoke-ApiJson -FullUrl "$SandboxUrl/sandbox/stats" -Method "GET"
    $st = $finalStats.Json.stats
    $sigErrors = [int]$st.payIn.sigFail + [int]$st.payOut.sigFail + [int]$st.jili.sigFail + [int]$st.bukaSms.sigFail + [int]$st.aliyunDm.sigFail
    $allHit = ($st.payIn.verified -ge 1 -and $st.jili.verified -ge 2 -and $st.bukaSms.verified -ge 1 -and $st.aliyunDm.verified -ge 1)
    Record-Step "E.1 沙箱服务端实网命中与零验签失败核对" ($allHit -and $sigErrors -eq 0) ("payIn={0} jili={1} buka={2} aliyunDm={3} sigFail={4}" -f $st.payIn.verified, $st.jili.verified, $st.bukaSms.verified, $st.aliyunDm.verified, $sigErrors)
    if ($st.lastErrors -and $st.lastErrors.Count -gt 0) {
        Write-Host ("    [SANDBOX ERRORS] " + ($st.lastErrors | ConvertTo-Json -Compress)) -ForegroundColor Yellow
    }
} finally {
    # 环境还原：恢复 JILI 原配置、停用临时沙箱通道、恢复原短信/邮件通道、标记测试账号、关闭沙箱进程
    if ($admToken) {
        if ($origJili) {
            Invoke-ApiJson -Method "PUT" -Path "/api/v1/admin/game/providers/$($origJili.id)" -Token $admToken -Body @{
                providerCode = $origJili.providerCode; providerName = $origJili.providerName
                apiGateway = ""; merchantCode = ""; feeRate = $origJili.feeRate; sortOrder = $origJili.sortOrder
                status = $origJili.status; remark = $origJili.remark; walletMode = $origJili.walletMode
                appId = ""; apiSecret = ""; callbackSecret = ""; ipWhitelist = ""; currency = $origJili.currency; lang = $origJili.lang; extConfig = "{}"
            } | Out-Null
        }
        if ($sandboxPayChId) {
            Invoke-ApiJson -Method "PUT" -Path "/api/v1/admin/finance/channels/$sandboxPayChId" -Token $admToken -Body @{
                id = $sandboxPayChId; channelCode = "SANDBOX_AG_PAY"; channelName = "AG_PAY 本地仿真沙箱"
                channelType = "FAST"; bizScene = "BOTH"; gatewayCode = "LEGACY_CONFIG"; currency = "INR"
                merchantId = "MCH_SANDBOX_01"; apiBaseUrl = "$SandboxUrl/pay/ag"
                gatewayConfigJson = (@{ profileCode = "AG_PAY"; secret = $paySecret; dryRun = $false } | ConvertTo-Json -Compress)
                minAmount = 10; maxAmount = 50000; bonusRate = 0; feeRate = 0; fixedFee = 0; dailyLimit = 0
                weight = 10; failThreshold = 5; sortOrder = 99; status = 0; remark = "沙箱联调完毕已停用"
            } | Out-Null
        }
        if ($sandboxSmsChId) {
            Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
                id = $sandboxSmsChId; channelType = "SMS"; channelName = "BuKa 仿真沙箱短信（已停用）"
                endpointConfig = '{"provider":"buka","dryRun":true}'; status = 0
            } | Out-Null
        }
        foreach ($ch in $origSmsChannels) {
            Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
                id = $ch.id; channelType = $ch.channelType; channelName = $ch.channelName; endpointConfig = $ch.endpointConfig; status = 1
            } | Out-Null
        }
        if ($sandboxEmailChId) {
            Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
                id = $sandboxEmailChId; channelType = "EMAIL"; channelName = "阿里云DM 仿真沙箱邮件（已停用）"
                endpointConfig = '{"provider":"aliyun_dm","dryRun":true}'; status = 0
            } | Out-Null
        }
        foreach ($ch in $origEmailChannels) {
            Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/system/notify-channels" -Token $admToken -Body @{
                id = $ch.id; channelType = $ch.channelType; channelName = $ch.channelName; endpointConfig = $ch.endpointConfig; status = 1
            } | Out-Null
        }
        if ($sbUserId) {
            Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/member/users/$sbUserId/test-flag" -Token $admToken -Body @{ isTest = 1 } | Out-Null
        }
        # 停用本次沙箱同步的演示游戏（避免 C 端大厅外露 Sandbox* 名称）
        $catResp = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/game/third/catalog" -Token $admToken
        $sbGames = @(Get-Items $catResp.Json.data) | Where-Object { $_.gameCode -in @("JILI_9901", "JILI_9902") }
        foreach ($g in $sbGames) {
            Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/game/third/catalog/$($g.id)/status" -Token $admToken -Body @{ status = 0 } | Out-Null
        }
    }
    if ($mockProc -and -not $mockProc.HasExited) {
        Stop-Process -Id $mockProc.Id -Force -ErrorAction SilentlyContinue
    }
}

Write-Host "`n=================================================================" -ForegroundColor Cyan
Write-Host (" 沙箱联调汇总: PASS={0} | FAIL={1} | TOTAL={2}" -f $script:Passed, $script:Failed, ($script:Passed + $script:Failed)) -ForegroundColor $(if ($script:Failed -eq 0) { "Green" } else { "Red" })
Write-Host "=================================================================" -ForegroundColor Cyan

if ($script:Failed -gt 0) { exit 1 }
exit 0
