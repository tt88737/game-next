param(
    [string]$BaseUrl = "http://127.0.0.1:8810",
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
        [string]$Method = "GET",
        [string]$Path,
        [string]$Token = "",
        $Body = $null
    )
    $url = $BaseUrl.TrimEnd("/") + $Path
    $headers = @{ "Accept" = "application/json" }
    if ($Token) {
        $headers["Authorization"] = "Bearer $Token"
    }
    $params = @{
        Uri             = $url
        Method          = $Method
        Headers         = $headers
        UseBasicParsing = $true
        TimeoutSec      = 20
    }
    if ($null -ne $Body) {
        $json = $Body | ConvertTo-Json -Depth 10 -Compress
        $params["Body"] = [System.Text.Encoding]::UTF8.GetBytes($json)
        $params["ContentType"] = "application/json; charset=utf-8"
    }
    try {
        $resp = Invoke-WebRequest @params
        $raw = [System.Text.Encoding]::UTF8.GetString($resp.RawContentStream.ToArray())
        $parsed = $null
        if ($raw) { $parsed = $raw | ConvertFrom-Json }
        return [PSCustomObject]@{ HttpStatus = [int]$resp.StatusCode; Json = $parsed; Raw = $raw }
    } catch {
        $exResp = $_.Exception.Response
        if ($null -ne $exResp) {
            $status = [int]$exResp.StatusCode
            $stream = $exResp.GetResponseStream()
            $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
            $raw = $reader.ReadToEnd()
            $reader.Close()
            $parsed = $null
            try { if ($raw) { $parsed = $raw | ConvertFrom-Json } } catch {}
            return [PSCustomObject]@{ HttpStatus = $status; Json = $parsed; Raw = $raw }
        }
        throw
    }
}

function Get-Items {
    param($Data)
    if ($null -eq $Data) { return @() }
    if ($Data -is [System.Array]) { return $Data }
    if ($null -ne $Data.records) { return @($Data.records) }
    if ($null -ne $Data.list) { return @($Data.list) }
    return @()
}

$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$agentAccount = "e2e_ag_$ts"
$playerAccount = "e2e_pl_$ts"
$userPass = "E2ePass@123"
$periodKey = (Get-Date).ToUniversalTime().ToString("yyyy-MM")

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host " game-next 全链路端到端业务闭环验收 (BaseUrl=$BaseUrl)" -ForegroundColor Cyan
Write-Host " Agent=$agentAccount | Player=$playerAccount | Period=$periodKey" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

# ==================== 1. 安全门禁 ====================
$h = Invoke-ApiJson -Method "GET" -Path "/api/v1/health"
Record-Step "1.1 健康检查 UP" ($h.HttpStatus -eq 200 -and $h.Json.code -eq 0 -and $h.Json.data.status -eq "UP") "status=$($h.Json.data.status)"

$uAdmin = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/member/page"
Record-Step "1.2 未登录拦截 B 端接口 (401)" ($uAdmin.HttpStatus -eq 401) "http=$($uAdmin.HttpStatus)"

$uH5 = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet"
Record-Step "1.3 未登录拦截 C 端接口 (401)" ($uH5.HttpStatus -eq 401) "http=$($uH5.HttpStatus)"

$admLogin = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/auth/login" -Body @{ username = $AdminUser; password = $AdminPass }
$admToken = $admLogin.Json.data.token
if (-not $admToken) { $admToken = $admLogin.Json.data.accessToken }
Record-Step "1.4 管理员登录获取 JWT" ($admLogin.HttpStatus -eq 200 -and $admLogin.Json.code -eq 0 -and [bool]$admToken) "code=$($admLogin.Json.code)"
if (-not $admToken) { throw "管理员登录失败，终止后续流程: $($admLogin.Raw)" }

# ==================== 2. 落地页与裂变注册 ====================
$lpBefore = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/public/landing/store-main"
$pvBefore = [int64]($lpBefore.Json.data.pvCount)
$clickBefore = [int64]($lpBefore.Json.data.clickCount)
Record-Step "2.1 公开落地页访问与 PV 统计" ($lpBefore.HttpStatus -eq 200 -and $lpBefore.Json.code -eq 0 -and $lpBefore.Json.data.pageCode -eq "store-main") "pv=$pvBefore, click=$clickBefore"

