---
spec_id: 2026-12-22-18-phase-cd-agent-i18n
status: Implemented
risk_triggers: [state, money]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-22-17-phase-b-growth-activities]
replaces:
replaced_by:
related_bugs: []
---

# Phase C+D：代理团队深度运营与站点国际化收口 Spec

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

**需求**：完成全局规划的最后两阶段（Phase C + Phase D），补齐 **C 端代理团队详情（下级列表与今日团队业绩）**、**推广海报配置**、**绑卡送礼与老会员回归活动** 以及 **区号配置与 C 端中/英多语言切换**。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 代理团队详情与推广海报 | C 端新增 `GET /h5/growth/team/subordinates`（分页查看直属/团队下级脱敏账号、VIP等级、注册时间、累计充值/投注贡献）及推广海报展示；新增 `ops_share_poster` 表与后台 `/ops/posters`（`menu=46`, `perm=ops:poster:save`），C 端代理推广页支持查看并生成含邀请码推广链接的海报卡片 | 已确认：Phase C 代理团队运营 |
| R2 | 绑卡送礼与老会员回归 | 首次绑定提现账户后自动/可领取「绑卡送礼」（`act_reward_claim` 按 `BIND_CARD` 唯一防重领，金额读 `sys_config` `bind_card_bonus` 默认 `8.00`）；新增「老会员回归礼」（`OLD_MEMBER_RETURN`，满足近 N 天未登录或后台发放的回归礼金，按周期防重领） | 已确认：Phase D 杂项活动 |
| R3 | 区号配置与 i18n 多语言 | 新增 `sys_area_code`（国家/区号/语言/状态，预置 `+86` 中国、`+91` 印度、`+1` 美国、`+63` 菲律宾、`+55` 巴西），后台 `/system/area-codes`（`menu=47`, `perm=system:areacode:save`）管理；`GET /h5/public/config` 附带启用区号列表；`h5-web` 接入轻量 `i18n`（`zh-CN` / `en-US`）并在登录页、个人中心与大厅支持一键切换语言（持久化至 `localStorage`） | 已确认：Phase D 站点国际化 |

**不做**：暂不引入服务端全量动态翻译词条表（C 端采用前端轻量 `zh-CN` / `en-US` 字典即时切换，零接口延迟）。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| `act_reward_claim` 唯一键防重领 | 加 | `ActivityService` | R2 | 防止解绑再重绑反复刷取绑卡礼金 |
| 轻量前端 i18n 字典 | 加 | `h5-web/src/shared/i18n/` | R3 | 切换中英文瞬间生效，无额外网络请求开销 |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端 V15 与代理/活动/区号接口 | `V15`、下级明细、海报 CRUD、绑卡/回归礼、区号 CRUD、`PhaseCDIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台海报与区号管理 | `/ops/posters`、`/system/area-codes` | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 H5 代理团队详情/海报/活动与 i18n | `PromotionPage.vue`、`ActivityPage.vue`、`ProfilePage.vue`、`LoginPage.vue`、i18n | `h5-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T4 独立审查、重启联调与归档 | 重启 `8810` 联调并归档 | `docs/dev-spec/**` | T1, T2, T3 | B | `code-reviewer` PASS + HTTP 联调通过 |
