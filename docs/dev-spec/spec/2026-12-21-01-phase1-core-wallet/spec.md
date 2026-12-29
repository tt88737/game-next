---
spec_id: 2026-12-21-01-phase1-core-wallet
status: Implemented
risk_triggers: [funds, state]
tech_stack: [spring-cloud, mysql, redis, vue3-web]
depends_on: []
replaces:
replaced_by:
related_bugs: []
---

# Phase 1：核心底座、单轨 RBAC 与会员钱包充提闭环 Spec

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

**需求**：从 0 搭建 `game-next` 三端工程骨架（`backend` / `admin-web` / `h5-web`），落地单轨 RBAC 权限、会员认证、不可变钱包账变（Ledger）与充值/提现审核全闭环。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 成功标准 | 跑通「管理端登录/动态菜单 → H5 注册登录 → 后台人工加款/H5 充值下单 → 后台确认入账 → H5 绑卡提现 → 后台通过或驳回 → 双端钱包余额与 Ledger 流水一致」完整闭环 | 已确认：用户确认从 0 重构 |
| R2 | 成功标准 | 账实不变量：`finance_wallet.balance` 恒等于 `finance_wallet_ledger.delta` 累计；所有余额变动与流水落库、订单状态跃迁同事务原子提交，任一步失败整笔回滚 | 已推断：资金模块硬不变量 |
| R3 | 并发预期 | 同一充提订单并发审批或会员并发发起提现时，仅允许一次成功流转/扣款，其余请求返回业务拒绝提示，禁止超扣或重复入账 | 已推断：资金并发安全要求 |
| R4 | 失败后果 | 提现余额不足或剩余打码量 `> 0` 时直接拦截提示，余额与流水不变；后台驳回提现时原子退回冻结金额并写入退回流水 | 已推断：参考原业务风控基线 |
| R5 | 兼容与范围 | 全新架构与新库（`game_next`），不兼容旧系统 337 张表与 `singleConditionals`；时间字段统一 `DATETIME`（UTC 读写），金额统一 `DECIMAL(19,4)` | 已确认：Day 0 初始化方案 |

**不做**：本期暂不实现自研彩票引擎、三方游戏、代理返佣、VIP 洗码、活动商城与商业支付网关回调（留待 Phase 2–5 逐期扩展）。

---

## §2 现状

- `game-next/` 已完成 `z-init` 初始化，目前为零业务代码干净工作区。
- 旧系统 `D:\antigravity\opc\game` 的病灶已记录于 `docs/dev-explore/2026-12-21-legacy-baseline.md`，本期仅参考其核心业务语义，不复用任何代码或表结构。

---

## §3 决策与机制清单

### 决策点

| 决策点 | 结论 | 理由 |
|---|---|---|
| 后端工程形态 | `backend/` 下设 `platform-common`、`module-system`、`module-member`、`module-finance`、`app-bootstrap` | 边界清晰、单 Maven 聚合编译快速，避免过早拆微服务增加本地联调成本 |
| 资金提现冻结模型 | 发起提现时将 `balance` 原子转入 `frozen_balance`；通过时核销 `frozen_balance`；驳回时从 `frozen_balance` 退回 `balance` | 避免待审期间余额重复消费，且账变语义清晰可对账 |
| 统一接口协议 | 全站 REST `/api/v1/admin/**` 与 `/api/v1/h5/**`，统一 `Result<T>`（`code=0` 成功）与 `PageResult<T>`（扁平分页参数 `pageNo`/`pageSize`） | 彻底消除旧系统三轨前缀与非标条件构造器 |

### 机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 本地数据库事务 `@Transactional(rollbackFor = Exception.class)` | 加 | 钱包加减款、充值确认入账、提现发起与审理 | R2, R4 | 避免扣款或改单成功但流水未写入导致账实不符 |
| 条件更新 `WHERE status = 0` | 加 | `finance_recharge_order` 与 `finance_withdraw_order` 审批 | R3 | 两个管理员同时审批同一笔充提单时，仅影响行数为 1 的一方生效，防重复入账/重复退款 |
| 条件更新 `WHERE balance >= ?` | 加 | `finance_wallet` 提现扣减转冻结 | R3 | 会员并发点击两次提现时，防止可用余额被扣成负数 |
| 唯一索引 `uk_order_no` / `uk_ledger_no` / `uk_account` | 加 | 订单表、账变表、用户账号表 | R3 | 数据库层防止重复账号与重复单号写入 |
| Redis 分布式锁 | 不加 | 充提审批与钱包扣款 | R3 | 同库行级条件更新已完全防住并发交错，不引入多余基础设施复杂度 |
| 独立 Outbox 异步事件表 | 不加 | 充值入账 | R5 | Phase 1 无跨模块异步消费方（VIP/代理在 Phase 3 引入），不过度抽象 |

### 上线方式

常规本地初始化与 Flyway 迁移（`game_next` 独立数据库）。

---

## §4 契约变动（全新 Schema 与 API）

