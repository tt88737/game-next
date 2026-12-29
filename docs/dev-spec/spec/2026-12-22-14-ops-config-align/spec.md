---
spec_id: 2026-12-22-14-ops-config-align
status: Implemented
risk_triggers: [state, money]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-22-13-game-config-align]
replaces:
replaced_by:
related_bugs: []
---

# 运营核心配置对齐（支付通道 / 活动与转盘规则 / 代理返佣比例）Spec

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

**需求**：将原本写死在 Java 代码中的 **充值支付通道**、**签到/首充/新人礼包/大转盘奖池规则** 与 **代理多级返佣比例** 全部迁移至数据库配置表，补齐管理后台配置页（含 `v-perm` 与 `@AuditLog`），并打通 C 端实时读取与结算联动。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 支付/充值通道配置 | 新增 `finance_pay_channel` 表（编码/名称/类型/收款户名/账号/最低最高限额/赠送比例/排序/状态/备注），后台新增 `/finance/channels` 支持 CRUD；`FinanceRechargeService` 校验通道启用与限额；C 端新增 `GET /h5/finance/channels` 仅返回启用通道，充值页动态渲染 | 已确认：对齐支付通道管理 |
| R2 | 活动档位与大转盘配置 | 新增 `act_tier_config`（签到 7 天 / 首充 4 档 / 新人礼包 3 档）与 `act_turntable_slot`（大转盘 8 格奖池金额与权重），后台新增 `/activity/rules` 支持编辑；`ActivityService` 实时读取启用配置计算奖励与抽奖概率（读取不到安全回退默认常量） | 已确认：对齐活动与转盘配置 |
| R3 | 代理返佣比例配置 | 新增 `member_rebate_config`（1~6 级代理返佣比例 `rebate_rate`），后台新增 `/growth/rebate-config` 支持编辑；`MemberGrowthService` 结算返佣时实时读取对应层级配置（禁用层级不返佣，读取不到安全回退默认比例） | 已确认：对齐返佣比例配置 |
| R4 | 权限与审计对齐 | 新增菜单 `/finance/channels`（39, `parent_id=7`）、`/activity/rules`（40, `parent_id=21`）、`/growth/rebate-config`（41, `parent_id=16`）与按钮权限 `124~126`（`finance:channel:save`、`activity:rule:save`、`growth:rebate:save`），全部写接口挂载 `@PreAuthorize` 与 `@AuditLog` | 已确认：`AGENTS.md` 基线 |

**不做**：暂不接入真实外部三方支付商户回调签名（保留人工审核入账流程）；`Banner` 与测试账号标记留待下一批对齐。

---

## §2 现状

- `FinanceRechargeService.createOrder` 未校验 `channelName` 是否存在于配置表或限额；
- `ActivityService` 将 `CHECK_IN_REWARDS`、`FIRST_RECHARGE_TIERS`、`TURNTABLE_SLOTS`、`NEW_USER_TIERS` 写死在静态常量中；
- `MemberGrowthService` 将 `REBATE_RATES`（1~6 级）写死在静态 Map 中。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 数值范围校验与默认兜底 | 加 | `FinancePayChannelService` / `ActivityService` / `MemberGrowthService` | R1–R3 | 防止误填负数金额/权重或超过 100% 费率导致资金异常 |
| 支付通道兼容历史测试传入名称 | 加 | `FinanceRechargeService` | R1 | 若传入名称匹配启用通道则校验限额；历史测试自定义渠道名仅在通道存在且停用时拦截 |

---

## §4 契约变动（Flyway `V11__init_ops_config_align.sql` 与 REST）

- **数据库**：新增 `finance_pay_channel`、`act_tier_config`、`act_turntable_slot`、`member_rebate_config` 4 张表及预置种子；新增 `sys_menu` (`39~41`, `124~126`) 授权 `role_id=1`。
- **B 端接口**：
  - `GET/POST/PUT /api/v1/admin/finance/channels`
  - `GET /api/v1/admin/activity/tiers`、`PUT /api/v1/admin/activity/tiers/{id}`、`GET /api/v1/admin/activity/turntable-slots`、`PUT /api/v1/admin/activity/turntable-slots/{id}`
  - `GET /api/v1/admin/growth/rebate-configs`、`PUT /api/v1/admin/growth/rebate-configs/{id}`
- **C 端接口**：
  - `GET /api/v1/h5/finance/channels`（启用通道列表）
  - 现有 `ActivityService` 信息接口（`/h5/activity/checkin/info` 等）已实时反映最新配置。

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端 4 表、CRUD 与引擎联动 | `V11`、Entity/Mapper/Service/Controller、`OpsConfigAlignIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台 3 个配置页 | `/finance/channels`、`/activity/rules`、`/growth/rebate-config` | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 充值通道动态对接 | `RechargePage.vue` 读取 `/h5/finance/channels` 渲染通道、收款账号与限额 | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 独立审查、重启与真机联调 | 重启 `8810` 联调并归档 | `docs/dev-spec/**` | T1, T2, T3 | B | `code-reviewer` PASS + HTTP 联调通过 |
