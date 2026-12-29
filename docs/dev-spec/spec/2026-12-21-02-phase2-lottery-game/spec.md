---
spec_id: 2026-12-21-02-phase2-lottery-game
status: Implemented
risk_triggers: [funds, state]
tech_stack: [spring-cloud, mysql, redis, vue3-web]
depends_on: [2026-12-21-01-phase1-core-wallet]
replaces:
replaced_by:
related_bugs: []
---

# Phase 2：统一自研彩票引擎与三方模拟游戏大厅 Spec

## 状态

- [x] spec 已确认（2026-12-21）
- [x] 执行完成（T1/T2/T3 + 主会话联调验收 / 2026-12-21）
- [x] 收口审查通过（独立审查员复审 PASS / 2026-12-21）
- [x] 已归档（2026-12-21）

## Patches

| # | 日期 | 摘要 | 文件 |
|---|---|---|---|

---

## §1 需求与业务规则

**需求**：基于 Phase 1 底座与钱包账变引擎，从 0 设计统一的四大自研彩种（WinGo / TrxWinGo / 5D / K3）开奖结算引擎与三方游戏大厅/本地模拟试玩闭环，彻底废除按彩种拆表与硬编码散落逻辑。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 成功标准 | 统一引擎覆盖 WinGo（30s/1/3/5/10Min）、TrxWinGo（1/3/5/10Min）、5D（1/3/5/10Min）、K3（1/3/5/10Min）自动生成期号、提前 5s 封盘、到点自动开奖结算；后台可预设开奖号（`presetResult`）、查看注单与期号；H5 可真实下注、查看走势与「我的注单」，中奖自动派奖并入 Ledger 流水 | 已确认：提取自原业务（`LotteryEngineService`） |
| R2 | 成功标准 | 账实与抽水不变量：下单时按 `2%` 抽水（`fee = betAmount * 0.02`，`realBetAmount = betAmount - fee`），扣减可用余额 `betAmount` 并原子扣减 `required_turnover`（最少减至 0）；中奖派奖 `winAmount = realBetAmount * 生效赔率`，写入 `finance_wallet_ledger`；所有账变与注单状态同事务提交 | 已推断：沿用原系统抽水与打码规则 |
| R3 | 并发预期 | 期号开奖抢占（`status: 0/1 -> 2`）、单笔注单结算（`status: 0 -> 1/2`）及三方模拟局内结算（`roundOrderNo` 唯一）在并发或任务重跑时仅允许生效一次，禁止重复派奖或超扣 | 已推断：资金并发安全要求 |
| R4 | 失败后果 | 封盘后（距开奖 `< 5s`）或余额不足时下注直接拒绝，余额与打码量不变；三方模拟游戏维护中禁止进入；TrxWinGo 外部区块不可达时自动降级 `SecureRandom` 生成 64 位模拟区块哈希兜底，不阻塞开奖 | 已推断：参考原系统边界容错 |
| R5 | 兼容与范围 | 全新统一表（4 张表），不拆彩种表；三方商业游戏商无真实密钥，统一走本地 `GameSim` 试玩闭环；暂不实现代理返佣/VIP/洗码事件消费（留待 Phase 3） | 已确认：按 Phase 2 范围切分 |

**不做**：不接入外部商业三方游戏商密钥；不实现代理返佣、VIP 经验与洗码池累加（Phase 3 接入）。

---

## §2 现状

- `game-next` Phase 1 已归档，`platform-common`、`module-system`、`module-member`、`module-finance`、`app-bootstrap` 已运行于 `8810` 端口，`admin-web`（`3335`）与 `h5-web`（`5175`）已就绪。
- 跨模块通信已确立规范：只准通过 `platform-common` 中的接口契约调用 `module-finance`，禁止跨模块直连 `Mapper`。

---

## §3 决策与机制清单

### 决策点

