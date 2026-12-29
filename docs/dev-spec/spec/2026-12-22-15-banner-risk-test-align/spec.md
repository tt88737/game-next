---
spec_id: 2026-12-22-15-banner-risk-test-align
status: Implemented
risk_triggers: [state, money]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-22-14-ops-config-align]
replaces:
replaced_by:
related_bugs: []
---

# 首页 Banner 轮播与外链 / 单期累计限红 / 测试账号标记对齐 Spec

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

**需求**：补齐运营收尾所需的 **首页 Banner 轮播与站点外链配置**、**彩票单期累计限红防拆单** 以及 **会员测试账号标记（含报表过滤）**，至此完成旧系统核心业务与配置全量对齐。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 首页 Banner 与外链配置 | 新增 `ops_banner` 表（标题/图片URL/跳转链接/排序/状态），预置 2 条默认黑金 Banner；在 `sys_config` 补充 `service_url`（客服链接）与 `apk_download_url`（APK 下载链接），`GET /h5/public/config` 同步返回这两个字段；B 端新增 `/ops/banners` 支持增删改查；C 端 `HomePage` 实时渲染启用 Banner、`ProfilePage` 展示客服/下载外链入口 | 已确认：对齐站点门面配置 |
| R2 | 彩票单期累计限红 | `game_lottery_play_config` 增加 `period_max_bet`（`DECIMAL(18,2) DEFAULT 200000.00`）；`LotteryEngineService.placeBet` 校验当前会员在该期该玩法累计下注总额 + 本次金额 `<= periodMaxBet`，超额直接拦截；B 端 `game/plays` 支持编辑 `periodMaxBet` | 已确认：防拆单风控 |
| R3 | 测试账号标记与报表过滤 | `member_user` 增加 `is_test`（`TINYINT DEFAULT 0`，`1` 为测试号）；B 端会员列表支持筛选与一键切换测试标记（`POST /admin/member/users/{id}/test-flag`）；`ReportService` 支持可选参数 `excludeTest=true` 过滤测试号流水与充提盈亏 | 已确认：对齐测试账号管理 |
| R4 | 权限与审计对齐 | 新增菜单 `42`（`/ops/banners`, `parent_id=29`）及按钮 `127`（`ops:banner:save`）、`128`（`member:test:flag`），写接口挂载 `@PreAuthorize` 与 `@AuditLog` | 已确认：`AGENTS.md` 基线 |

**不做**：暂不引入对象存储 OSS 图片上传（Banner 图片支持填写 URL 或内置 `/assets/**` 路径）；不强制阻止测试号正常登录与玩法联调。

---

## §2 现状

- `HomePage.vue` 顶部 Banner 为静态占位文案；`ProfilePage.vue` 缺少可配置的在线客服外链与 APK 下载入口；
- `game_lottery_play_config` 仅校验单注 `[minBet, maxBet]`，尚无单期累计限红 `periodMaxBet`；
- `member_user` 无 `is_test` 标记，运营报表无法剔除内部测试账号数据。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 悲观锁/同事务累计校验 | 加 | `LotteryEngineService.placeBet` | R2 | 与钱包扣款同一事务内统计本期累计下注额，防止拆单绕过单期限红 |
| `excludeTest` 默认 `false`、前端提供开关 | 加 | `ReportService` & `report/daily` | R3 | 保持已有报表默认行为零破坏，运营可一键勾选“剔除测试号” |

---

## §4 契约变动（Flyway `V12__init_banner_risk_test_align.sql` 与 REST）

- **数据库**：新增 `ops_banner`；`game_lottery_play_config` 新增 `period_max_bet`；`member_user` 新增 `is_test`；`sys_config` 新增 `service_url`、`apk_download_url`；新增 `sys_menu` (`42`, `127~128`) 授权 `role_id=1`。
- **B 端接口**：
  - `GET/POST/PUT/DELETE /api/v1/admin/ops/banners`
  - `POST /api/v1/admin/member/users/{id}/test-flag`（`{ isTest: 0/1 }`）
  - `GET /api/v1/admin/report/daily` 等支持可选 `excludeTest` 参数；`GET/PUT /admin/game/lottery/plays` 增补 `periodMaxBet`
- **C 端接口**：`GET /api/v1/h5/ops/banners`（`permitAll`），`GET /api/v1/h5/public/config` 增补 `serviceUrl`、`apkDownloadUrl`。

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端表结构、限红与测试号过滤 | `V12`、Banner CRUD、单期限红、测试号标记与报表过滤、`FinalAlignIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台 Banner 页与改造 | `/ops/banners`、`plays` 增 `periodMaxBet`、`member/list` 增测试标记、`report/daily` 增过滤开关 | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 Banner 轮播与外链联动 | `HomePage.vue` 轮播、`ProfilePage.vue` 客服/下载入口、`LotteryPage.vue` 展示单期限红 | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 独立审查、重启与真机联调 | 重启 `8810` 联调并归档 | `docs/dev-spec/**` | T1, T2, T3 | B | `code-reviewer` PASS + HTTP 联调通过 |
