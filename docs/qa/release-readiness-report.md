# `game-next` 上线前安全与生产部署终审报告

- **检查基准**：`saas-release-checklist`
- **最终结论**：`APPROVED`（所有 Blocker 与 Major 均已修复，全量构建、测试与健康检查全部通过）

## 一、 配置与密钥安全

- [x] **生产强制环境变量校验**：新增 `backend/app-bootstrap/src/main/resources/application-prod.yml`，强制 `spring.datasource.password: ${DB_PASSWORD}`、`game-next.jwt.secret: ${JWT_SECRET}`、`game-next.cors.allowed-origins: ${CORS_ALLOWED_ORIGINS}`（均无默认值，未注入时启动直接失败）。
- [x] **仓库无明文密钥**：`.env.prod.example`、`backend/.env.example` 与 `docker-compose.yml` 变量已完全同步（含 `SPRING_PROFILES_ACTIVE=prod`、`CORS_ALLOWED_ORIGINS`、`SPRING_DATA_REDIS_*`）。
- [x] **CORS 收紧**：`SecurityConfig.java` 已移除 `*` 通配符与 `allowCredentials=true` 组合，改为从 `game-next.cors.allowed-origins` 读取白名单域名列表并过滤 `*`。

## 二、 认证、限流与防滥用

- [x] **双端登录与注册防刷**：管理端与 H5 端均已接入 Redis（带有限容量本地缓存降级）连续 5 次失败锁定 15 分钟策略；H5 注册接口增加按 IP 1 分钟最多 5 次速率限制；H5 找回密码失败计数已迁移至 Redis（15 分钟 TTL）。
- [x] **管理端 2FA 与后台鉴权**：支持管理员谷歌二步登录全局开关与未绑定强制引导绑定；所有管理端私有接口均有服务端 RBAC 鉴权与操作审计日志；Actuator / Swagger 未引入暴露。

## 三、 容器编排与健康检查

- [x] **轻量健康检查端点**：新增 `HealthController`（`GET /api/v1/health`），无数据库依赖直接返回 `status=UP`，并在 `backend/Dockerfile` 与 `docker-compose.yml` 中配置 `HEALTHCHECK`。
- [x] **服务健康依赖与资源限制**：`docker-compose.yml` 已为 `mysql`、`redis`、`backend`、`admin-web`、`h5-web` 配置 `healthcheck`、`condition: service_healthy` 及内存限制。
- [x] **提醒事项（公网部署必做）**：前端容器默认监听 HTTP 80 端口，公网部署时务必在前方接入 HTTPS（TLS）反向代理网关（如 Nginx / Cloudflare / SLB）。

## 四、 全量构建与测试结果

- **后端全量测试（`mvn test`）**：`Tests run: 26, Failures: 0, Errors: 0, Skipped: 0`（`BUILD SUCCESS`，含 `SecurityHardeningIntegrationTest`）。
- **管理后台（`admin-web`）**：`pnpm typecheck && pnpm build` 退出码 `0`（`1830 modules`）。
- **C 端 H5（`h5-web`）**：`pnpm typecheck && pnpm build` 退出码 `0`（`399 modules`）。
- **实时健康检查（`8810`）**：`GET /api/v1/health` 返回 `200 OK`（`status=UP`）。

## 五、 V23–V26 网关闭环与上线加固门禁记录

- [x] **V23 消息通知网关与 OTP 闭环（Spec 25）**：`V23__init_notify_otp_gateway.sql` 扩展 `sys_notify_log`（`channel_id`/`biz_type`/`provider_msg_id`/`error_msg`），接入 `SmsNotifyChannelProvider`/`EmailNotifyChannelProvider`/`TelegramNotifyChannelProvider` 真实通道适配器与 `OtpService` 一次性验证码（集成测试：`Spec25NotifyOtpIntegrationTest`）。
- [x] **V24 支付与代付网关 SPI（Spec 26）**：`V24__init_payment_gateway.sql` 扩展充提通道与订单字段并新增 `finance_gateway_notify_log` 回调审计表；落地 `PaymentGatewayAdapter`/`Router`、`StandardHmacPaymentGatewayAdapter` 验签防重放与 `FinanceGatewayNotifyService` 幂等入账（集成测试：`Spec26PaymentGatewayIntegrationTest`）。
- [x] **V25 三方游戏真实网关（Spec 27）**：`V25__init_game_gateway.sql` 扩展 `game_provider`/`game_third_catalog`/`game_third_round`，新增无缝钱包幂等流水表 `game_third_tx`（唯一键 `uk_provider_tx`）与故障告警表 `third_api_error_log`及菜单 `/game/third-error-logs`（集成测试：`Spec27GameGatewayIntegrationTest`）。
- [x] **V26 上线安全加固与 APK 工程化（Spec 28）**：
  - `V26__fix_notify_menu_and_security.sql` 补齐 `/finance/notify-logs`（`parent_id=7`, `finance:notify:list`）菜单与超管授权，`AdminFinanceController.notifyLogs` 补充 `@PreAuthorize` 鉴权，`menuUtils.ts` 补齐图标映射；
  - 新增管理端 IP 白名单拦截器（`sys_ip_whitelist` 有启用记录时强制校验 `/api/v1/admin/**` 来源 IP，无启用记录时默认放行）；
  - `docker-compose.yml` MySQL `--default-time-zone` 统一为 `+00:00`（UTC）；
  - H5 封装 `openExternalUrl` 适配 Capacitor 原生浏览器跳转，`build.gradle` 与 `.github/workflows/android-apk.yml` 支持 Release Keystore 环境变量注入签名；
  - 沉淀 `backend/scripts/prod-cleanup.sql` 生产基线清洗脚本并更新部署指南与 Spec 25–28 归档（对应集成测试：`Spec28LaunchHardeningIntegrationTest`，最终全量构建与 `mvn test` 由终审门禁统一验证）。
