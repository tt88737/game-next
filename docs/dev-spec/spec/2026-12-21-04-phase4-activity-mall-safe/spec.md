---
spec_id: 2026-12-21-04-phase4-activity-mall-safe
status: Implemented
risk_triggers: [funds, state]
tech_stack: [spring-cloud, mysql, redis, vue3-web]
depends_on: [2026-12-21-01-phase1-core-wallet, 2026-12-21-02-phase2-lottery-game, 2026-12-21-03-phase3-agent-vip-wash]
replaces:
replaced_by:
related_bugs: []
---

# Phase 4：统一活动引擎、积分商城/夺宝与保险箱 Spec

## 状态

- [x] spec 已确认（2026-12-21）
- [x] 执行完成（T1/T2/T3 + 主会话全闭环联调验收 / 2026-12-21）
- [x] 收口审查通过（独立审查员二轮复审 PASS / 2026-12-21）
- [x] 已归档（2026-12-21）

## Patches

| # | 日期 | 摘要 | 文件 |
|---|---|---|---|

---

## §1 需求与业务规则

**需求**：基于前 3 期底座，从 0 重构每日签到、首充礼包、幸运大转盘、新会员礼包、锦标赛、积分商城/夺宝与保险箱，以统一精简表取代原系统 70+ 张膨胀表。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 成功标准 | **活动中心**：① 每日签到（7天阶梯 `10/20/30/50/80/120/288`，校验当日已审充值 ≥ `200`）；② 首充礼包（4档 `200/1000/5000/10000 -> 28/88/388/888`，终身1次）；③ 幸运大转盘（每日免费1次，8格权重抽奖）；④ 新会员礼包（3档累计有效投注 `500/2000/10000 -> 18/58/188`，申请→后台审核→领取）；⑤ 锦标赛（后台建赛→H5报名→下注实时累计流水重算排名） | 已确认：提取自原系统 `module-activity` |
| R2 | 成功标准 | **积分商城与夺宝**：积分由有效投注实时累计（`1元=1分`）或后台调分；支持商品兑换（扣库存与积分，后台发货 `0->1`）与夺宝购票（扣积分生成连续票号，满 `task_num` 立即按 `preset_code` 或随机开奖并派发奖金） | 已确认：提取自 `ScoreMallH5Service` |
| R3 | 成功标准 | **保险箱**：支持主钱包与保险箱双向互转（转入 `>= 10.00`）；支持日结利息派发（`balance * 0.0005` 向下取整 2 位，按日幂等入主钱包）。所有现金奖励（签到/首充/转盘/新会员/夺宝/利息）统一经 `WalletMutationApi.creditBonus` 入主钱包并加 `1x` 打码，账实同事务提交 | 已推断：资金模块硬不变量 |
| R4 | 并发与失败 | 并发领奖、重复审核、超库存兑换、夺宝超卖或重复开奖、余额不足转入/转出均由唯一约束或原子条件更新（`WHERE status = ?` / `WHERE stock >= ?` / `WHERE score >= ?`）严格拦截，不发生负库存/负积分/双花 | 已推断：参考原系统并发安全要求 |
| R5 | 兼容与范围 | 全新 10 张精简表，暂不实现运营汇总日报表与工单/公告站内信（留待 Phase 5） | 已确认：分期规划 |

**不做**：不实现平台运营汇总日报表、工单与站内信（Phase 5 实现）。

---

## §2 现状

- `game-next` Phase 1–3 已归档运行；`WalletMutationApi.creditBonus`、`BetSettledEvent`、`FinanceWalletMapper` 已就绪。

---

## §3 决策与机制清单

### 决策点

| 决策点 | 结论 | 理由 |
|---|---|---|
| 保险箱归属 | 归属 `module-finance` | 与主钱包同库同域，主钱包与保险箱互转可直接共享单本地事务保证原子性 |
| 活动与商城归属 | 新建 `module-activity` 子模块，通过 `WalletQueryApi`、`WalletMutationApi`、`GameStatsQueryApi` 跨模块交互 | 保持领域边界清晰，不直连他域 Mapper |
| 积分获取方式 | 监听 `BetSettledEvent`（复用 `member_event_consume_log` 或独立 `ACT_SCORE` 幂等键）实时按 `1元=1分` 入账，同时支持后台调分 | 测试与运营体验即时可见，不强依赖 T+1 凌晨定时任务 |

### 机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 本地事务 `@Transactional(rollbackFor = Exception.class)` | 加 | 保险箱互转/结息、活动领奖、兑换、夺宝开奖 | R3 | 防止扣主钱包未加保险箱、扣积分未建单、夺宝开奖状态已改但未派奖 |
| 条件更新 `WHERE status = ?` / `WHERE stock >= ?` / `WHERE score >= ?` / `WHERE sold_num + ? <= task_num` | 加 | 新会员审核/领取、兑换、夺宝购票与开奖抢占、保险箱转出 | R4 | 并发下防超库存、超卖夺宝票、重复审核发货、重复开奖 |
| 唯一索引 `uk_user_act_period` / `uk_user_gear` / `uk_champ_user` / `uk_safe_biz_no` | 加 | 签到/首充/转盘/新会员礼包/锦标赛/保险箱结息 | R3, R4 | 防同一天重复签到/转盘、重复领首充、重复日结息 |
| `AFTER_COMMIT` + `REQUIRES_NEW` 监听 `BetSettledEvent` | 加 | `ActivityEventListener`（锦标赛流水 + 商城积分） | R1, R2 | 下注主事务提交后异步解耦累加，配消费幂等防重 |
| Redis 分布式锁 | 不加 | 夺宝开奖与库存扣减 | R4 | 数据库条件更新与唯一键已完全防住并发交错 |

