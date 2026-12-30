# Spec 49 & 50: 白标 Phase 2 & 3 端到端接口验收脚本
# 验证多语种导入导出、i18nBundles 下发、S3 密钥脱敏保底、SSRF 拦截、C 端零泄露 storage、homeLayout 动态排序，并自动还原默认配置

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

function Invoke-Utf8Json($Method, $Uri, $Headers = @{}, $BodyObj = $null) {
    $params = @{
        Uri = $Uri
        Method = $Method
        Headers = $Headers
        UseBasicParsing = $true
    }
    if ($null -ne $BodyObj) {
        $json = $BodyObj | ConvertTo-Json -Depth 8
        $params["ContentType"] = "application/json;charset=UTF-8"
        $params["Body"] = [System.Text.Encoding]::UTF8.GetBytes($json)
    }
    $web = Invoke-WebRequest @params
    $text = [System.Text.Encoding]::UTF8.GetString($web.RawContentStream.ToArray())
    return @{ StatusCode = [int]$web.StatusCode; Text = $text; Json = ($text | ConvertFrom-Json) }
}

Write-Host "=== Spec 49 & 50 白标 Phase 2-3 端到端接口验收 ===" -ForegroundColor Cyan

$adminLogin = Invoke-Utf8Json "POST" "$base/admin/auth/login" @{} @{ username = "admin"; password = $(if ($env:ADMIN_PASS) { $env:ADMIN_PASS } else { "Admin@123" }) }
$adminToken = $adminLogin.Json.data.token
if (-not $adminToken) { $adminToken = $adminLogin.Json.data.accessToken }
$adminHeaders = @{ Authorization = "Bearer $adminToken" }
Assert-Check "1. 管理员登录成功" ([string]::IsNullOrEmpty($adminToken) -eq $false)

$origWrap = Invoke-Utf8Json "GET" "$base/admin/system/site-config" $adminHeaders
$origCfg = $origWrap.Json.data

try {
    # 2. 多语种批量导入与导出 pt-BR
    $importWrap = Invoke-Utf8Json "POST" "$base/admin/system/i18n/import" $adminHeaders @{
        locale = "pt-BR"
        moduleName = "home"
        entries = @{ "home.wlQaTag" = "Teste Brasil" }
    }
    Assert-Check "2. POST /i18n/import 导入 pt-BR 词条成功" ($importWrap.Json.code -eq 0 -and $importWrap.Json.data.imported -ge 1)

    $exportWrap = Invoke-Utf8Json "GET" "$base/admin/system/i18n/export?locale=pt-BR" $adminHeaders
    Assert-Check "3. GET /i18n/export 导出包含导入词条" ($exportWrap.Json.data."home.wlQaTag" -eq "Teste Brasil")

    # 3. 更新 locale (4语种) + storage (S3 密钥脱敏测试) + homeLayout (lottery 置顶, jackpot 隐藏)
    $updateBody = @{
        locale = @{
            defaultLang = "zh-CN"
            enabledLangs = @("zh-CN", "en-US", "pt-BR", "vi-VN")
            timezone = "America/Sao_Paulo"
            h5BaseUrl = "https://h5.demo.example.com"
        }
        storage = @{
            provider = "LOCAL"
            s3Endpoint = "https://93.184.216.34"
            s3Bucket = "demo-bucket"
            s3Region = "auto"
            s3AccessKey = "AKIA-DEMO"
            s3SecretKey = "my-ultra-secret-7788"
            cdnBaseUrl = "https://93.184.216.34"
        }
        homeLayout = @(
            @{ key = "lottery"; title = "自研极速彩票"; visible = $true; sortOrder = 1 },
            @{ key = "jackpot"; title = "实时累计奖池"; visible = $false; sortOrder = 2 },
            @{ key = "banner"; title = "轮播图"; visible = $true; sortOrder = 3 }
        )
    }
    $saveWrap = Invoke-Utf8Json "PUT" "$base/admin/system/site-config" $adminHeaders $updateBody
    Assert-Check "4. 保存 locale/storage/homeLayout 且密钥脱敏" ($saveWrap.Json.data.storage.hasSecretKey -eq $true -and $saveWrap.Json.data.storage.s3SecretKeyMasked -eq "****7788" -and $saveWrap.Json.data.homeLayout[0].key -eq "lottery")

    # 4. C 端公开接口核验：包含 i18nBundles / homeLayout，且绝对不含 storage 敏感字段
    $pubWrap = Invoke-Utf8Json "GET" "$base/h5/public/config"
    $pub = $pubWrap.Json.data
    $hasStorageProp = ($pub.PSObject.Properties.Name -contains "storage")
    Assert-Check "5. C端 public/config 不含 storage 字段（零泄露）" (-not $hasStorageProp)
    Assert-Check "6. C端 public/config 下发 pt-BR i18nBundles 与排序后 homeLayout" ($pub.i18nBundles."pt-BR"."home.wlQaTag" -eq "Teste Brasil" -and $pub.homeLayout[0].key -eq "lottery" -and $pub.homeLayout[1].visible -eq $false)

    # 5. SSRF 防护拦截测试
    $ssrfCode = 0
    try {
        $bad = @{ storage = @{ provider = "S3"; s3Endpoint = "http://169.254.169.254/latest/meta-data" } }
        $r = Invoke-Utf8Json "PUT" "$base/admin/system/site-config" $adminHeaders $bad
        $ssrfCode = $r.Json.code
    } catch {
        $ssrfCode = ($_.ErrorDetails.Message | ConvertFrom-Json).code
    }
    Assert-Check "7. S3 端点 SSRF 地址被拒绝 (40001)" ($ssrfCode -eq 40001) ("got=$ssrfCode")
} finally {
    # 还原默认配置
    $restore = @{
        locale = @{
            defaultLang = $origCfg.locale.defaultLang
            enabledLangs = $origCfg.locale.enabledLangs
            timezone = $origCfg.locale.timezone
            h5BaseUrl = $origCfg.locale.h5BaseUrl
        }
        storage = @{
            provider = "LOCAL"
            s3Endpoint = $origCfg.storage.s3Endpoint
            s3Bucket = $origCfg.storage.s3Bucket
            s3Region = $origCfg.storage.s3Region
            s3AccessKey = $origCfg.storage.s3AccessKey
            cdnBaseUrl = $origCfg.storage.cdnBaseUrl
        }
        homeLayout = $origCfg.homeLayout
    }
    Invoke-Utf8Json "PUT" "$base/admin/system/site-config" $adminHeaders $restore | Out-Null
    try {
        $i18nList = Invoke-Utf8Json "GET" "$base/admin/system/i18n?keyword=home.wlQaTag&page=1&size=10" $adminHeaders
        foreach ($row in $i18nList.Json.data.records) {
            if ($row.msgKey -eq "home.wlQaTag") {
                Invoke-Utf8Json "DELETE" "$base/admin/system/i18n/$($row.id)" $adminHeaders | Out-Null
            }
        }
    } catch {}
    Write-Host "[INFO] 已还原 Phase 2-3 默认配置并清理测试词条" -ForegroundColor Cyan
}

Write-Host "=== 验收统计：PASS=$passed FAIL=$failed ===" -ForegroundColor Cyan
if ($failed -gt 0) { exit 1 }
