---
spec_id: 2026-12-21-03-phase3-agent-vip-wash
status: Implemented
risk_triggers: [funds, state]
tech_stack: [spring-cloud, mysql, redis, vue3-web]
depends_on: [2026-12-21-01-phase1-core-wallet, 2026-12-21-02-phase2-lottery-game]
replaces:
replaced_by:
related_bugs: []
---

# Phase 3：代理裂变返佣、VIP 成长礼金与会员洗码池 Spec

## 状态

- [x] spec 已确认（2026-12-21）
- [x] 执行完成（T1/T2/T3 + 主会话跨账号联调验收 / 2026-12-21）
- [x] 收口审查通过（独立审查员复审 PASS / 2026-12-21）
- [x] 已归档（2026-12-21）

## Patches

| # | 日期 | 摘要 | 文件 |
|---|---|---|---|

---

## §1 需求与业务规则

**需求**：在 `game-next` 上从 0 构建事件驱动的代理 1~6 级裂变返佣、VIP 0~10 经验晋级与礼金体系、会员洗码池，彻底废除老系统 `user_agent` 80 字段宽表及三套割裂返佣表。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 成功标准 | 支持 H5 注册时填写邀请码建立 1~6 级代理关系；下级在 Phase 2 任意彩票或 `GameSim` 下注结算后，实时触发：① 为 1~6 级上级累加返佣钱包（比例 `0.60%/0.30%/0.20%/0.15%/0.10%/0.05%`）；② 为下注/充值会员累加 VIP 经验（投注 `1元=1`、充值 `1元=10`）并自动只升不降升级；③ 按当前 VIP 洗码率（`0.10%~1.00%`）累加会员洗码池 | 已确认：提取自原系统 `AgentRebateService`/`VipService`/`WashService` |
| R2 | 成功标准 | 账实不变量：会员在 H5 领取返佣（无最低门槛）、VIP 礼金（升级/周/月）或手动洗码（最低门槛 `1.00`）时，资金统一通过 `WalletMutationApi.creditBonus` 入账主钱包、同步增加 `1x` 打码量（`required_turnover`）并写入 `finance_wallet_ledger`，同事务原子提交 | 已推断：资金模块硬不变量 |
| R3 | 并发预期 | 返佣一键全领、手动洗码清零、VIP 升级/周/月礼金领取及事件消费在并发或重复提交时仅允许成功一次；二次领取返回明确业务提示，严禁双花 | 已推断：资金幂等要求 |
| R4 | 失败后果 | 邀请码不存在时注册报错提示；未达洗码最低门槛（`1.00`）、可领返佣为 `0` 或未达对应 VIP 等级时点击领取明确提示拦截，余额与打码量不变 | 已推断：参考原系统边界容错 |
| R5 | 兼容与范围 | `member_user` 增量加 `invite_code`/`parent_id`/`vip_level`/`vip_exp`；暂不实现活动中心（签到/转盘/夺宝）与聚合报表（留待 Phase 4–5） | 已确认：分期规划 |

**不做**：不实现独立 MQ 中间件；暂不实现活动中心、积分商城与运营日报表（Phase 4–5 实现）。

---

## §2 现状

- `game-next` Phase 1 & Phase 2 已归档运行；`module-game` 在 `LotteryEngineService` 与 `ThirdGameService` 结算落库后可直接发布 Spring 领域事件，`module-finance` 在 `FinanceRechargeService.approve` 落库后可发布充值事件。

---

## §3 决策与机制清单

### 决策点

| 决策点 | 结论 | 理由 |
|---|---|---|
| 跨模块事件解耦 | 在 `platform-common` 定义 `BetSettledEvent` 与 `RechargeApprovedEvent`，`module-member` 用 `@TransactionalEventListener(AFTER_COMMIT)` + `REQUIRES_NEW` 消费 | 保持模块单向依赖，避免投注/充值主事务被成长/返佣写入拖慢或意外回滚 |
| 奖励入账统一出口 | `WalletMutationApi` 新增 `creditBonus(userId, bizType, orderNo, amount, turnoverMultiple, remark)` 由 `module-finance` 实现 | 统一收口 Ledger 账变与打码量累加，消除多处改钱包的不一致风险 |

### 机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 事务提交后监听 + `REQUIRES_NEW` + 幂等表 `member_event_consume_log` | 加 | `MemberGrowthEventListener` | R1, R3 | 主事务提交后再算返佣/VIP/洗码，配合 `(consumer, event_key)` 唯一索引防重投重复累计 |
| 条件更新 `WHERE pending_amount > 0` / `WHERE pending_bet_amount >= ?` | 加 | 返佣一键全领、手动洗码清零 | R3 | 并发点击两次领取时，仅第一个事务影响行数为 1，防双花 |
| 唯一索引 `uk_vip_reward (user_id, reward_type, level_id, period_key)` | 加 | `member_vip_reward_record` | R3 | 并发领取同一升级奖/周俸/月俸时，数据库唯一约束直接防重 |
| 本地事务 `@Transactional(rollbackFor = Exception.class)` | 加 | 返佣/洗码/VIP 领奖与钱包 `creditBonus` | R2 | 防止状态置已领或清零后加款写流水失败导致资产丢失 |
| 外置 MQ / Redis 分布式锁 | 不加 | 事件消费与领奖 | R3, R5 | 同库事务事件 + 数据库唯一键/条件更新已完全防重，不引入多余基础设施 |