$lpClick = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/public/landing/store-main/click" -Body @{}
$lpAfter = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/public/landing/store-main"
$clickAfter = [int64]($lpAfter.Json.data.clickCount)
Record-Step "2.2 公开落地页点击埋点递增" ($lpClick.HttpStatus -eq 200 -and $lpClick.Json.code -eq 0 -and $clickAfter -gt $clickBefore) "click $clickBefore -> $clickAfter"

$agReg = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/auth/register" -Body @{
    account = $agentAccount; password = $userPass; nickname = "E2E代理"; channelCode = "default"; deviceFp = "e2e-fp-ag-$ts"
}
$agToken = $agReg.Json.data.token
$agId = $agReg.Json.data.userId
$agInvite = $agReg.Json.data.inviteCode
Record-Step "2.3 注册上级代理 A" ($agReg.HttpStatus -eq 200 -and $agReg.Json.code -eq 0 -and [bool]$agToken -and [bool]$agInvite) "userId=$agId, inviteCode=$agInvite"

$plReg = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/auth/register" -Body @{
    account = $playerAccount; password = $userPass; nickname = "E2E玩家"; inviteCode = $agInvite; channelCode = "default"; deviceFp = "e2e-fp-pl-$ts"
}
$plToken = $plReg.Json.data.token
$plId = $plReg.Json.data.userId
Record-Step "2.4 邀请码裂变注册玩家 B" ($plReg.HttpStatus -eq 200 -and $plReg.Json.code -eq 0 -and [bool]$plToken) "userId=$plId, parentInvite=$agInvite"

# ==================== 3. 充值下单与后台审核闭环 ====================
$chs = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/channels" -Token $plToken
$chList = Get-Items $chs.Json.data
$chosenCh = $chList | Select-Object -First 1
$chCode = if ($chosenCh) { $chosenCh.channelCode } else { "MANUAL_BANK" }
$chName = if ($chosenCh) { $chosenCh.channelName } else { "银行转账" }
Record-Step "3.1 C 端拉取启用支付通道" ($chs.HttpStatus -eq 200 -and $chs.Json.code -eq 0) "channels=$($chList.Count), chosen=$chCode"

$rechargeAmt = 500.00
$rcCreate = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/finance/recharge" -Token $plToken -Body @{
    amount = $rechargeAmt; channelCode = $chCode; channelName = $chName; remark = "E2E全链路充值测试"
}
$rcOrderId = $rcCreate.Json.data.id
$rcOrderNo = $rcCreate.Json.data.orderNo
Record-Step "3.2 玩家 B 发起充值订单 (500.00)" ($rcCreate.HttpStatus -eq 200 -and $rcCreate.Json.code -eq 0 -and [bool]$rcOrderId) "orderId=$rcOrderId, orderNo=$rcOrderNo"

$rcApprove = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/finance/recharge/$rcOrderId/approve" -Token $admToken -Body @{ remark = "E2E审核通过" }
$wAfterRc = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet" -Token $plToken
$balAfterRc = [decimal]$wAfterRc.Json.data.balance
Record-Step "3.3 B 端审核充值通过并入账" ($rcApprove.HttpStatus -eq 200 -and $rcApprove.Json.code -eq 0 -and $balAfterRc -ge [decimal]$rechargeAmt) "balance=$balAfterRc"

$ledgers = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/ledger/page?page=1&size=10" -Token $plToken
$ledgerItems = @(Get-Items $ledgers.Json.data)
$ledgerTotal = [int64]($ledgers.Json.data.total)
Record-Step "3.4 充值账变流水核对" ($ledgers.HttpStatus -eq 200 -and $ledgers.Json.code -eq 0 -and ($ledgerItems.Count -ge 1 -or $ledgerTotal -ge 1)) "ledgerCount=$($ledgerItems.Count), total=$ledgerTotal"

