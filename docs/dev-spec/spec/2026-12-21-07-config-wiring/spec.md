---
spec_id: 2026-12-21-07-config-wiring
status: Implemented
risk_triggers: [state, money]
tech_stack: [spring-cloud, mysql, vue3-h5]
depends_on: [2026-12-21-06-system-refine]
replaces:
replaced_by:
related_bugs: []
---

# 系统参数业务联动与 C 端公开配置 Spec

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

**需求**：将 `sys_config` 中的 5 项全局运营参数真正接入 `module-finance`、`module-game`、`module-activity` 与 `h5-web` C 端，消除“后台修改不生效”的两张皮问题。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 跨模块只读能力 | 在 `platform-common` 定义 `SysConfigQueryApi`（`getString(key, defaultVal)` / `getDecimal(key, defaultVal)`），由 `module-system` 实现，确保读取异常或非数字配置时安全降级回退默认值，不阻断主流程 | 已推断：跨模块解耦与容错基线 |
| R2 | 提现最低额联动 | `FinanceWithdrawService.createOrder` 校验提现金额 `>= min_withdraw_amount`（默认 `100`），不足时抛出业务异常提示最低提现额 | 已确认：系统参数联动 |
| R3 | 保险箱日利率联动 | `SafeService` 计息与 `getInfo()` 展示利率动态读取 `safe_daily_rate`（默认 `0.001`） | 已确认：系统参数联动 |
| R4 | 签到日充门槛联动 | `ActivityService` 签到门槛校验与前端状态展示动态读取 `checkin_min_recharge`（默认 `100`） | 已确认：系统参数联动 |
| R5 | 彩票抽水比例联动 | `LotteryEngineService` 派奖抽水计算动态读取 `lottery_fee_rate`（默认 `0.02`，范围约束 `[0, 0.5)`） | 已确认：用户指定维持 `0.02` |
| R6 | C 端公开配置 | 新增免登录（或 H5 公开）接口 `GET /api/v1/h5/public/config`，返回 `siteName`、`minWithdrawAmount`、`safeDailyRate`、`checkinMinRecharge`、`lotteryFeeRate`；`h5-web` 启动/路由切换时动态设置 `document.title`（`<页面标题> - <siteName>`）并在提现/保险箱/签到页展示最新配置 | 已确认：C 端生效闭环 |

**不做**：不开放任意 `sys_config` 键名给 C 端全量查询（仅白名单输出 5 个公开字段，防止未来敏感配置泄露）。

---

## §2 现状

- `sys_config` 已在 `V6__init_system_refine.sql` 建表并预置 5 条数据；
- `FinanceWithdrawService` 未校验全局最低提现额；`SafeService` 硬编码 `0.0005`；`ActivityService` 硬编码 `200.00`；`LotteryEngineService` 硬编码 `0.02`；`h5-web` 静态写死标题 `皇冠黑金`。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 数值解析兜底与范围护栏 | 加 | `SysConfigQueryApi` 实现类 & 各业务调用方 | R1, R5 | 防止运营误填非法字符串或负数/超高抽水导致结算异常 |
| 公开接口白名单字段 | 加 | `H5PublicConfigController` | R6 | 避免把未来可能新增的内部/密钥类参数暴露到 C 端 |
| 本地缓存/Redis 缓存 | 不加 | `SysConfigQueryApi` | R1–R6 | 后台改完要求 C 端与结算立刻生效，单表主键/索引点查耗时极低 |

---

## §4 契约变动

- **新增 Flyway 迁移 `V7__align_lottery_fee_rate.sql`**：将预置的 `lottery_fee_rate` 从 `0.05` 对齐为 `0.02`（`UPDATE sys_config SET config_value = '0.02' WHERE config_key = 'lottery_fee_rate' AND config_value = '0.05'`）。
- **新增 C 端公开接口**：`GET /api/v1/h5/public/config`（`SecurityConfig` 放行 `permitAll`）
  - 响应：`{ siteName, minWithdrawAmount, safeDailyRate, checkinMinRecharge, lotteryFeeRate }`

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端参数联动与公开接口 | `SysConfigQueryApi` + 4 个业务模块改造 + `H5PublicConfigController` + 集成测试 | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 H5 C 端动态标题与配置展示 | `h5-web` 拉取 `/h5/public/config` 并动态更新标题与提现/保险箱提示 | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 打包重启与真机联调 | 重启 `8810` 并验证修改 `sys_config` 后 C 端实时生效 | `docs/dev-spec/**` | T1, T2 | B | HTTP 联调 + `code-reviewer` PASS |