### 上线方式

Flyway `V3__init_phase3_growth.sql` 自动迁移 + 新增后台菜单（`代理返佣记录`、`VIP成长配置与日志`、`洗码记录`）。

---

## §4 契约变动（Flyway `V3__init_phase3_growth.sql` 与 REST `/api/v1/**`）

### 4.1 数据库表变动（`utf8mb4_0900_ai_ci`，金额 `DECIMAL(19,4)`，时间 `DATETIME`）
- 修改 `member_user`：新增 `invite_code` (VARCHAR(16) UK), `parent_id` (BIGINT, 默认 0), `vip_level` (INT, 默认 0), `vip_exp` (BIGINT, 默认 0)。
- 新增表：`member_agent_relation`（`user_id`, `ancestor_id`, `distance` 1~6，PK `(user_id, ancestor_id)`）、`member_rebate_wallet`、`member_rebate_record`、`member_vip_config`（预置 VIP0~10）、`member_vip_reward_record`（UK: `uk_vip_reward`）、`member_vip_log`、`member_wash_pool`、`member_wash_record`、`member_event_consume_log`（UK: `uk_consumer_event`）。

### 4.2 核心 API（`/api/v1/**`）
- **H5 端（`/api/v1/h5/growth/**` 及注册兼容）**：
  - `POST /api/v1/h5/auth/register`：支持可选 `inviteCode` 建立 1~6 级闭包关系并自动生成本人 `inviteCode`；
  - `GET /promotion/overview`（我的邀请码、直属/团队人数、待领返佣、累计返佣）、`GET /promotion/team`（下级列表分页）、`POST /promotion/claim-rebate`（一键全领返佣）；
  - `GET /vip/overview`（当前等级、当前经验、VIP0~10 列表与各升级/周/月礼金可领状态）、`POST /vip/claim-reward`（`{ rewardType: 'UPGRADE'|'WEEKLY'|'MONTHLY', levelId }`）；
  - `GET /wash/info`（待洗码投注额、洗码比例、预计返水、最低门槛 `1.00`）、`POST /wash/claim`（手动洗码领取）。
- **管理端（`/api/v1/admin/growth/**`）**：
  - `GET /rebate/records`（返佣明细分页）
  - `GET /vip/configs`、`GET /vip/logs`（VIP 升级日志分页）
  - `GET /wash/records`（洗码领取记录分页）

---

## §5 风险与回滚

- **风险**：`V3` 为已存在用户补充 `invite_code` 时需保证唯一（可用 `UPPER(SUBSTRING(MD5(CONCAT('U', id)), 1, 8))`）。
- **回滚**：回退新增表与菜单记录即可。

---

## §6 流程与状态

不涉及复杂多分支新状态机（返佣/洗码/VIP 领奖均为 `0待领 -> 1已领` 单向原子条件更新）。

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端成长与返佣引擎（`deep-coder`） | `platform-common`（事件与 `creditBonus`）、`module-finance`、`module-game`（发事件）、`module-member`（代理/VIP/洗码）+ `V3` + 集成测试 | `backend/**` | 无 | A | `mvn test` 全过（跨账号下注触发返佣/VIP/洗码、各自领取与并发防重） |
| T2 管理后台成长核查页（`standard-coder`） | `admin-web/`（返佣记录、VIP 配置与日志、洗码记录 3 个页面及菜单路由） | `admin-web/**` | 无（按 §4 契约） | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 端推广/VIP/洗码页（`standard-coder`） | `h5-web/`（推广返佣页、VIP 等级与礼金页、洗码页、注册邀请码输入 + 首页/个人中心入口打通） | `h5-web/**` | 无（按 §4 契约） | A | `pnpm typecheck && pnpm build` 通过 |
| T4 集成与跨账号全链路验收 | 三端重启联调并跑通 §8 全部用例 | `docs/dev-spec/**` | T1, T2, T3 | B | 全部用例通过并完成跨模型收口审查 |

---

## §8 验收与执行入口

### 验收用例
1. **跨账号代理返佣（R1, R2, R3）**：账号 A 注册得邀请码 → 账号 B 带邀请码注册绑定 → B 充值 `1000` 并下单彩票/GameSim `1000` 结算 → A 查得待领返佣 `6.00` 并一键领取入账加 `1x` 打码；二次领取拦截。
2. **VIP 自动升级与防重领（R1, R2, R3）**：B 充值+投注累计经验达到 VIP2（`5000+`），自动升级并写 `member_vip_log`；B 领取 VIP1/VIP2 升级礼金（`18 + 38`）及周/月俸，重复领取被唯一索引拦截。
3. **洗码池累计与门槛校验（R1, R2, R4）**：B 有效投注累计洗码达标（`>= 1.00`）后点击手动洗码入账并清零；未达门槛时拦截提示。

### 执行入口
- **项目根**：`D:\antigravity\opc\game-next`
- **必跑命令**：`mvn test`（`backend/`）、`pnpm typecheck && pnpm build`（`admin-web/` 与 `h5-web/`）
