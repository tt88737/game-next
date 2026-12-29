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

## 四、后续待办（已纳入 PRD `LP-06`～`LP-13`）

- 优先修复 C 端 `/activity` 详情联动与签到状态矛盾、`/lottery` 玩法规则弹窗与余额不足引导、`/mall` 测试 SKU 定价校准、`/home` 顶栏换行/龙虎斗入口/角标叠字。
- B 端继续治理剩余宽表裁切、顶栏/流水/i18n 原始枚举汉化、2FA 按钮互斥与内置角色/分组禁删保护。
- 宿主机浏览器会话重启后，补齐剩余 B 端 17 页与 C 端 13 页点测闭环。
