---
spec_id: 2026-12-23-21-p2-channel-notify-reports
status: Implemented
risk_triggers: [state]
tech_stack: [spring-cloud, mysql, vue3-web]
depends_on: [2026-12-23-20-p1-risk-mall-help]
replaces:
replaced_by:
related_bugs: []
---

# P2 补齐：渠道归因 ROI、消息通道与细粒度运营报表 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 渠道归因与投放 ROI | 新增 `ops_channel` 与 `member_user.channel_code`；支持后台 `/ops/channels`（`menu=51`）管理推广渠道及实时聚合注册人数、充值总额与 ROI% | 全局比对 P2-8 |
| R2 | 消息通道与模拟发送 | 新增 `sys_notify_channel`（SMS/Email/TG Bot）与 `sys_notify_log`；后台 `/system/notify-channels`（`menu=52`）支持通道配置、模拟测试发送与发送日志查询 | 全局比对 P2-9 |
| R3 | 细粒度运营报表 | 后台 `/report/advanced`（`menu=53`）提供首/二/三充转化统计、保险箱存取与结息日报及会员活跃留存概览 | 全局比对 P2-11 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V18__init_p2_channel_notify_reports.sql`、渠道/消息通道/高级报表接口与集成测试 | `backend/**` | A |
| T2 B端 | `/ops/channels`、`/system/notify-channels`、`/report/advanced` 页面与路由 | `admin-web/**` | A |
| T3 收口 | `code-reviewer` 审查并归档 | `docs/dev-spec/**` | B |