### 4.1 数据库表（Flyway `V1__init_phase1.sql`，`utf8mb4_0900_ai_ci`，金额 `DECIMAL(19,4)`，时间 `DATETIME`）
- **RBAC（5 表）**：`sys_user`、`sys_role`、`sys_menu`、`sys_user_role`、`sys_role_menu`
- **会员（2 表）**：`member_user`（`id`, `account` 唯一, `password_hash`, `nickname`, `status`, `create_time`）、`member_bank_card`（`id`, `user_id`, `bank_name`, `account_name`, `card_no`, `ifsc_code`, `is_default`）
- **财务（4 表）**：
  - `finance_wallet`：`user_id` (PK), `balance`, `frozen_balance`, `required_turnover`, `update_time`
  - `finance_wallet_ledger`：`id`, `ledger_no` (UK), `user_id`, `biz_type`, `biz_order_no`, `delta`, `balance_before`, `balance_after`, `remark`, `create_time`
  - `finance_recharge_order`：`id`, `order_no` (UK), `user_id`, `amount`, `channel_name`, `status` (0待确认/1已入账/2已驳回), `audit_by`, `audit_time`, `remark`, `create_time`
  - `finance_withdraw_order`：`id`, `order_no` (UK), `user_id`, `bank_card_id`, `bank_snapshot_json`, `amount`, `status` (0待审核/1已通过/2已驳回), `audit_by`, `audit_time`, `remark`, `create_time`

### 4.2 核心 API（`/api/v1/**`）
- **管理端（`/api/v1/admin/**`）**：
  - `POST /auth/login`、`GET /auth/menus`、`GET /system/users`、`POST /system/users`、`GET /system/roles`
  - `GET /member/page`、`POST /finance/manual-adjust`（人工加减款）
  - `GET /finance/recharge/page`、`POST /finance/recharge/{id}/approve`、`POST /finance/recharge/{id}/reject`
  - `GET /finance/withdraw/page`、`POST /finance/withdraw/{id}/approve`、`POST /finance/withdraw/{id}/reject`
  - `GET /finance/ledger/page`
- **H5 端（`/api/v1/h5/**`）**：
  - `POST /auth/register`、`POST /auth/login`、`GET /member/profile`
  - `GET /finance/wallet`、`GET /finance/ledger/page`
  - `GET /finance/bank-cards`、`POST /finance/bank-cards`
  - `POST /finance/recharge`、`GET /finance/recharge/page`
  - `POST /finance/withdraw`、`GET /finance/withdraw/page`

---

## §5 风险与回滚

- **风险**：全新库与原库 `game_platform` 独立，无存量数据破坏风险；需确保本地 MySQL 创建独立 `game_next` 库并配置独立端口（如后端 `8810`，Admin `3335`，H5 `5175`）避免与原系统冲突。
- **回滚**：删除 `game_next` 库与对应目录即可完整回退。

---

## §6 流程与状态

### 提现订单状态转移表

| 当前状态 | 触发动作 | 目标状态 | 非法流转处理 |
|---|---|---|---|
| `0 (待审核)` | 管理员审核通过 | `1 (已通过)` | 核销 `frozen_balance` |
| `0 (待审核)` | 管理员审核驳回 | `2 (已驳回)` | `frozen_balance` 退回 `balance` 并写退回流水 |
| `1 / 2 (终态)` | 任意审批请求 | 不变更 | `WHERE status = 0` 未命中，返回 `订单已处理，请勿重复操作` |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端底座与核心业务（`deep-coder`） | `backend/` 多模块工程、Flyway V1、RBAC、会员、钱包 Ledger 与充提审核 + 集成测试 | `backend/**` | 无 | A | `mvn test` 全过（含并发防超扣/防重审/Ledger 守恒断言） |
| T2 管理后台骨架与页面（`standard-coder`） | `admin-web/`（登录、动态菜单、会员管理、充提审核、账变流水） | `admin-web/**` | 无（按 §4 契约） | A | `pnpm build` 通过，无硬编码密钥/动态拼接 |
| T3 H5 端骨架与页面（`standard-coder`） | `h5-web/`（注册登录、黑金首页壳、钱包与充提、绑卡、账变明细） | `h5-web/**` | 无（按 §4 契约） | A | `pnpm build` 通过，桌面与移动端视口均正常渲染 |
| T4 集成与端到端验收 | 三端联调启动并跑通 §8 全部用例 | `docs/dev-spec/**` | T1, T2, T3 | B | 全部用例通过并完成跨模型收口审查 |

---

## §8 验收与执行入口

### 验收用例
1. **后台动态 RBAC（R1）**：管理员登录 `/api/v1/admin/auth/login` → 获取动态菜单并查询会员列表，返回 HTTP 200。
2. **充值入账闭环（R1, R2, R3）**：H5 注册登录 → 发起充值 `100.00` → 后台审核通过 → 余额增加 `100.00` 且 Ledger 生成 `+100.00` 流水；并发二次审批同一订单被拦截。
3. **提现审批与驳回退回闭环（R1, R2, R3, R4）**：H5 绑卡后发起两笔提现（`30.00` 与 `20.00`）→ 可用余额扣减 `50.00`、冻结 `50.00` → 第一笔审批通过核销冻结；第二笔驳回后退回可用 `20.00` 并写退回流水；余额超限提现直接拦截。
4. **H5 与管理后台 UI（R1, R5）**：PC 与移动端视口访问 H5 无 `font-size: 0` 崩溃，后台无 `singleConditionals` 黑魔法。

### 执行入口
- **项目根**：`D:\antigravity\opc\game-next`
- **必跑命令**：`mvn test`（`backend/`）、`pnpm build`（`admin-web/` 与 `h5-web/`）
- **端口规划（与原 `game` 隔离并行）**：后端 `8810`、管理后台 `3335`、H5 `5175`、数据库 `game_next`
