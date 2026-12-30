# `game-next` 并发压力测试、安全边界与深度点测 QA 报告

- **执行时间**：`2026-12-29`
- **被测环境**：`backend` (`http://127.0.0.1:8810`, `V1`–`V41` + `LEGACY_CONFIG` 修复版)、`admin-web` (`3335`)、`h5-web` (`5175`)、MySQL `8.0.46`
- **压测脚本**：[stress-and-boundary-test.mjs](../../scripts/stress-and-boundary-test.mjs)（零外部依赖）
- **关联打磨 PRD**：[2026-12-29-launch-polish-prd.md](../prd/2026-12-29-launch-polish-prd.md)

---

## 一、并发压力与安全边界测试结果（**`PASS=12 | FAIL=0 | TOTAL=12`**）

| 用例编号 | 测试场景 | 实测指标 / 证据 | 结论 |
| :--- | :--- | :--- | :---: |
| **1.1** | 公开接口并发读压测（`120` 请求 / `20` 并发，覆盖 `health`、`landing/store-main`、`ops/banners`） | `ok=120/120`（100%），`5xx=0`，**`QPS=91`**，**`P50=195ms`**，**`P95=275ms`**，**`P99=330ms`**（单机 Windows 开发 JVM，冷启动首轮为 `QPS=50.8`） | **PASS** |
| **2.1** | 并发双花竞态：`20` 并发保险箱转入 `100.00`（可用余额仅 `100.00`） | **`success=1/20`**，`5xx=0`，最终主钱包 `0.0000`、保险箱 `100.0000`，耗时 `324ms`（**零双花、零负余额**） | **PASS** |
| **2.2** | 保险箱转出恢复余额 | `code=0`，主钱包精确恢复 `100.00` | **PASS** |
| **3.1** | 并发超卖竞态：`15` 并发 WinGo 下注 `100.00`（可用余额仅 `100.00`） | 期号 `202612291010907`，**`success=1/15`**，`5xx=0`，最终余额 `0.0000`（**零透支、零超卖**） | **PASS** |
| **4.1** | 跨端越权：H5 Token 访问 `/api/v1/admin/member/page` | **`HTTP 401`**（`JwtAuthenticationFilter.isScopeMatched` 严格隔离，未填充 `SecurityContext`） | **PASS** |
| **4.2** | 跨端越权：Admin Token 访问 `/api/v1/h5/finance/wallet` | **`HTTP 401`**（严格隔离，无数据泄露） | **PASS** |
| **4.3** | 未登录访问私有 B/C 端接口 | `admin=401`，`h5=401` | **PASS** |
| **4.4** | 金额边界：负数充值(`-50`)、零金额保险箱(`0`)、负数下注(`-10`) | 全部拦截：`negRc=400/40001`、`zeroSafe=400/40001`、`negBet=400/40001` | **PASS** |
| **4.5** | SQL 注入：`' OR '1'='1` 尝试登录与搜索会员 | `login=200/40100`（拒绝），`searchTotal=0`（无 500、无越权拖库） | **PASS** |

> 压测专用账号（`st_user_1798556712` / `st_user_1798556773`，ID `10`/`11`）均已在脚本 `finally` 中自动标记 `isTest=1`。

---

## 二、产品经理深度点测覆盖率（诚实记录）

| 端侧 | 已完成实测页数 | HTTP 4xx/5xx | Console 报错 | 未完成原因 |
| :--- | :---: | :---: | :---: | :--- |
| **B 端管理后台（`1280×800`）** | `11 / 28`（`/dashboard`、`/system/*` 5 页、`/member/*` 3 页、`/finance/recharge`、`/finance/withdraw`） | **0** | **0** | 宿主机内置浏览器 IPC 桥接出现全局 30s 超时（连 `about:blank` 与 `newPage()` 均超时），导致剩余 `17` 页（`/finance/channels`～`/report/advanced`）待浏览器重启后补测 |
| **C 端 H5（`390×844`）** | `7 / 20`（`/lp/store-main`、`/lp/bonus-100`、`/lp/vip-blackgold`、`/home`、`/lottery`、`/activity`、`/mall` 首屏） | **0** | **0** | 同上，自 `/mall` 后浏览器调试通道进入全局 30s 超时，剩余 `13` 页（`/wash`～`/profile`）待浏览器重启后补测 |

> **重要排查结论**：核查 `h5-web/src/pages/mall/MallPage.vue` 源码确认无 `watch()` / `setInterval()` / `setTimeout()` 死循环，证实本次卡死为**宿主机内置浏览器 IPC 桥接层超时**（同时影响了 B 端下半场全新的 `about:blank` 标签页）。

