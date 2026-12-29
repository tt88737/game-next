---
spec_id: 2026-12-21-05-phase5-report-ops
status: Implemented
risk_triggers: [state]
tech_stack: [spring-cloud, mysql, redis, vue3-web]
depends_on: [2026-12-21-01-phase1-core-wallet, 2026-12-21-02-phase2-lottery-game, 2026-12-21-03-phase3-agent-vip-wash, 2026-12-21-04-phase4-activity-mall-safe]
replaces:
replaced_by:
related_bugs: []
---

# Phase 5：聚合运营报表、工单客服与公告站内信 Spec

## 状态

- [x] spec 已确认（2026-12-21）
- [x] 执行完成（T1/T2/T3 + 主会话全站总验收 / 2026-12-21）
- [x] 收口审查通过（独立审查员二轮复审 PASS / 2026-12-21）
- [x] 已归档（2026-12-21）

## Patches

| # | 日期 | 摘要 | 文件 |
|---|---|---|---|

---

## §1 需求与业务规则

**需求**：完成 `game-next` 最后一期拼图：构建以 SQL 实时聚合为核心的运营日报/代理报表与首页仪表盘（替代原系统近 60 张冗余报表），并打通站点公告、站内信与自助工单客服闭环。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 成功标准 | **运营报表与驾驶舱**：后台 `/dashboard` 实时展示今日/累计核心指标（注册、充值、提现、投注、派彩、平台净盈亏）；`每日汇总报表` 支持按日期区间（上限 90 天）聚合；`代理业绩报表` 统计各代理下级数、团队投注与返佣 | 已确认：Phase 5 范围 |
| R2 | 成功标准 | **公告与站内信**：后台支持公告新增/上下架及站内信单发/全员群发；H5 首页实时拉取启用公告滚动展示，H5 收件箱分页查看本人/全员站内信并支持标为已读 | 已确认：对齐原系统核心触达能力 |
| R3 | 成功标准 | **自助工单闭环**：H5 会员提交工单（`status=0` 待处理）→ 后台客服回复处理（`status=1` 已回复）→ H5 查看客服回复内容；H5 仅可查看本人名下工单，越权查看返回业务/权限错误 | 已确认：工单安全基线 |
| R4 | 并发与边界 | 报表日期区间限制 `<= 90` 天防慢查询；同一工单并发回复通过 `WHERE status = 0` 条件更新仅允许一次回复；公告/站内信/工单无数据时展示友好空态 | 已推断：防慢查询与状态一致 |
| R5 | 兼容与范围 | 报表采用实时 SQL 聚合视图/查询，**不新建 60 张按日/按月拆表**；公告/站内信/工单归属 `module-system`，新增 `module-report` 仅负责只读聚合报表 | 已确认：精简架构原则 |

**不做**：不再建 T+1 拆表；不接入外部邮件/SMS 推送通道。

---

## §2 现状

- `game-next` Phase 1–4（共 32 张业务表）已全部归档运行，数据已涵盖会员、充提、彩票、三方游戏、代理返佣、活动与商城。

---

## §3 决策与机制清单

### 决策点

| 决策点 | 结论 | 理由 |
|---|---|---|
| 报表数据来源 | 新建 `module-report`，通过只读聚合 SQL 查询既有表（仅限 `module-report` 只读汇总报表视图） | 彻底消除原系统近 60 张日/月冗余报表及同步延迟问题 |
| 公告/站内信/工单归属 | 归属 `module-system`（`sys_notice`、`sys_site_message`、`sys_work_order`） | 与系统管理同域内聚，仅 3 张干净表 |

### 机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 条件更新 `WHERE id = ? AND status = 0` | 加 | 工单客服回复 | R4 | 两个客服同时回复同一工单时，仅第一位生效，防互相覆盖回复内容 |
| 查询日期上限校验（`<= 90` 天） | 加 | 运营日报表查询 | R4 | 防止大跨度全表扫描拖垮数据库 |
| 日/月定时冗余汇总表 & Redis 缓存 | 不加 | 运营报表 | R5 | 当前业务量下直接聚合 SQL 已足够，避免多一份数据一致性维护成本 |

### 上线方式

