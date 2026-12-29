---
spec_id: 2026-12-23-19-p0-dragon-tiger-security
status: Implemented
risk_triggers: [state, money, auth]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-22-18-phase-cd-agent-i18n]
replaces:
replaced_by:
related_bugs: []
---

# P0 补齐：龙虎斗 / 长龙助手与 C 端账号安全（Google 2FA）Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 龙虎斗与长龙助手 | 自研彩票引擎扩展 `DRAGON_TIGER`（龙虎斗）彩种，支持 `DRAGON`/`TIGER`/`TIE` 玩法赔率限红配置、开奖结算、走势记录及 `GET /h5/game/lottery/long-dragon` 长龙助手提醒与一键跟投 | 全局比对 P0-1 |
| R2 | C端账号安全与2FA | 会员支持修改登录密码、绑定手机/邮箱、修改头像、通过已绑定联系方式自助找回密码，以及 Google 2FA（TOTP）生成密钥/校验启用/校验关闭；管理后台会员列表支持 `member:user:reset-totp` 重置会员 2FA | 全局比对 P0-2 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V16__init_p0_dragon_tiger_security.sql`、龙虎斗/长龙助手、会员安全与 TOTP、集成测试 | `backend/**` | A |
| T2 B端 | 彩种管理支持 `DRAGON_TIGER`、会员列表支持「重置 2FA」按钮 | `admin-web/**` | A |
| T3 H5端 | `LotteryPage.vue` 龙虎斗与长龙助手、`ProfilePage.vue` 账号安全中心、`LoginPage.vue` 忘记密码 | `h5-web/**` | A |
| T4 收口 | `code-reviewer` 审查并归档 | `docs/dev-spec/**` | B |