---

## 三、本轮已立即修复并重建验证的问题

1. **清理 C 端外露的 `Sandbox*` 测试游戏**：已从本地库 `game_third_catalog` 删除 `JILI_9901`（`Sandbox Fortune Gems`）与 `JILI_9902`（`Sandbox Mega Fishing`），恢复正式目录。
2. **修复 B 端三大高频表格「操作」列被挤出视口**：
   - `admin-web/src/views/finance/recharge/index.vue`：`操作` 列添加 `fixed="right"`。
   - `admin-web/src/views/finance/withdraw/index.vue`：`操作` 列添加 `fixed="right"`；「自动出款规则配置」弹窗增加资金风控警告 `el-alert` 及 `(元)` 单位标识。
   - `admin-web/src/views/member/list/index.vue`：主表 `操作` 列添加 `fixed="right"`；`会员账号` 改为可点击直开 `MemberQuickDrawer`。
3. **汉化系统参数分组列**：`admin-web/src/views/system/configs/index.vue` 将 `general/finance/activity/game/system` 映射为中文标签（`常规配置`/`财务资金`/`活动营销`/`游戏配置`/`系统安全`）。
4. **修复 C 端投放页层级与内部渠道字样**：`h5-web/src/pages/landing/LandingPage.vue` 吸顶栏 `z-index` 由 `20` 升至 `40`，`推广渠道标识：default` 改为 `官方来源：官方直营渠道`。

---

## 四、后续待办与 `LP-12` 静态/实时补核（`2026-12-30`）

- **`LP-01`～`LP-11` 与 `LP-13` 已全部完成修复**，双端生产构建与 `npx cap sync android` 均通过。
- **实时服务存活确认**：`http://127.0.0.1:8810/api/v1/health`、`http://localhost:3335/login`、`http://localhost:5175/login` 均返回 **`HTTP 200`**；`e2e-full-closure.ps1` 复跑 **`PASS=25 | FAIL=0`**（玩家最终余额精确守恒 `300.0000`）。
- **全量静态巡检（覆盖全部 B/C 端 `.vue`/`.ts` 源码）**：
  - `/assets/` 静态资源引用：**`0` 缺失**（`ALL_ASSETS_OK`）。
  - `console.log(` / `TODO:` / `FIXME:` 残留：**`0` 处**。
  - 全站 65 个 B 端页面 `label="操作"` 缺少 `fixed="right"` 检查：扫出最后 **2 处**（`activity/tasks/index.vue:444`、`ops/ReplenishmentView.vue:519`），**已全部补齐修复**。
- **沙箱脚本清理加固**：`scripts/verify-sandbox-gateways.ps1` 的 `finally` 清理已增加自动停用 `JILI_9901`/`JILI_9902` 演示游戏。
- **重启浏览器后 `LP-12` 剩余 30 页真机可视化验收全部完成（累计 `48/48` 页闭环！）**：
  - **C 端剩余 `13 / 13` 页**（`/wash`、`/vip`、`/promotion`、`/recharge`、`/withdraw`、`/bank-cards`、`/safe`、`/ledger`、`/bet-history`、`/self-service`、`/work-orders`、`/messages`、`/profile`）：**`0` HTTP 4xx/5xx、`0` Console 报错、`0` P0、`0` P1**，仅 1 条轻微 P2（`/self-service` 表单 placeholder 略长）。收尾截图已核验（`/profile` 无 Tabbar 遮挡）。
  - **B 端剩余 `17 / 17` 页**（`/finance/channels`～`/report/advanced`）：**`0` HTTP 4xx/5xx、`0` Console 报错、`0` P0、`0` 白屏、`0` `undefined`/`NaN`/`null`**，全部 `1280×800` 表格操作列完整可见。
  - **附带发现并已修复 1 条 P1**：`/game/categories` 的 5 个分类图标原指向不存在的 `/assets/categories/*.png`，已通过本地 MySQL 更新 + 新增幂等迁移 `V42__fix_category_icon_urls.sql` 统一指向现有 SVG 静态资源。
  - **轻微 P2 建议已全部清理闭环**：已完成 `/finance/channels`（`bizScene`/`gatewayCode`）、`/finance/ledger`（`bizType`）、`/game/providers`（`SEAMLESS`/`TRANSFER`）、`/game/catalog`（`categoryCode`）英文枚举汉化；`/growth/agent-center` Tab1 拆出独立「审核时间」列；`TrendChartCard` X 轴防重叠与首尾锚点对齐；`/self-service` 精简移动端占位符。
