---
spec_id: 2026-12-22-17-phase-b-growth-activities
status: Implemented
risk_triggers: [state, money]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-22-16-phase-a-risk-control]
replaces:
replaced_by:
related_bugs: []
---

# Phase B：高留存裂变活动闭环（口令红包 / 邀请裂变转盘 / 任务中心 / 亏损救济金）Spec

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

**需求**：补齐旧系统核心高留存裂变活动：**口令红包/兑换码**、**拼多多式邀请裂变大转盘**、**每日/每周任务中心** 与 **亏损救济金**，形成后台配置 -> C 端参与 -> 钱包实时入账闭环。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 口令红包/兑换码 | 新增 `act_gift_code`（批次/口令码 UK/金额/总份数/已领份数/过期时间/状态）与 `act_gift_claim`（唯一键 `(code_id, user_id)` 防重复）；后台 `/activity/gift-codes` 支持批量或单码生成与停用；C 端活动页输入口令核销并原子入账 | 已确认：Phase B 裂变活动 |
| R2 | 拼多多式邀请转盘 | 新增 `act_pdd_wheel_progress`（`user_id`, `round_no`, `target_amount` 默认 `100.00`, `current_amount`, `spins_left`, `status`: `0进行中`/`1可提现`/`2已领取`）；每成功邀请 1 位有效下级注册（或首充）增加转盘次数，转到一定进度达标后可一键领取彩金入账并开启下一轮 | 已确认：Phase B 裂变活动 |
| R3 | 每日/每周任务中心 | 新增 `act_task_config`（`task_code` UK, `task_type`: `DAILY`/`WEEKLY`, `title`, `target_bet`, `reward_amount`, `status`）与 `act_task_claim`（唯一键 `(task_id, user_id, period_key)` 防周期重复领）；C 端查询当前周期有效打码进度，达标一键领奖 | 已确认：Phase B 留存活动 |
| R4 | 亏损救济金 | 新增 `act_relief_config`（阶梯亏损门槛与补贴比例/固定金额）与按日唯一领取记录（`act_reward_claim` 复用 `ACT_RELIEF` + `period_key`）；计算昨日净亏损（总投注 - 总派奖 > 0），达标可一键领取救济金 | 已确认：Phase B 留存活动 |
| R5 | 权限与审计对齐 | 新增菜单 `44`（`/activity/gift-codes`）、`45`（`/activity/tasks`）及按钮 `130`（`activity:gift:save`）、`131`（`activity:task:save`），写接口挂载 `@PreAuthorize` 与 `@AuditLog` | 已确认：`AGENTS.md` 基线 |

**不做**：暂不接入 Telegram 频道机器人外部自动验证（聚焦站内完整闭环）。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 唯一键 + 原子更新 `remaining > 0` | 加 | `GiftCodeService` / `ActivityService` | R1–R4 | 防止高并发抢口令红包超发或同一用户重复领取 |
| 邀请转盘单轮金额上限护栏 | 加 | `PddWheelService` | R2 | 防止进度溢出导致超额发奖 |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端 4 大活动表与接口 | `V14`、Entity/Mapper/Service/Controller、`PhaseBActivityIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台口令红包与任务配置 | `/activity/gift-codes`、`/activity/tasks` | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 口令红包/邀请转盘/任务/救济金 | `ActivityPage.vue` 扩展 Tab 与交互 | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 独立审查、重启联调与归档 | 重启 `8810` 联调并归档 | `docs/dev-spec/**` | T1, T2, T3 | B | `code-reviewer` PASS + HTTP 联调通过 |
