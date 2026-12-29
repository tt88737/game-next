---
spec_id: 2026-12-21-10-audit-security
status: Implemented
risk_triggers: [state]
tech_stack: [spring-cloud, mysql, redis, vue3-web]
depends_on: [2026-12-21-06-system-refine]
replaces:
replaced_by:
related_bugs: []
---

# 管理员操作审计日志与登录安全加固 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## Patches

| # | 日期 | 摘要 | 文件 |
|---|---|---|---|

---

## §1 需求与业务规则

**需求**：为 `game-next` 上线前补齐管理员操作审计日志（谁在什么时候改了什么）与后台登录防爆破限流，并在管理后台新增「操作日志」查询页。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 审计日志存储 | 新增 `sys_audit_log` 表与菜单 `/system/audit-logs`（`id=35`, 授权 `role_id=1`），记录操作人 ID/账号、模块、动作、目标、请求方式/路径、脱敏参数、IP、状态、错误摘要、耗时与 UTC 时间 | 已确认：上线安全基线 |
| R2 | 敏感字段脱敏 | 审计切面记录参数时必须自动脱敏 `password`、`newPassword`、`oldPassword`、`secret`、`token` 为 `***`，并截断超长请求体（<= 2000 字符），严禁泄露密钥或明文密码 | 已推断：安全红线 |
| R3 | 核心高危接口全覆盖 | 为管理员登录、系统管理全部写接口（用户/角色/菜单/系统参数）及财务充提审核接口挂载 `@AuditLog`；记录异常不阻断原业务响应（仅 catch 日志） | 已确认：全链路审计闭环 |
| R4 | 登录防爆破限流 | 管理员登录连续失败 5 次锁定该账号 15 分钟（优先 Redis，异常时降级本地计数），登录成功立即清零失败计数 | 已确认：登录安全加固 |
| R5 | 后台操作日志页面 | `admin-web` 新增 `/system/audit-logs` 页面，支持按操作人、模块、状态筛选分页查看，支持弹窗查看脱敏参数详情 | 已确认：Pure Admin 后台对齐 |

**不做**：暂不引入 Google Authenticator（2FA）绑定流程（后续独立扩展）；不对 C 端普通查询 GET 请求写审计日志（避免表膨胀）。

---

## §2 现状

- 当前 `AdminSystemController`、`AdminFinanceController` 等高危写操作仅在服务端打印文本日志，缺少可查询的数据库审计台账；
- 后台登录 `SysAuthService.adminLogin` 缺少连续失败锁定防护。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| AOP `@AuditLog` + 独立写库（异常吞吐不阻断业务） | 加 | `AuditLogAspect` | R2, R3 | 防止审计写库异常影响正常充提审核或登录主流程 |
| 敏感字段正则/Key 脱敏 | 加 | `AuditLogAspect` | R2 | 防止管理员改密/登录参数明文落库 |
| Redis 登录失败计数（带本地降级） | 加 | `SysAuthService` | R4 | 防止后台账号被暴力撞库猜解 |
| 全量 GET 请求入库 | 不加 | `AuditLogAspect` | R1 | 避免高频列表翻页把审计表打爆 |

---

## §4 契约变动（Flyway `V8__init_audit_log.sql` 与 REST）

- **数据库**：新增 `sys_audit_log` 表，新增 `sys_menu` `id=35`（`/system/audit-logs`）及 `sys_role_menu (1, 35)`。
- **后端接口**：`GET /api/v1/admin/system/audit-logs`（分页参数 `pageNo`/`pageSize`，筛选 `operatorName`、`module`、`status`）。

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端审计日志与登录限流 | `V8`、`@AuditLog` + 切面、`AuditLogController/Service`、登录限流、`AuditSecurityIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台操作日志页面 | `admin-web/src/views/system/audit-logs/index.vue`、API/类型/路由注册 | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 审查、重启与真机联调 | 重启 `8810` 并实测操作落库与限流拦截 | `docs/dev-spec/**` | T1, T2 | B | `code-reviewer` PASS + HTTP 联调通过 |
