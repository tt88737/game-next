# game-next 生产部署与 Android APK 出包指南

## 一、Docker Compose 一键生产部署

### 1. 准备环境变量
在 `game-next/` 根目录执行（多客户白标一键开站请参阅 [white-label-onboarding-guide.md](ops/white-label-onboarding-guide.md)，发布与回滚步骤请参阅 [release-runbook.md](ops/release-runbook.md)）：
```bash
cp .env.example .env
```
编辑 `.env`，**务必替换** `DB_ROOT_PASSWORD`（Docker Compose 部署时补充）、`DB_PASSWORD`、`REDIS_PASSWORD`、`JWT_SECRET`（至少 32 位随机字符）与 **`KYC_HASH_PEPPER`**（KYC 证件号 SHA-256 加盐胡椒值，生产环境 `application-prod.yml` 强制要求配置，严禁留空或使用默认值），并按生产域名设置 `CORS_ALLOWED_ORIGINS`。

### 2. 构建并启动全部服务
```bash
docker compose up -d --build
```
启动顺序已通过 `healthcheck` 自动编排：`mysql`（默认时区已统一为 `+00:00` UTC）与 `redis` 就绪后自动启动 `backend`（自动执行 Flyway `V1~V47` 数据库迁移），随后启动 `admin-web`（默认端口 `3335`）与 `h5-web`（默认端口 `5175`）。

### 3. 生产上线前基线清洗（首次部署必做）
服务首次启动并完成 `V1~V47` Flyway 迁移后，执行生产清洗脚本停用测试口令红包（`GAMENEXT88`）、`MOCK` 支付/消息通道、`GAME_SIM` 模拟厂商、演示推广渠道以及演示 `.gamenext.example` 域名/APK 记录，并冻结 `is_test = 1` 测试账号：
```bash
docker exec -i game-next-mysql mysql -uroot -p"$DB_ROOT_PASSWORD" game_next < backend/scripts/prod-cleanup.sql
```
> 执行后请按脚本末尾提示完成：**修改 `admin` 默认密码**、**开启全局管理员 Google 2FA**、**配置 `sys_ip_whitelist` 管理端 IP 白名单**，并核对：
> - **上传目录持久化与 KYC 隐私隔离**：`docker-compose.yml` 已通过 `uploads_data` 卷挂载 `/app/uploads`，并在双端 Nginx 配置了 `/uploads/` 反向代理及 `client_max_body_size 10m`；其中 `/uploads/kyc/**` 已在服务端 `SecurityConfig` 强制 `denyAll()` 禁止匿名直访，仅通过鉴权流式接口读写（若前置 Nginx 直接静态代理 `/uploads/`，务必同步拦截 `location ^~ /uploads/kyc/ { return 403; }`！）。备份时请一并备份 `uploads_data` 卷。
> - **真实三方商户参数**：在管理后台填入真实的支付通道密钥、三方游戏商代理密钥、不卡短信（`buka`）与阿里云邮件（`aliyun_dm`）凭证后逐家做沙箱/小额实测。

### 4. 域名与 HTTPS 建议（生产前置 Nginx / Caddy）
- `docker-compose.yml` 默认将 `backend:8810` 仅绑定在宿主机 `127.0.0.1:8810`，避免绕过前置网关直接暴露；
- 生产环境建议在宿主机使用 Nginx 或 Caddy 配置 HTTPS 证书，分别反代 `admin.你的域名` -> `127.0.0.1:3335`、`h5.你的域名` -> `127.0.0.1:5175`。

### 5. MySQL 定时备份示例
```bash
docker exec game-next-mysql mysqldump -uroot -p"$DB_ROOT_PASSWORD" --single-transaction game_next | gzip > backup_$(date +%F).sql.gz
```

---

## 二、Android APK 出包方式

### 方式 A：GitHub Actions 云端一键出包（本机无需装 Android SDK）
1. 将代码推送至 GitHub 仓库；
2. 如需构建可正式分发的 Release APK，先在仓库 **Settings -> Secrets and variables -> Actions** 配置以下签名环境变量（Secrets）：
   - `ANDROID_KEYSTORE_BASE64`：`.jks` / `.keystore` 签名文件 Base64 编码内容（CI 解码写入临时 keystore 文件）；
   - `ANDROID_KEYSTORE_PASSWORD`：Keystore 密码；
   - `ANDROID_KEY_ALIAS`：签名密钥别名（Alias）；
   - `ANDROID_KEY_PASSWORD`：密钥密码；
   > 未配置上述 Secrets 时，流水线与 `build.gradle` 会安全回退默认签名/Debug 构建，不影响调试包生成。
3. 打开仓库 **Actions -> Build Android APK -> Run workflow**；
4. 填入真实后端地址 `api_base_url`（如 `https://h5.你的域名/api/v1`），选择 `debug`（可直接安装测试）或 `release`；
5. 构建完成后在页面底部 **Artifacts** 下载 `.apk` 安装包。

### 方式 B：本机 Android Studio 打包
1. 在 `h5-web/` 下配置 `.env.production`（写入 `VITE_API_BASE_URL=https://h5.你的域名/api/v1`）；
2. 若本地打 Release 签名包，设置环境变量 `ANDROID_KEYSTORE_PATH`（Keystore 路径，与 `h5-web/android/app/build.gradle` 和 GitHub Actions 保持一致）、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`；
3. 执行 `pnpm cap:sync` 完成静态构建并同步至 `h5-web/android/`；
4. 执行 `pnpm cap:open`（或用 Android Studio 打开 `h5-web/android`），等待 Gradle 同步后点击 **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**（正式上架选择 **Generate Signed Bundle / APK**）。
