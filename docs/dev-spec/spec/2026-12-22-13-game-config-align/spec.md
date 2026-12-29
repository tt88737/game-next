---
spec_id: 2026-12-22-13-game-config-align
status: Implemented
risk_triggers: [state, money]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-22-12-button-rbac]
replaces:
replaced_by:
related_bugs: []
---

# 游戏大类、三方厂商、游戏目录与彩票玩法赔率配置对齐 Spec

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

**需求**：补齐游戏管理体系的“大类、厂商、游戏目录、彩票房间与玩法赔率”全套配置台账与前后端实时联动，消除 Java 硬编码。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 游戏大类与三方厂商 | 新增 `game_category`（游戏大类：编码/名称/图标/排序/状态）与 `game_provider`（三方厂商：编码/名称/网关/商户号/抽成费率/排序/状态/备注），后台支持查询、新增与编辑 | 已确认：用户需求对齐大类与厂商 |
| R2 | 三方游戏目录 CRUD 联动 | 补齐 `game_third_catalog` 新增与编辑接口（关联校验 `categoryCode` 与 `providerCode`）；H5 端仅展示「大类启用 + 厂商启用 + 游戏启用」的目录，并提供 `GET /h5/game/third/meta` 返回启用大类与厂商列表 | 已确认：三方目录闭环 |
| R3 | 彩票房间与玩法赔率配置 | 新增 `game_lottery_room_config`（17 个房间启停/封盘秒数）与 `game_lottery_play_config`（各彩种玩法赔率、单注最小/最大金额、启停），后台支持查询与编辑保存 | 已确认：用户需求对齐游戏与玩法配置 |
| R4 | 引擎动态读取与限红校验 | `LotteryEngineService` 下注与结算时优先读取 `game_lottery_room_config` 与 `game_lottery_play_config`（检验房间/玩法启用、限红区间 `[minBet, maxBet]`、按配置赔率计算派奖，未配置项安全回退 `LotteryRulesEngine` 默认值）；H5 `GET /h5/game/lottery/meta` 实时下发赔率与限红 | 已确认：前后端赔率实时生效 |
| R5 | 权限与审计对齐 | 新增菜单 `/game/categories`（36）、`/game/providers`（37）、`/game/plays`（38）及按钮权限（`119~123`，含 `game:issue:draw`），全部写接口挂载 `@PreAuthorize("@perm.has(...)")` 与 `@AuditLog` | 已确认：`AGENTS.md` 基线 |

**不做**：暂不接入真实外部三方游戏厂商 HTTP 签名开户/拉单（保留现有模拟局内结算引擎 `ThirdGameService`）；不删除历史已产生的注单与开奖期号。

---

## §2 现状

- 当前 `game_third_catalog` 仅支持状态开关，`category_code` 与 `provider_code` 为无外键/无主表的裸字符串；
- `LotteryRoomConfig` 与 `LotteryRulesEngine` 将 17 个房间和赔率全部硬编码在 Java 代码中，后台无法动态调赔率或限红。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 赔率/费率范围校验（`odds > 1` 等） | 加 | `AdminGameConfigService` | R3, R4 | 防止运营误填 `0` 或负数赔率导致注单结算异常 |
| 兜底回退 `LotteryRulesEngine` 默认值 | 加 | `LotteryEngineService` | R4 | 保证历史 5D/K3 细分玩法即使未单独配行仍可按默认赔率正常结算 |
| 外部三方厂商真实 API 轮询 | 不加 | `ThirdGameService` | R1, R2 | 本次聚焦平台配置体系与主数据对齐 |

---

## §4 契约变动（Flyway `V10__init_game_config_align.sql` 与 REST）

- **数据库**：新增 `game_category`、`game_provider`、`game_lottery_room_config`、`game_lottery_play_config` 4 张表及对应种子；新增 `sys_menu` (`36~38`, `119~123`) 并授权 `role_id=1`。
- **B 端接口（`/api/v1/admin/game/**`）**：
  - `GET/POST/PUT /categories`、`GET/POST/PUT /providers`
  - `POST /third/catalog`、`PUT /third/catalog/{id}`
  - `GET /lottery/rooms`、`PUT /lottery/rooms/{id}`、`GET /lottery/plays`、`PUT /lottery/plays/{id}`
- **C 端接口（`/api/v1/h5/game/**`）**：
  - `GET /third/meta`（启用的大类与厂商）、`GET /lottery/meta`（启用的房间与实时玩法赔率/限红）

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端表结构、CRUD 与引擎动态读取 | `V10`、实体/Mapper/Service/Controller、`GameConfigAlignIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台 3 新页 + 目录编辑 | `/game/categories`、`/game/providers`、`/game/plays`、`/game/catalog` 编辑弹窗 | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 大类筛选与动态赔率展示 | `HomePage.vue` 大类筛选 + `LotteryPage.vue` 实时赔率/限红 | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 独立审查、重启与真机联调 | 重启 `8810` 并验证后台改赔率/大类后 C 端实时生效 | `docs/dev-spec/**` | T1, T2, T3 | B | `code-reviewer` PASS + HTTP 联调通过 |