# ==================== 4. 彩票下注与代理直属穿透 ====================
$meta = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/game/lottery/meta?gameKind=WIN_GO" -Token $plToken
$roomCode = "101"
if ($meta.Json.data.rooms -and $meta.Json.data.rooms.Count -gt 0) {
    $roomCode = $meta.Json.data.rooms[0].roomCode
}
$playCode = "COLOR"
$betContent = "GREEN"
if ($meta.Json.data.plays -and $meta.Json.data.plays.Count -gt 0) {
    $play = $meta.Json.data.plays | Where-Object { $_.playCode -eq "COLOR" } | Select-Object -First 1
    if (-not $play) { $play = $meta.Json.data.plays[0] }
    $playCode = $play.playCode
    if ($play.playOption) { $betContent = $play.playOption }
}
# 若当前期已封盘，最多重试等待 3 次（每次 5s）
$currIssue = $null
for ($i = 0; $i -lt 4; $i++) {
    $c = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/game/lottery/current?roomCode=$roomCode" -Token $plToken
    if ($c.Json.code -eq 0 -and -not $c.Json.data.closed -and $c.Json.data.countdownSeconds -gt 2) {
        $currIssue = $c.Json.data.issueNo
        break
    }
    Start-Sleep -Seconds 5
}
Record-Step "4.1 获取可下注 WinGo 期号" ([bool]$currIssue) "room=$roomCode, issueNo=$currIssue, play=$playCode/$betContent"

$betAmt = 100.00
$betResp = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/game/lottery/bet" -Token $plToken -Body @{
    roomCode = $roomCode; issueNo = $currIssue; playCode = $playCode; betContent = $betContent; betAmount = $betAmt
}
if ($betResp.Json.code -ne 0 -and $betContent -eq "GREEN_RED") {
    $betResp = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/game/lottery/bet" -Token $plToken -Body @{
        roomCode = $roomCode; issueNo = $currIssue; playCode = $playCode; betContent = "GREEN"; betAmount = $betAmt
    }
}
$wAfterBet = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet" -Token $plToken
$balAfterBet = [decimal]$wAfterBet.Json.data.balance
$expectedAfterBet = $balAfterRc - [decimal]$betAmt
Record-Step "4.2 玩家 B 下注彩票 (100.00) 并精确扣款" ($betResp.HttpStatus -eq 200 -and $betResp.Json.code -eq 0 -and $balAfterBet -eq $expectedAfterBet) "bal=$balAfterBet (expected=$expectedAfterBet), msg=$($betResp.Json.message)"

$admBets = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/game/lottery/bets?page=1&size=10&account=$playerAccount" -Token $admToken
$admBetItems = Get-Items $admBets.Json.data
$foundBet = ($admBetItems | Where-Object { $_.account -eq $playerAccount -or $_.issueNo -eq $currIssue } | Measure-Object).Count -ge 1
Record-Step "4.3 B 端注单明细核对" ($admBets.HttpStatus -eq 200 -and $admBets.Json.code -eq 0 -and $foundBet) "count=$($admBetItems.Count)"

$direct = Invoke-ApiJson -Method "GET" -Path "/api/v1/admin/growth/direct-query?account=$agentAccount" -Token $admToken
$directMembers = @()
if ($direct.Json.data.directMembers) { $directMembers = @($direct.Json.data.directMembers) }
elseif ($direct.Json.data.subordinates) { $directMembers = @($direct.Json.data.subordinates) }
$hasPlayerB = ($directMembers | Where-Object { $_.account -eq $playerAccount } | Measure-Object).Count -ge 1
$teamBetVal = [decimal]($direct.Json.data.totalValidBet)
$teamRechVal = [decimal]($direct.Json.data.totalRecharge)
Record-Step "4.4 代理 A 直属穿透与团队业绩核对" ($direct.HttpStatus -eq 200 -and $direct.Json.code -eq 0 -and $hasPlayerB -and $teamRechVal -ge [decimal]$rechargeAmt) "directCount=$($directMembers.Count), totalRecharge=$teamRechVal, totalValidBet=$teamBetVal (注：未开奖/扣抽水后实时统计)"

