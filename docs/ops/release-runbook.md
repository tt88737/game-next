# 生产发布、数据库迁移与回滚手册（Release Runbook）

> 适用范围：`game-next` 单客户独立容器栈（方案 A）首次上线及日常版本升级。基线：`V1`–`V48`（`Spec 01–53`）。

## 一、发布前门禁检查（必过）

1. **CI 门禁全绿**（[.github/workflows/ci.yml](../../.github/workflows/ci.yml)）：
   - `backend/`：`mvn -pl app-bootstrap -am test -B`（当前基线 **108/108 PASS**）
   - `admin-web/`：`pnpm typecheck && pnpm build`
   - `h5-web/`：`pnpm check:i18n && pnpm typecheck && pnpm build`（当前基线 **1,136 Keys × 5 语种齐平**）
2. **必配生产环境变量核验**（对照 [../../.env.example](../../.env.example)，严禁将真实 `.env` 提交 Git）：
   - `SPRING_PROFILES_ACTIVE=prod`
   - `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`（禁止 `root` 或弱口令）
   - `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD`
   - `JWT_SECRET`（≥ 32 位高强度随机字符串）
   - `CORS_ALLOWED_ORIGINS`（明确生产域名，严禁 `*`）
   - `ALLOW_EMPTY_CALLBACK_SECRET=false`
   - **`KYC_HASH_PEPPER`**（高强度随机字符串，生产 `application-prod.yml` 强制要求注入，严禁留空）
3. **前置网关安全检查**：
   - 若宿主机 Nginx/Caddy 直接代理 `/uploads/`，必须显式拦截 KYC 私有目录：
     ```nginx
     location ^~ /uploads/kyc/ { return 403; }
     ```
   - 仅放行后端鉴权流式读图接口 `/api/v1/h5/member/kyc/file` 与 `/api/v1/admin/member/kyc/file`。

## 二、数据库备份与 Flyway 迁移屏障（`V1`–`V48`）

```bash
# 1. 发布前强制全库逻辑备份（同时保留 uploads_data 卷备份）
docker exec <site>-mysql mysqldump -u root -p"<DB_ROOT_PASSWORD>" --single-transaction <db_name> | gzip > backup_$(date +%F_%H%M).sql.gz

# 2. 启动新版后端容器（自动执行 Flyway V1~V48）
docker compose -p <site> --env-file sites/<site>/.env up -d --build backend

# 3. 核验 Flyway 迁移状态与健康检查
curl -sf http://127.0.0.1:<backend_port>/api/v1/health
docker exec <site>-mysql mysql -u root -p"<DB_ROOT_PASSWORD>" <db_name> \
  -e "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;"
```

- **首次建站必做**：确认 `V48` 为 `success=1` 后，执行 `backend/scripts/prod-cleanup.sql` 清洗测试账号/MOCK 通道/演示域名，并立即修改 `admin` 默认密码与开启管理员 Google 2FA。

## 三、发布后冒烟与白标收口核验

1. **接口冒烟**：按需运行 [../../scripts/verify-batch3-wave1.ps1](../../scripts/verify-batch3-wave1.ps1)、[../../scripts/verify-batch3-wave2.ps1](../../scripts/verify-batch3-wave2.ps1)、[../../scripts/verify-batch3-wave3.ps1](../../scripts/verify-batch3-wave3.ps1)（注意脚本会临时变更配置并在 `finally` 复原，生产慎用写测；生产建议只做只读 `/health` 与 `/h5/public/config` 核验）。
2. **管理端收口**：进入 **系统管理 → 站点配置中心**，按需确认：
   - 全球币种、USDT 参考汇率与启用提现通道；
   - 5 语种白名单、默认语言与站点时区 `site_timezone`；
   - **安全与合规开关**：`adminRequire2faHighRisk`、`requireAgeTerms`（18+）、`enableCookieBanner`、`enableResponsibleGaming`、`requireKycForWithdraw`；
   - **动态法律协议**（`/ops/legal-docs`）与三方支付/游戏/通知真实凭证。

## 四、回滚策略

1. **单条高危配置误操作（首选，秒级恢复）**：
   - 超管登录管理端 → **系统管理 → 操作日志** → 筛选 `hasSnapshot=true` → 点击 **「查看 Diff / 回滚」** → 核对变更前后字段并执行二次确认一键回滚（系统自动保留真实密钥不被 `"***"` 覆盖，并生成带 `rollback_of_id` 的新审计记录）。
2. **应用版本回滚**：
   - `V45`–`V48` 均为**向后兼容增量迁移**（仅加可空列/带默认值列与新表或扩容列长度）；应用紧急回退时直接切回上一版镜像重启即可，**无需删表或删列**。
3. **数据库灾难恢复**：
   - 停止后端容器 → 导入发布前 `backup_*.sql.gz` → 重启对应版本后端容器并核验 `/api/v1/health`。