Flyway `V5__init_phase5_report_ops.sql` 自动迁移 + 新增后台菜单（`运营报表`：`/report/daily`、`/report/agent`；`客服与消息`：`/ops/notices`、`/ops/messages`、`/ops/work-orders`）。

---

## §4 契约变动（Flyway `V5__init_phase5_report_ops.sql` 与 REST `/api/v1/**`）

### 4.1 数据库表（3 张表，`utf8mb4_0900_ai_ci`，时间 `DATETIME`）
- `sys_notice`：`id`, `title`, `content`, `status` (1启用/0停用), `sort_order`, `create_time`
- `sys_site_message`：`id`, `user_id` (`0` 表示全员群发，否则指定会员), `title`, `content`, `is_read` (0未读/1已读), `create_time`
- `sys_work_order`：`id`, `order_no` (UK), `user_id`, `category`, `content`, `reply_content`, `status` (0待处理/1已回复), `reply_by`, `reply_time`, `create_time`

### 4.2 核心 API（`/api/v1/**`）
- **管理端报表（`/api/v1/admin/report/**`）**：
  - `GET /dashboard`（今日 & 累计：会员数、充值额、提现额、有效投注、派彩额、净盈亏）
  - `GET /daily?startDate=&endDate=`（按日聚合明细列表，默认近 7 天，跨度 `<= 90` 天）
  - `GET /agent?account=&pageNo=&pageSize=`（代理下级数、团队有效投注、累计返佣）
- **管理端客服与消息（`/api/v1/admin/ops/**`）**：
  - `GET /notices`、`POST /notices`、`POST /notices/{id}/status`
  - `GET /messages`、`POST /messages`（支持指定会员账号或全员）
  - `GET /work-orders`、`POST /work-orders/{id}/reply`
- **H5 端触达与工单（`/api/v1/h5/ops/**`）**：
  - `GET /notices`（公开启用公告列表）
  - `GET /messages`、`POST /messages/{id}/read`
  - `GET /work-orders`、`POST /work-orders`、`GET /work-orders/{id}`（强校验 `user_id` 归属）

---

## §5 风险与回滚

- **风险**：独立新增 3 张表与只读报表模块，无存量破坏风险。
- **回滚**：回退 V5 表与菜单记录即可。

---

## §6 流程与状态

- **工单状态**：`0 (待处理) -> 1 (已回复)`（条件更新防并发覆盖）。

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端报表模块与客服消息接口（`deep-coder`） | 新增 `module-report`、`module-system` 扩充 `ops`、`V5` 迁移 + `Phase5IntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过（含日报聚合、90天拦截、公告/站内信、工单回复与越权拦截） |
| T2 管理后台仪表盘、报表与客服消息页（`standard-coder`） | `admin-web/`（接入真实 `/report/dashboard`、日报表、代理报表、公告、站内信、工单回复） | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 端公告栏、收件箱与自助工单页（`standard-coder`） | `h5-web/`（首页滚动公告栏、站内信收件箱 `/messages`、自助工单提交与进度 `/work-orders`） | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 集成与全站总验收 | 三端重启联调跑通 §8 全部用例，完成 `game-next` 5 期总收官 | `docs/dev-spec/**` | T1, T2, T3 | B | 全部用例通过并完成跨模型收口审查 |

---

## §8 验收与执行入口

### 验收用例
1. **聚合运营报表（R1, R4）**：后台查询 `/report/dashboard`、`/report/daily`、`/report/agent` 均精确反映前 4 期已跑通的充值/提现/投注/派彩/返佣数据；跨度 `> 90` 天返回参数错误。
2. **公告与站内信（R2）**：后台新建启用公告 + 向 `player6460` 发送站内信 → H5 首页可见公告，收件箱可见站内信并标已读。
3. **自助工单全链路与越权拦截（R3, R4）**：`player6460` 提交工单 → 后台回复 → `player6460` 查见客服回复；`player001` 尝试读取该工单被拦截；二次回复同一工单被拦截。

### 执行入口
- **项目根**：`D:\antigravity\opc\game-next`
- **必跑命令**：`mvn test`（`backend/`）、`pnpm typecheck && pnpm build`（`admin-web/` 与 `h5-web/`）
