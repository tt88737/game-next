---
spec_id: 2026-12-25-23-finance-risk-monitoring
status: Implemented
risk_triggers: [money, state, auth]
tech_stack: [spring-cloud, mysql, vue3-web]
depends_on: [2026-12-24-22-admin-google-2fa]
replaces:
replaced_by:
related_bugs: []
---

# 提现锁单、自动出款规则与反刷/派奖监控处罚 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 提现锁单与自动出款 | `V21` 为 `finance_withdraw_order` 新增 `lock_admin_id`, `lock_admin_name`, `locked_at`；支持 `/admin/finance/withdraws/{id}/lock` 与 `/unlock` 防止多人并发重审；`sys_config` 预置 `auto_withdraw_enabled`（默认 `false`）与 `auto_withdraw_max_amount`（默认 `100.00`），开启且符合阈值与非黑名单时自动出款完成 | 增量比对高价值 #1 |
| R2 | 反刷/派奖监控与处罚 | 新增 `risk_penalty_record` 表与 `/member/monitoring`（`menu=54`, `member:monitor:list`/`save`）；支持反刷疑似监控、大额派奖异常监控及下发违规处罚（记录流水并可选扣减余额/拉黑） | 增量比对高价值 #2 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V21__init_finance_risk_monitoring.sql`、提现锁单/自动出款、监控聚合与处罚接口、集成测试 | `backend/**` | A |
| T2 B端 | 提现审核页锁单/自动出款配置、`/member/monitoring` 监控与处罚页 | `admin-web/**` | A |
| T3 收口 | `code-reviewer` 审查并归档 | `docs/dev-spec/**` | B |
