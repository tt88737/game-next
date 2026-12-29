---
spec_id: 2026-12-25-28-launch-hardening-apk
status: Implemented
risk_triggers: [security, infra, mobile]
tech_stack: [spring-cloud, mysql, docker, vue3-web, vue3-h5, capacitor]
depends_on: [2026-12-25-26-payment-gateway, 2026-12-25-27-game-gateway]
replaces:
replaced_by:
related_bugs: []
---

# 上线前安全加固、菜单权限补齐、时区统一与 APK 工程化 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 财务回调菜单与鉴权 | `V26__fix_notify_menu_and_security.sql` 为 `/finance/notify-logs`（`parent_id=7`, `finance:notify:list`）补齐 `sys_menu` 与 `sys_role_menu`；`AdminFinanceController.notifyLogs` 补充 `@PreAuthorize("@perm.has('finance:notify:list')")`；`admin-web/src/layout/menuUtils.ts` 补充 `notify-logs` 与 `third-error-logs` 图标映射 | P0 权限闭环 |
| R2 | 管理端 IP 白名单拦截 | 新增管理端 IP 白名单校验 Filter/Interceptor：当 `sys_ip_whitelist` 存在 `status=1` 的启用记录时，校验 `/api/v1/admin/**` 请求来源 IP 是否在白名单内；表无启用记录时默认放行避免首次开箱锁死 | 后台安全加固 |
| R3 | 时区一致性 | `docker-compose.yml` 中 MySQL `--default-time-zone` 从 `+08:00` 统一修改为 `+00:00`，与 Java 服务端 UTC 时间基线完全对齐 | 时间一致性 |
| R4 | H5 原生外链与 APK 签名 | H5 封装 `openExternalUrl(url)`（Capacitor 原生优先调用 `@capacitor/browser` / 原生桥接，Web 降级 `window.open`），替换充值、客服、游戏与个人中心外部跳转；`build.gradle` 与 `.github/workflows/android-apk.yml` 支持 Release Keystore 环境变量/Secrets 注入签名 | APK 上架工程化 |
| R5 | 生产基线清洗与文档 | 新增 `backend/scripts/prod-cleanup.sql` 停用 `GAMENEXT88`、`MOCK`/`GAME_SIM` 与测试渠道并提示清理测试数据/强密码/2FA；更新部署与 APK 指南及 QA 终审报告 | 生产上线收口 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端安全与配置 | `V26__fix_notify_menu_and_security.sql`、`AdminFinanceController` 权限、管理端 IP 白名单拦截器、`docker-compose.yml` UTC 时区、`menuUtils.ts` 图标与 `Spec28LaunchHardeningIntegrationTest` | `backend/**`, `docker-compose.yml`, `admin-web/src/layout/menuUtils.ts` | A |
| T2 H5 与 APK | `src/utils/externalUrl.ts`、4 处外链页面改造、Release Keystore 签名配置与 `cap:sync` | `h5-web/**`, `.github/workflows/android-apk.yml` | A |
| T3 Spec 归档与运维文档 | 补齐 Spec 25–28 与 `INDEX.md`、`backend/scripts/prod-cleanup.sql`、`docs/deploy-and-apk-guide.md`、`docs/qa/release-readiness-report.md` | `docs/**`, `backend/scripts/**` | A |