| 决策点 | 结论 | 理由 |
|---|---|---|
| 彩票数据模型 | 四大彩种统一共用 `game_lottery_issue` 与 `game_lottery_bet` 两张表 | 消除原系统 4 套重复彩种表与 4 套重复后台页面 |
| 跨模块钱包扣派奖 | 在 `platform-common` 新增 `WalletMutationApi`（`deductForBet`、`creditForWin`），由 `module-finance` 实现 | 维持模块单向依赖红线，确保 Ledger 与 `required_turnover` 扣减仍在 `module-finance` 内聚 |
| 定时开奖与本地模拟 | `module-game` 内置 `@Scheduled(fixedDelay = 1000)` 驱动期号生成/封盘/开奖；H5 端三方试玩统一内嵌本地 `GameSim`（`roundOrderNo` 幂等） | 单实例即可稳定跑通全彩种与三方试玩，无外部依赖阻塞 |

### 机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 本地数据库事务 `@Transactional(rollbackFor = Exception.class)` | 加 | 下注扣款写单、单期批量结算派奖、GameSim 局内结算 | R2 | 避免扣了钱没生成注单或改了中奖状态没入账 Ledger |
| 条件更新 `WHERE status IN (0, 1)` / `WHERE status = 0` | 加 | 期号开奖抢占、逐单结算状态跃迁、钱包 `balance >= ?` 扣款 | R3 | 防止定时任务或并发请求重复结算同一期号/同一注单导致双倍派奖 |
| 唯一索引 `uk_room_issue` / `uk_order_no` / `uk_round_order_no` | 加 | `game_lottery_issue`、`game_lottery_bet`、`game_third_round` | R3 | 数据库层防止重复开期、重复注单与重复三方局结算 |
| Redis 分布式锁 | 不加 | 彩票开奖调度与下单 | R3 | 单实例 + 数据库状态机条件更新已足够防重，不引入额外基础设施复杂度 |

### 上线方式

Flyway `V2__init_phase2_game.sql` 自动增量迁移 + 新增 2 个后台菜单（`彩票期号管理`、`彩票注单记录`）。

---

## §4 契约变动（Flyway `V2__init_phase2_game.sql` 与 REST `/api/v1/**`）

### 4.1 数据库表（4 张统一表，`utf8mb4_0900_ai_ci`，金额 `DECIMAL(19,4)`，时间 `DATETIME`）
- `game_lottery_issue`：`id`, `game_kind`, `room_code`, `issue_no`, `status` (0开盘/1封盘/2已开奖), `preset_result`, `draw_result`, `draw_detail_json`, `open_time`, `close_time`, `draw_time`（UK: `uk_room_issue`）
- `game_lottery_bet`：`id`, `order_no` (UK), `user_id`, `game_kind`, `room_code`, `issue_no`, `play_code`, `bet_content`, `bet_amount`, `fee_amount`, `real_bet_amount`, `odds`, `win_amount`, `status` (0待开奖/1已中奖/2未中奖), `create_time`, `settle_time`
- `game_third_catalog`：`id`, `game_code` (UK), `provider_code`, `category_code`, `game_name`, `cover_url`, `status` (1正常/0维护), `sort_order`（含种子游戏：Aviator / Fortune Tiger / Mines / Crash 等）
- `game_third_round`：`id`, `round_order_no` (UK), `user_id`, `game_code`, `provider_code`, `bet_amount`, `win_amount`, `outcome`, `status` (1已结算), `create_time`

### 4.2 核心 API（`/api/v1/**`）
- **H5 端（`/api/v1/h5/game/**`）**：
  - `GET /lottery/current?roomCode=101`（返回当前期号、倒计时秒数、封盘状态、近 10 期开奖记录）
  - `GET /lottery/history?roomCode=101&pageNo=1&pageSize=10`（开奖走势分页）
  - `POST /lottery/bet`（`{ roomCode, issueNo, playCode, betContent, betAmount }`）
  - `GET /lottery/my-bets?gameKind=&pageNo=1&pageSize=10`（我的注单分页）
  - `GET /third/catalog?categoryCode=&keyword=`（三方游戏大厅列表）
  - `POST /third/sim-round`（`{ roundOrderNo, gameCode, betAmount, outcome }` 本地试玩局内下注结算，1.80x 赔率，支持 `RANDOM`/`WIN`/`LOSE`）
  - `GET /third/my-rounds?pageNo=1&pageSize=10`
