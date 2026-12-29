---
spec_id: 2026-12-25-24-member-ops-dynamic-i18n
status: Implemented
risk_triggers: [state]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-25-23-finance-risk-monitoring]
replaces:
replaced_by:
related_bugs: []
---

# 会员分组回访、首页弹窗/跑马灯、多客服分流与动态 i18n 词条库 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 会员分组与用户回访 | 新增 `member_group`（预置 3 组）、`member_user.group_id` 与 `member_return_visit`；后台 `/member/groups-visits`（`menu=55`, `member:group:list`/`save`）支持分组管理、回访记录登记及会员列表修改/筛选分组 | 增量比对中价值 #3/#7 |
| R2 | 首页弹窗/跑马灯与多客服 | `sys_notice` 扩展 `notice_type` (`NORMAL`/`POPUP_IMAGE`/`MARQUEE`) 与 `image_url`；新增 `ops_customer_service`（`menu=56`, `ops:cs:list`/`save`）支持多外链客服分流；H5 首页支持跑马灯与图片弹窗，个人中心/首页支持多客服分流弹窗 | 增量比对中价值 #5/#6 |
| R3 | 动态多语言翻译库 | 新增 `sys_i18n_message`（`menu=57`, `system:i18n:list`/`save`）支持后台在线增删改中/英词条；`GET /h5/public/config` 附带 `i18nOverrides`，H5 `shared/i18n` 自动合并热更新 | 增量比对中价值 #4 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V22__init_member_ops_dynamic_i18n.sql`、分组回访/公告扩展/多客服/动态i18n接口与集成测试 | `backend/**` | A |
| T2 B端 | `/member/groups-visits`、`/ops/customer-services`、`/system/i18n`、公告类型扩展、会员列表分组 | `admin-web/**` | A |
| T3 H5端 | `HomePage` 跑马灯/图片弹窗、`ProfilePage`/`HomePage` 多客服弹窗、`shared/i18n` 合并 `i18nOverrides` | `h5-web/**` | A |
| T4 收口 | `code-reviewer` 审查并归档 | `docs/dev-spec/**` | B |
