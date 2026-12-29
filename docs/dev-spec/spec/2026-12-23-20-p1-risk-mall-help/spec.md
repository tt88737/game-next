---
spec_id: 2026-12-23-20-p1-risk-mall-help
status: Implemented
risk_triggers: [state, money, auth]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-23-19-p0-dragon-tiger-security]
replaces:
replaced_by:
related_bugs: []
---

# P1 补齐：会员风控、提现账户管理、商城/超级大奖与帮助反馈 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 会员风控与黑白名单 | 新增 `member_login_log`、`member_blacklist`、`sys_ip_whitelist`；会员登录记录 IP/UA；后台 `/member/risk-control`（`menu=48`）与 `/system/ip-whitelist`（`menu=49`）支持登录日志、同 IP 多账号排查、活动/投注黑名单与 IP 白名单管理 | 全局比对 P1-3 |
| R2 | 会员详情与提现账户管理 | 后台会员列表支持详情抽屉查看会员已绑定的银行卡/USDT/电子钱包（支持解绑）及下级成员列表 | 全局比对 P1-4 |
| R3 | 积分流水/地址簿/超级大奖/代理礼包码 | H5 商城新增积分收支流水与常用收货地址簿；活动中心新增「超级大奖（SuperJackpot）」领奖；代理中心支持代理自建礼包码 | 全局比对 P1-5/6 |
| R4 | 帮助中心与意见反馈 | 新增 `ops_help_article`（指南/关于/隐私）与 `ops_feedback`；后台 `/ops/help-feedback`（`menu=50`）管理文章与回复反馈；H5 个人中心新增帮助中心与意见反馈入口 | 全局比对 P1-7 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V17__init_p1_risk_mall_help.sql`、风控/提现卡管理/地址簿/超级大奖/代理礼包码/帮助反馈接口与集成测试 | `backend/**` | A |
| T2 B端 | `/member/risk-control`、`/system/ip-whitelist`、`/ops/help-feedback`、会员详情抽屉 | `admin-web/**` | A |
| T3 H5端 | `MallPage` 积分流水与地址簿、`ActivityPage` 超级大奖、`PromotionPage` 代理礼包码、`ProfilePage` 帮助中心与反馈 | `h5-web/**` | A |
| T4 收口 | `code-reviewer` 审查并归档 | `docs/dev-spec/**` | B |