- **管理端（`/api/v1/admin/game/**`）**：
  - `GET /lottery/issues?gameKind=&roomCode=&pageNo=1&pageSize=20`
  - `POST /lottery/issues/{id}/preset`（`{ presetResult }` 设置预设开奖号）
  - `POST /lottery/issues/{id}/draw-now`（立即触发人工开奖结算，方便运营测试与补开奖）
  - `GET /lottery/bets?gameKind=&memberAccount=&issueNo=&pageNo=1&pageSize=20`
  - `GET /third/catalog`、`POST /third/catalog/{id}/status`（切换正常/维护）

---

## §5 风险与回滚

- **风险**：新模块独立，无历史数据影响；`module-game` 通过 `WalletMutationApi` 调用 `module-finance`，需保证扣除下注款与写注单在同一本地事务传播（`REQUIRED`）下。
- **回滚**：停止调度并回退 V2 迁移表即可。

---

## §6 流程与状态

### 期号状态转移表

| 当前状态 | 触发动作 | 目标状态 | 非法流转处理 |
|---|---|---|---|
| `0 (开盘)` | 距开奖 ≤ 5s | `1 (封盘)` | 封盘后禁止下单，返回 `当前期号已封盘` |
| `0/1` | 到点开奖或后台 `draw-now` | `2 (已开奖)` | `WHERE status IN (0, 1)` 未命中则跳过，不重复结算 |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端统一彩票与试玩引擎（`deep-coder`） | `platform-common`（`WalletMutationApi`）、`module-finance` 实现、`module-game`、Flyway V2 + 集成测试 | `backend/**` | 无 | A | `mvn test` 全过（含四大彩种开奖结算、预设开奖、打码扣减、并发防重结与 GameSim） |
| T2 管理后台游戏管理页（`standard-coder`） | `admin-web/`（期号管理+预设开奖/立即开奖、统一注单查询、三方游戏目录开关） | `admin-web/**` | 无（按 §4 契约） | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 端四大彩种与游戏大厅页（`standard-coder`） | `h5-web/`（首页游戏大厅、统一彩票投注页支持 WinGo/TrxWinGo/5D/K3 切换与倒计时/走势/我的注单、GameSim 试玩弹窗） | `h5-web/**` | 无（按 §4 契约） | A | `pnpm typecheck && pnpm build` 通过 |
| T4 集成与真实闭环验收 | 三端重启联调并跑通 §8 全部用例 | `docs/dev-spec/**` | T1, T2, T3 | B | 全部用例通过并完成跨模型收口审查 |

---

## §8 验收与执行入口

### 验收用例
1. **四大彩种开奖规则与预设开奖（R1, R2, R3）**：WinGo / TrxWinGo / 5D / K3 均可自动生成期号并下单（扣 `betAmount`、生成 `2%` 抽水、扣减 `required_turnover`）；后台设置 `presetResult` 后触发开奖，中奖注单按 `realBetAmount * 赔率` 自动入账 Ledger，并发二次开奖不重复派奖。
2. **封盘与余额不足边界（R4）**：封盘期下单拦截，余额不足下单拦截。
3. **三方游戏大厅与 GameSim（R1, R3, R4）**：H5 大厅展示游戏列表，点击进入试玩并提交 `sim-round` 结算入账；相同 `roundOrderNo` 幂等拦截；后台设为维护状态后禁止进入。

### 执行入口
- **项目根**：`D:\antigravity\opc\game-next`
- **必跑命令**：`mvn test`（`backend/`）、`pnpm typecheck && pnpm build`（`admin-web/` 与 `h5-web/`）
