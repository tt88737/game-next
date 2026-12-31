# 一键生成白标客户独立部署包（方案 A：一客一库物理隔离）
param(
    [Parameter(Mandatory = $true)][string]$SiteCode,
    [Parameter(Mandatory = $true)][string]$SiteName,
    [string]$H5Domain = "h5.example.com",
    [string]$AdminDomain = "admin.example.com",
    [string]$CurrencyCode = "INR",
    [string]$CurrencySymbol = "₹",
    [int]$CurrencyDecimals = 2,
    [string]$CurrencyPosition = "PREFIX",
    [string]$ThemePreset = "emerald-light",
    [string]$DefaultLang = "en-US",
    [string]$EnabledLangs = "en-US,hi-IN,zh-CN",
    [string]$Timezone = "Asia/Kolkata",
    [int]$BackendPort = 8820,
    [int]$AdminPort = 3345,
    [int]$H5Port = 5185
)

$ErrorActionPreference = "Stop"

if ($SiteCode -notmatch "^[a-z0-9][a-z0-9-]{1,30}$") {
    throw "SiteCode 仅支持小写字母、数字和中划线（2~31位），例如 client-in"
}
if ($H5Domain -notmatch "^[a-zA-Z0-9.-]+$" -or $AdminDomain -notmatch "^[a-zA-Z0-9.-]+$") {
    throw "域名格式非法，仅支持字母、数字、点和连字符"
}
if ($CurrencyCode -notmatch "^[A-Z0-9_]{1,10}$") { throw "CurrencyCode 格式非法" }
if ($CurrencyDecimals -lt 0 -or $CurrencyDecimals -gt 4) { throw "CurrencyDecimals 仅支持 0~4" }
if ($CurrencyPosition -notin @("PREFIX", "SUFFIX")) { throw "CurrencyPosition 仅支持 PREFIX 或 SUFFIX" }
if ($ThemePreset -notin @("black-gold", "emerald-light", "royal-blue", "crimson-vip")) { throw "ThemePreset 非法" }
if ($DefaultLang -notmatch "^[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})?$") { throw "DefaultLang 格式非法" }
if ($EnabledLangs -notmatch "^[a-zA-Z0-9,-]+$") { throw "EnabledLangs 格式非法" }
if ($Timezone -notmatch "^[A-Za-z0-9_/+-]+$") { throw "Timezone 格式非法" }
if ($BackendPort -lt 1 -or $BackendPort -gt 65535) { throw "BackendPort 须为 1~65535" }
if ($AdminPort -lt 1 -or $AdminPort -gt 65535) { throw "AdminPort 须为 1~65535" }
if ($H5Port -lt 1 -or $H5Port -gt 65535) { throw "H5Port 须为 1~65535" }

function Escape-SqlString([string]$val) {
    if ($null -eq $val) { return "" }
    $clean = $val -replace "[\r\n\0]", ""
    return $clean.Replace("\", "\\").Replace("'", "''")
}

function New-RandomSecret([int]$Len = 32) {
    $chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    $bytes = New-Object byte[] $Len
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
    } finally {
        $rng.Dispose()
    }
    -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })
}

$repoRoot = Split-Path -Parent $PSScriptRoot
$outDir = Join-Path $repoRoot "sites\$SiteCode"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$dbName = "gn_" + ($SiteCode -replace "-", "_")
$dbRootPwd = New-RandomSecret 24
$dbPwd = New-RandomSecret 24
$redisPwd = New-RandomSecret 24
$jwtSecret = New-RandomSecret 48
$kycHashPepper = New-RandomSecret 48

$envContent = @"
SITE_CODE=$SiteCode
DB_NAME=$dbName
DB_USERNAME=gn_user
DB_ROOT_PASSWORD=$dbRootPwd
DB_PASSWORD=$dbPwd
REDIS_PASSWORD=$redisPwd
JWT_SECRET=$jwtSecret
JWT_EXPIRATION_SECONDS=86400
CORS_ALLOWED_ORIGINS=https://$H5Domain,https://$AdminDomain
ALLOW_EMPTY_CALLBACK_SECRET=false
KYC_HASH_PEPPER=$kycHashPepper
BACKEND_PORT=$BackendPort
ADMIN_PORT=$AdminPort
H5_PORT=$H5Port
TZ=$Timezone
"@