# ==================== 5. 保险箱与高级代理申请闭环 ====================
$safeIn = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/safe/transfer-in" -Token $plToken -Body @{ amount = 50.00 }
$safeInfo = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/safe/info" -Token $plToken
$safeBal = [decimal]$safeInfo.Json.data.balance
if ($null -eq $safeInfo.Json.data.balance) { $safeBal = [decimal]$safeInfo.Json.data.safeBalance }
$safeOut = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/safe/transfer-out" -Token $plToken -Body @{ amount = 50.00 }
$wAfterSafe = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet" -Token $plToken
$balAfterSafe = [decimal]$wAfterSafe.Json.data.balance
Record-Step "5.1 保险箱转入/转出 50.00 资金守恒" ($safeIn.Json.code -eq 0 -and $safeBal -ge 50 -and $safeOut.Json.code -eq 0 -and $balAfterSafe -eq $balAfterBet) "safeMid=$safeBal, walletRestored=$balAfterSafe"

$agApply = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/growth/agent-apply" -Token $plToken -Body @{
    contactInfo = "tg:@e2e_$ts"; promoPlan = "E2E 全链路代理申请验收测试计划"
}
$appId = $agApply.Json.data.id
Record-Step "5.2 玩家 B 提交高级代理申请" ($agApply.HttpStatus -eq 200 -and $agApply.Json.code -eq 0 -and [bool]$appId) "appId=$appId"

$appAudit = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/growth/agent-applications/$appId/audit" -Token $admToken -Body @{
    action = "APPROVE"; auditRemark = "E2E审核通过"
}
Record-Step "5.3 B 端审核通过高级代理申请" ($appAudit.HttpStatus -eq 200 -and $appAudit.Json.code -eq 0) "code=$($appAudit.Json.code)"

# ==================== 6. 提现与打码量门禁闭环 ====================
$cardCreate = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/finance/bank-cards" -Token $plToken -Body @{
    bankName = "E2E测试银行"; accountName = "测试玩家"; cardNo = "62220200$($ts.ToString().Substring($ts.ToString().Length - 8))"; accountType = "BANK"
}
$cardId = $cardCreate.Json.data
Record-Step "6.1 玩家 B 绑定提现银行卡" ($cardCreate.HttpStatus -eq 200 -and $cardCreate.Json.code -eq 0 -and [bool]$cardId) "cardId=$cardId"

$wdAmt = 100.00
$wdResp = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/finance/withdraw" -Token $plToken -Body @{
    bankCardId = [int64]$cardId; amount = $wdAmt; remark = "E2E全链路提现验收"
}
$turnoverGuarded = $false
if ($wdResp.Json.code -ne 0) {
    $turnoverGuarded = $true
    Write-Host "    [INFO] 提现触发业务风控/打码量拦截（符合预期）: $($wdResp.Json.message)" -ForegroundColor Yellow
    # 通过 B 端调整打码量后重试提现 (mode: CLEAR / SET / ADD)
    $adjTurn = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/finance/turnover/adjust" -Token $admToken -Body @{
        userId = [int64]$plId; mode = "CLEAR"; remark = "E2E验收解除打码量门槛"
    }
    Write-Host "    [INFO] 后台清零打码量: code=$($adjTurn.Json.code), msg=$($adjTurn.Json.message)" -ForegroundColor Yellow
    $wdResp = Invoke-ApiJson -Method "POST" -Path "/api/v1/h5/finance/withdraw" -Token $plToken -Body @{
        bankCardId = [int64]$cardId; amount = $wdAmt; remark = "E2E全链路提现验收"
    }
}
$wdOrderId = $wdResp.Json.data.id
$wdDetail = "orderId=$wdOrderId, turnoverGuarded=$turnoverGuarded, msg=$($wdResp.Json.message)"
Record-Step "6.2 提现下单（含打码量风控门禁校验）" ($wdResp.HttpStatus -eq 200 -and $wdResp.Json.code -eq 0 -and [bool]$wdOrderId) $wdDetail

