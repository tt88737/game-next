---
spec_id: 2026-12-22-16-phase-a-risk-control
status: Implemented
risk_triggers: [state, money]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-22-15-banner-risk-test-align]
replaces:
replaced_by:
related_bugs: []
---

# Phase A：控盘与风控闭环（自动杀率 / 打码量与提现费率 / 多类型提现账户）Spec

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

**需求**：补齐运营最核心的三大风控与控盘能力：**彩票自动杀率控盘**、**打码量与提现手续费规则（含后台打码量调整/清零）**、**多类型提现收款账户（银行卡 / USDT / 电子钱包）**。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 彩票自动杀率控盘 | 新增 `game_lottery_win_rate_config` 表（`game_kind`, `control_mode`: `RANDOM`/`KILL_PROFIT`/`TARGET_RATE`, `target_kill_rate`, `min_pool_bet`, `status`）；开奖优先级：`手动预设 presetResult` > `启用自动控盘且本期总投注 >= minPoolBet` > `纯随机`；后台新增 `/game/win-rate` 配置页（`menu=43`, `perm=game:winrate:save`） | 已确认：Phase A 控盘闭环 |
| R2 | 打码量与提现手续费 | `sys_config` 新增 `recharge_turnover_multiplier`（充值打码倍数，默认 `1`）、`withdraw_fee_rate`（提现手续费率，默认 `0`，范围 `[0, 0.5)`）；充值审核通过按倍数增加 `requiredTurnover`；提现下单计算 `feeAmount = amount * withdraw_fee_rate` 与 `actualAmount`；后台新增 `POST /admin/finance/turnover/adjust` 支持清零或增减会员打码量 | 已确认：Phase A 风控闭环 |
| R3 | 多类型提现账户 | `member_bank_card` 扩展 `account_type`（`BANK`/`USDT`/`EWALLET`，默认 `BANK`）与 `network`（如 `TRC20`/`ERC20`）；C 端绑卡页支持切换 3 种类型绑定，提现页展示账户类型与手续费后预计到账金额 | 已确认：Phase A 多通道出款 |
| R4 | 权限与审计对齐 | 新增菜单 `43`（`/game/win-rate`, `parent_id=12`）与按钮 `129`（`game:winrate:save`），全部写接口挂载 `@PreAuthorize` 与 `@AuditLog` | 已确认：`AGENTS.md` 基线 |

**不做**：暂不接入自动出款打款第三方网关（提现仍保留人工审核出款闭环）。

---

## §2 现状

- `LotteryEngineService.drawAndSettleIssue` 仅支持人工预设或纯随机，尚无自动杀率择优算法；
- `member_bank_card` 仅支持银行卡；`sys_config` 尚无充值打码倍数与提现手续费率；后台无法直接调整/清零会员打码量。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 控盘候选随机打散（同分随机选） | 加 | `LotteryEngineService` | R1 | 防止相同最小赔付下每次固定开出同一个号被玩家摸清规律 |
| 预设开奖最高优先级 | 加 | `LotteryEngineService` | R1 | 保证后台人工预设结果不被自动杀率算法覆盖 |
| 提现手续费范围护栏 `[0, 0.5)` | 加 | `FinanceWithdrawService` | R2 | 防止误填负费率或超高费率导致扣款异常 |

---

## §4 契约变动（Flyway `V13__init_phase_a_risk_control.sql` 与 REST）

- **数据库**：新增 `game_lottery_win_rate_config`；`member_bank_card` 新增 `account_type`、`network`；`sys_config` 新增 `recharge_turnover_multiplier`、`withdraw_fee_rate`；`sys_menu` 新增 `43`, `129` 授权 `role_id=1`。
- **B 端接口**：`GET/PUT /api/v1/admin/game/win-rates`、`POST /api/v1/admin/finance/turnover/adjust`。
- **C 端接口**：`/h5/member/bank-cards` 增补 `accountType`/`network`；`/h5/public/config` 增补 `withdrawFeeRate`。

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端控盘/打码/费率/多类型账户 | `V13`、控盘算法、打码调整、费率、多账户、`PhaseARiskIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台控盘页与打码调整 | `/game/win-rate`、`member/list` 打码调整弹窗 | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 多类型绑卡与提现手续费展示 | `BankCardsPage.vue`、`WithdrawPage.vue` | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 独立审查、重启联调与归档 | 重启 `8810` 联调并归档 | `docs/dev-spec/**` | T1, T2, T3 | B | `code-reviewer` PASS + HTTP 联调通过 |