$safeName = Escape-SqlString $SiteName
$safeSymbol = Escape-SqlString $CurrencySymbol
$sqlContent = @"
-- 白标新站初始化品牌种子 SQL：$SiteCode ($safeName)
-- 请在后端首次启动并完成 Flyway 数据库迁移后执行
UPDATE sys_config SET config_value = '$safeName' WHERE config_key = 'site_name';
UPDATE sys_config SET config_value = '$safeName' WHERE config_key = 'pwa_app_name';
UPDATE sys_config SET config_value = '$CurrencyCode' WHERE config_key = 'site_currency_code';
UPDATE sys_config SET config_value = '$safeSymbol' WHERE config_key = 'site_currency_symbol';
UPDATE sys_config SET config_value = '$CurrencyDecimals' WHERE config_key = 'site_currency_decimals';
UPDATE sys_config SET config_value = '$CurrencyPosition' WHERE config_key = 'site_currency_position';
UPDATE sys_config SET config_value = '$ThemePreset' WHERE config_key = 'site_theme_preset';
UPDATE sys_config SET config_value = '$DefaultLang' WHERE config_key = 'site_default_lang';
UPDATE sys_config SET config_value = '$EnabledLangs' WHERE config_key = 'site_enabled_langs';
UPDATE sys_config SET config_value = '$Timezone' WHERE config_key = 'site_timezone';
UPDATE sys_config SET config_value = 'https://$H5Domain' WHERE config_key = 'site_h5_base_url';
"@

$nginxContent = @"
# 宿主机 Nginx 反向代理配置模板：$SiteCode
server {
    listen 80;
    server_name $H5Domain;
    client_max_body_size 10m;
    location / {
        proxy_pass http://127.0.0.1:$H5Port;
        proxy_set_header Host `$host;
        proxy_set_header X-Real-IP `$remote_addr;
        proxy_set_header X-Forwarded-For `$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto `$scheme;
    }
}

server {
    listen 80;
    server_name $AdminDomain;
    client_max_body_size 10m;
    location / {
        proxy_pass http://127.0.0.1:$AdminPort;
        proxy_set_header Host `$host;
        proxy_set_header X-Real-IP `$remote_addr;
        proxy_set_header X-Forwarded-For `$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto `$scheme;
    }
}
"@

$readmeContent = @"
=== 白标客户 $SiteCode ($SiteName) 开站步骤 ===
1. 启动独立容器栈（与同机其他客户完全隔离）：
   docker compose -p $SiteCode --env-file sites/$SiteCode/.env up -d --build
2. 等待 backend 健康检查 UP 并完成 Flyway V1~V48 迁移后，导入初始化品牌 SQL（请交互输入 DB_ROOT_PASSWORD）：
   docker exec -i $SiteCode-mysql mysql -u root -p $dbName < sites/$SiteCode/init-brand.sql
3. 将 sites/$SiteCode/nginx-site.conf 复制至宿主机 /etc/nginx/conf.d/$SiteCode.conf 并配置 SSL 证书。
4. 登录管理端 https://$AdminDomain -> 系统管理 -> 站点配置中心，完成 Logo 上传、支付通道、三方厂商与管理员 2FA 开启。
"@

$utf8NoBom = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText((Join-Path $outDir ".env"), $envContent, $utf8NoBom)
[System.IO.File]::WriteAllText((Join-Path $outDir "init-brand.sql"), $sqlContent, $utf8NoBom)
[System.IO.File]::WriteAllText((Join-Path $outDir "nginx-site.conf"), $nginxContent, $utf8NoBom)
[System.IO.File]::WriteAllText((Join-Path $outDir "README.txt"), $readmeContent, $utf8NoBom)

Write-Host "[OK] 已生成白标客户部署包：$outDir" -ForegroundColor Green
Write-Host "     包含文件：.env, init-brand.sql, nginx-site.conf, README.txt" -ForegroundColor Cyan
