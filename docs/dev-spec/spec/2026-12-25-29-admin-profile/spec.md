---
spec_id: 2026-12-25-29-admin-profile
status: Implemented
risk_triggers: [auth, state]
tech_stack: [spring-cloud, mysql, vue3-web]
depends_on: [2026-12-24-22-admin-google-2fa]
replaces:
replaced_by:
related_bugs: []
---

# 管理后台个人中心（/profile）Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 本人基本资料与改密 | `AdminAuthController` 提供 `GET/PUT /api/v1/admin/auth/profile` 与 `PUT /api/v1/admin/auth/password`，严格锁定 `SecurityUtils.getCurrentUserId()` 本人账号，修改密码校验原密码并记录 `@AuditLog` | CEO 反馈 |
| R2 | 本人自助 2FA 管理 | 提供 `POST /api/v1/admin/auth/totp/setup`、`POST /api/v1/admin/auth/totp/enable`、`PUT /api/v1/admin/auth/totp/status`，任何已登录后台用户均可自助绑定或开关本人 Google 2FA | CEO 反馈 |
| R3 | 后台 UI 入口与页面 | `AdminLayout.vue` 右上角头像下拉菜单新增「个人中心」跳转 `/profile`；新增 `views/profile/index.vue` 展示账号角色、修改昵称、修改密码及个人 Google 2FA 绑定二维码/开关 | CEO 反馈 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `AdminAuthController` / `SysAuthService` 个人中心与自助 2FA 接口及 `Spec29AdminProfileIntegrationTest` | `backend/**` | A |
| T2 B端 | `views/profile/index.vue`、`AdminLayout.vue` 菜单入口、`api/auth.ts` 与 `/profile` 路由 | `admin-web/**` | A |
| T3 收口 | `code-reviewer` 审查、重启 `8810` 浏览器实测并归档 | `docs/dev-spec/**` | B |