### 上线方式

Flyway `V4__init_phase4_activity_mall_safe.sql` 自动迁移 + 新增后台菜单（`活动与商城`、`保险箱记录`）。

---

## §4 契约变动（Flyway `V4__init_phase4_activity_mall_safe.sql` 与 REST `/api/v1/**`）

### 4.1 数据库表（11 张表，`utf8mb4_0900_ai_ci`，金额 `DECIMAL(19,4)`，时间 `DATETIME`）
- **保险箱（`module-finance`，2 表）**：`finance_safe_account`、`finance_safe_record`（UK: `uk_safe_biz_no`）
- **活动（`module-activity`，5 表）**：`act_reward_claim`（UK: `uk_user_act_period`）、`act_new_user_gift`（UK: `uk_user_gear`）、`act_championship`、`act_championship_entry`（UK: `uk_champ_user`）、`act_event_consume_log`（UK: `uk_act_consumer_event`）
- **积分商城与夺宝（`module-activity`，3 表）**：`mall_score_account`、`mall_score_ledger`、`mall_product`（`kind`: `1实物兑换`/`2夺宝活动`）、`mall_order`（`order_no` UK）（注：共 4 张商城表，连同上面 6 张共 10 张表）。

### 4.2 核心 API（`/api/v1/**`）
- **保险箱**：
  - H5（`/api/v1/h5/safe/**`）：`GET /info`、`POST /transfer-in`、`POST /transfer-out`、`GET /records`
  - Admin（`/api/v1/admin/safe/**`）：`GET /records`、`POST /settle-interest`（手动触发当日结息）
- **活动与商城 H5（`/api/v1/h5/activity/**` & `/api/v1/h5/mall/**`）**：
  - 签到：`GET /check-in/info`、`POST /check-in/claim`
  - 首充：`GET /first-recharge/info`、`POST /first-recharge/claim`
  - 大转盘：`GET /turntable/info`、`POST /turntable/spin`
  - 新会员礼包：`GET /new-user/list`、`POST /new-user/apply`、`POST /new-user/claim`
  - 锦标赛：`GET /championship/list`、`POST /championship/{id}/apply`、`GET /championship/{id}/ranks`
  - 积分商城与夺宝：`GET /mall/account`、`GET /mall/products`、`POST /mall/exchange`、`POST /mall/raffle/buy`、`GET /mall/orders`
- **活动与商城 Admin（`/api/v1/admin/activity/**` & `/api/v1/admin/mall/**`）**：
  - `GET /check-in/records`
  - `GET /new-user/records`、`POST /new-user/{id}/pass`、`POST /new-user/{id}/reject`
  - `GET /championship/list`、`POST /championship/create`
  - `GET /mall/products`、`POST /mall/products/create`、`GET /mall/orders`、`POST /mall/orders/{id}/ship`

---

## §5 风险与回滚

- **风险**：新模块独立，无存量影响。
- **回滚**：回退 V4 表与菜单记录即可。

---

## §6 流程与状态

- **新会员礼包**：`2(审核中) -> 3(待领取) / 4(已拒绝)`；`3 -> 5(已领取)`。
- **夺宝商品**：`0(进行中) -> 1(已开奖)`（当 `sold_num == task_num` 触发）。
- **兑换订单**：`0(待发货) -> 1(已发货)`。

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端保险箱、活动引擎与商城夺宝（`deep-coder`） | `platform-common` 扩展、`module-finance` 保险箱、新增 `module-activity`、`V4` + `Phase4IntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过（含签到/首充/转盘/新会员/锦标赛/夺宝5/5开奖/保险箱互转结息/防重） |
| T2 管理后台活动、商城与保险箱页（`standard-coder`） | `admin-web/`（签到记录、新会员审核、锦标赛创建、商城商品与发货、保险箱记录与结息） | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 端活动中心、商城夺宝与保险箱页（`standard-coder`） | `h5-web/`（活动中心整合页/签到/转盘/新会员/锦标赛、积分商城与夺宝页、保险箱页） | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 集成与全闭环联调验收 | 三端重启联调并跑通 §8 全部用例 | `docs/dev-spec/**` | T1, T2, T3 | B | 全部用例通过并完成跨模型收口审查 |

---

## §8 验收与执行入口

### 验收用例
1. **保险箱闭环（R3, R4）**：主钱包转入 `100.00` 至保险箱 → 触发日结利息入主钱包（`+0.05`）→ 二次日结幂等不重发 → 转出 `50.00` 回主钱包。
2. **签到/首充/转盘/新会员礼包/锦标赛（R1, R3, R4）**：满足充值与投注门槛后，依次跑通签到（`+10.00`）、首充（`+28.00`）、转盘抽奖、新会员申请→后台审核→领取（`+18.00`）、锦标赛报名→下注实时更新排名，所有二次操作均拦截。
3. **积分商城兑换与夺宝 5/5 自动开奖（R2, R4）**：实物兑换扣分扣库→后台发货；夺宝购齐 `5/5` 票自动触发开奖并派发奖金至主钱包，第 6 票超卖被拦截。

### 执行入口
- **项目根**：`D:\antigravity\opc\game-next`
- **必跑命令**：`mvn test`（`backend/`）、`pnpm typecheck && pnpm build`（`admin-web/` 与 `h5-web/`）
