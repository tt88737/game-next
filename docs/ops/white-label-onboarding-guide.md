# 白标多客户 5 分钟一键开站运维指南

本平台采用 **方案 A（统一代码基线 + 一客一库独立容器栈 + 全后台白标配置化）**，确保不同客户的资金、会员、三方回调与域名 **物理隔离**。

## 1. 一键生成客户部署包

### Windows (PowerShell)
```powershell
powershell -ExecutionPolicy Bypass -File scripts/create-client-site.ps1 `
  -SiteCode "client-in" `
  -SiteName "RoyalWin India" `
  -H5Domain "h5.royalwin.example.com" `
  -AdminDomain "adm.royalwin.example.com" `
  -CurrencyCode "INR" -CurrencySymbol "₹" `
  -ThemePreset "emerald-light" `
  -DefaultLang "en-US" -EnabledLangs "en-US,hi-IN,zh-CN" `
  -Timezone "Asia/Kolkata" `
  -BackendPort 8820 -AdminPort 3345 -H5Port 5185
```

### Linux / macOS
```bash
./scripts/create-client-site.sh \
  --site client-br --name "BrasilWin" \
  --h5 h5.brasilwin.example.com --admin adm.brasilwin.example.com \
  --currency BRL --symbol "R$" --theme royal-blue \
  --lang pt-BR --langs "pt-BR,en-US,zh-CN" --tz America/Sao_Paulo
```

脚本会在 `sites/<siteCode>/` 下自动生成（已被 `.gitignore` 排除，严禁提交 Git）：
- `.env`（含强随机数据库/Redis 密码、48 位随机 `JWT_SECRET`、`ALLOW_EMPTY_CALLBACK_SECRET=false` 与 48 位随机 `KYC_HASH_PEPPER`）
- `init-brand.sql`（品牌/币种/皮肤/语言/时区初始化 SQL）
- `nginx-site.conf`（宿主机反向代理配置模板）
- `README.txt`（操作步骤）

## 2. 启动独立容器栈

```bash
docker compose -p client-in --env-file sites/client-in/.env up -d --build
```

后端健康检查为 `UP` 且 Flyway 完成 `V1~V48` 迁移后，导入 `init-brand.sql`（脚本已自动生成 48 位强随机 `KYC_HASH_PEPPER`，上线前请核对 `.env` 中该值非空）：

```bash
docker exec -i client-in-mysql mysql -u root -p"<DB_ROOT_PASSWORD>" gn_client_in < sites/client-in/init-brand.sql
```

## 3. 后台「站点配置中心」收口初始化

登录管理端 -> **系统管理 -> 站点配置中心**：
1. 核对顶部「新站开站自检清单」6 项进度；
2. 上传客户专属 **Logo / Favicon / PWA 192 & 512 图标**；
3. 按需切换 **S3 兼容云存储（Cloudflare R2 / AWS S3 / 阿里云 OSS）** 并填写 CDN 域名；
4. 在 **全球币种与筹码** Tab 设定本位币、**USDT 参考汇率**（支持 6 位小数）及启用提现通道（`BANK_CARD` / `UPI` / `PIX` / `GCASH` / `PAYMAYA` / `USDT_TRC20`）；
5. 在 **地区语言与云存储** Tab 启用目标语种（当前开放 **5 语种**：`zh-CN`、`en-US`、`pt-BR`、`vi-VN`、`hi-IN`）并核对站点时区 `site_timezone`；
6. 在 **首页楼层编排** Tab 拖拽/上下移动 8 个首页楼层并设置显隐；
7. 在 **安全与合规开关** Tab 按客户地区需要开启：`adminRequire2faHighRisk`、`requireAgeTerms`（18+ 与协议勾选）、`enableCookieBanner`、`enableResponsibleGaming`、`requireKycForWithdraw`；
8. 在 **动态多语言词条** 与 **动态法律协议**（`/ops/legal-docs`）页面完成客户市场文案与协议版本确认；
9. 开启 **后台管理员谷歌二步登录 (2FA)**（并参考 [release-runbook.md](release-runbook.md) 完成上线前清洗与备份）。

## 4. 白标 Android APK 参数化打包

```bash
# 先执行干跑校验
node scripts/build-client-apk.mjs --site-name "RoyalWin" --app-id "com.royalwin.app" --api-base-url "https://api.royalwin.example.com" --dry-run

# 正式构建并同步 Capacitor Android 工程
node scripts/build-client-apk.mjs --site-name "RoyalWin" --app-id "com.royalwin.app" --api-base-url "https://api.royalwin.example.com"
```