if ($wdOrderId) {
    $wdApprove = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/finance/withdraw/$wdOrderId/approve" -Token $admToken -Body @{ remark = "E2E出款审核通过" }
    $wFinal = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/wallet" -Token $plToken
    $balFinal = [decimal]$wFinal.Json.data.balance
    $frozenFinal = [decimal]$wFinal.Json.data.frozenBalance
    # 兼容下注已实时开奖派彩的场景：核对提现单已出款且冻结余额为 0
    $wdPage = Invoke-ApiJson -Method "GET" -Path "/api/v1/h5/finance/withdraw/page?page=1&size=10" -Token $plToken
    $wdItem = @(Get-Items $wdPage.Json.data) | Where-Object { $_.id -eq $wdOrderId } | Select-Object -First 1
    $wdOk = ($wdApprove.HttpStatus -eq 200 -and $wdApprove.Json.code -eq 0 -and $frozenFinal -eq 0 -and $wdItem.status -in @("APPROVED", "SUCCESS", "PAID", 1, 2))
    Record-Step "6.3 B 端审核通过提现并核对最终状态" $wdOk "finalBalance=$balFinal, frozen=$frozenFinal, wdStatus=$($wdItem.status) (betBefore=$balAfterSafe, withdraw=$wdAmt)"
}

# ==================== 7. 全维度报表与净负盈利试算 ====================
$reportPaths = @(
    "/api/v1/admin/report/dashboard?excludeTest=false",
    "/api/v1/admin/report/daily?excludeTest=false",
    "/api/v1/admin/report/cohort?days=7",
    "/api/v1/admin/report/first-withdraw?excludeTest=false",
    "/api/v1/admin/report/withdraw-turnover?excludeTest=false",
    "/api/v1/admin/report/reward-overview?excludeTest=false",
    "/api/v1/admin/report/safe-daily?excludeTest=false",
    "/api/v1/admin/report/ltv-lifecycle?excludeTest=false",
    "/api/v1/admin/report/trial-roi?excludeTest=false",
    "/api/v1/admin/report/login-active?excludeTest=false"
)
$repFail = @()
foreach ($rp in $reportPaths) {
    $rr = Invoke-ApiJson -Method "GET" -Path $rp -Token $admToken
    if ($rr.HttpStatus -ne 200 -or $rr.Json.code -ne 0) {
        $repFail += "$rp($($rr.HttpStatus)/$($rr.Json.code))"
    }
}
Record-Step "7.1 10 项经营与财务专项报表对账接口" ($repFail.Count -eq 0) "ok=$($reportPaths.Count - $repFail.Count)/$($reportPaths.Count) $(if ($repFail) { 'fail=' + ($repFail -join ',') })"

$rebateDry = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/growth/profit-rebates/settle" -Token $admToken -Body @{
    periodKey = $periodKey; rebateRate = 0.10; dryRun = $true
}
Record-Step "7.2 代理净负盈利返佣试算 (dryRun=true)" ($rebateDry.HttpStatus -eq 200 -and $rebateDry.Json.code -eq 0) "code=$($rebateDry.Json.code)"

# ==================== 8. 标记测试账号 ====================
$f1 = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/member/users/$agId/test-flag" -Token $admToken -Body @{ isTest = 1 }
$f2 = Invoke-ApiJson -Method "POST" -Path "/api/v1/admin/member/users/$plId/test-flag" -Token $admToken -Body @{ isTest = 1 }
Record-Step "8.1 标记 E2E 账号为测试账号 (isTest=1)" ($f1.Json.code -eq 0 -and $f2.Json.code -eq 0) "agentId=$agId, playerId=$plId"

Write-Host "`n==========================================================" -ForegroundColor Cyan
Write-Host (" 汇总: PASS={0} | FAIL={1} | TOTAL={2}" -f $script:Passed, $script:Failed, ($script:Passed + $script:Failed)) -ForegroundColor $(if ($script:Failed -eq 0) { "Green" } else { "Red" })
Write-Host "==========================================================" -ForegroundColor Cyan

if ($script:Failed -gt 0) { exit 1 }
exit 0
