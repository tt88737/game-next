---
spec_id: 2026-12-24-22-admin-google-2fa
status: Implemented
risk_triggers: [auth, state]
tech_stack: [spring-cloud, mysql, vue3-web]
depends_on: [2026-12-23-21-p2-channel-notify-reports]
replaces:
replaced_by:
related_bugs: []
---

# 管理员谷歌二步登录（Google 2FA）开关与绑定 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 管理员谷歌二步登录全局开关 | `sys_config` 预置 `admin_google_auth_enabled`（默认 `false`），支持在管理员管理页顶部快捷开关及系统参数页切换；开启后全员强制执行谷歌二步登录校验 | CEO 反馈 |
| R2 | 管理员 2FA 绑定、开关与重置 | `V20` 为 `sys_user` 新增 `totp_secret`、`totp_enabled`；管理员管理页（`/system/users`）列表展示 2FA 绑定状态与独立开关，支持「绑定 2FA」（生成 Base32 密钥与二维码、校验 6 位动态码启用）与「解绑/重置 2FA」（按钮权限 `system:user:totp`） | CEO 反馈 |
| R3 | 登录时 2FA 校验与未绑定强制引导绑定 | `POST /api/v1/admin/auth/login` 校验账号密码后：若全局开关开启且该管理员未绑定 2FA，不签发正式登录态，返回 `needTotpBind=true`、一次性 `bindToken`、`totpSecret` 与 `otpauthUrl`，登录页强制弹出绑定弹窗，扫码并调用 `POST /api/v1/admin/auth/totp/bind-and-login` 校验 6 位动态码完成绑定并登录；若已绑定 2FA，返回 `needTotpCode=true` 引导输入 6 位动态码登录 | CEO 明确要求 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V20__init_admin_google_2fa.sql`、`SysUser` 2FA 绑定/开关/重置、登录强制绑定与校验、集成测试 | `backend/**` | A |
| T2 B端 | `/system/users` 全局开关、2FA 状态列/开关/绑定二维码弹窗、`/login` 强制绑定弹窗与 2FA 输入校验 | `admin-web/**` | A |
| T3 收口 | `code-reviewer` 审查、重启 `8810` 浏览器实测并归档 | `docs/dev-spec/**` | B |
