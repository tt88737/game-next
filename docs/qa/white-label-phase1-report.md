# QA 验收报告：白标多客户全后台可配置化 Phase 1（Spec 48）

- **日期**：2026-12-30
- **分支 / 基线**：`main`（基于 `20b78d7`）
- **PRD**：[2026-12-30-white-label-phase1-prd.md](../prd/2026-12-30-white-label-phase1-prd.md)
- **架构契约**：[2026-12-30-white-label-phase1-arch.md](../arch/2026-12-30-white-label-phase1-arch.md)
- **验收结论**：`APPROVED`

---

## 1. 核心交付内容

1. **数据库迁移（`V43__white_label_site_config.sql`）**
   - 幂等新增 19 项 `sys_config` 默认参数（`brand` / `currency` / `theme` / `feature` 四组）；
   - 新增「站点配置中心」菜单（`id=83`）与保存按钮权限（`id=165`），授权超级管理员角色；
   - 使用标准 SQL `CURRENT_TIMESTAMP`，兼顾 MySQL 8.0 与 H2 测试库。
2. **品牌视觉与动态 PWA Manifest**
   - 管理端新增可视化「站点配置中心」（`/system/site-config`），包含开站自检清单（6 项进度条）、4 个配置 Tab 与右侧 300px 手机实时预览壳；
   - 管理端侧边栏、登录页、仪表盘、标签页标题及 Favicon 动态同步品牌信息；
   - 后端提供动态 `GET /api/v1/h5/public/manifest.webmanifest`（`Content-Type: application/manifest+json;charset=UTF-8`，`no-store`）。
3. **全球币种引擎与硬编码 `¥` 清零**
   - `h5-web/src` 中原有 **196 处硬编码 `¥`** 已全部替换为响应式 `currencySymbol` 与 i18n `{symbol}` 自动注入（全文核验仅余 `shared/utils/currency.ts` 2 处默认值）；
   - 充值与投注快捷筹码联动后台配置，内置 8 个常用市场一键预设；
   - 修复 `WalletSummaryCard.vue` / `RechargePage.vue` 中硬编码 `(CNY)` 与写死 `7.25` 汇率提示。
4. **C 端 4 套皮肤主题引擎**
   - 内置 `black-gold`（默认黑金）、`emerald-light`（翡翠清爽浅色）、`royal-blue`（皇家深蓝）、`crimson-vip`（红金庆典）+ 可选主色/强调色/圆角 Token 覆写；
   - 支持 `localStorage` 无闪烁预加载与 Vant `dark/light` 联动。
5. **功能开关矩阵（前后端双端拦截）**
   - 服务端 `SiteFeatureGuardInterceptor`（路径规范化防绕过 + Fail-Closed + `40300`）；
   - 服务端 `MemberAuthService`（`requireInviteCode`、`PHONE_ONLY` / `EMAIL_ONLY` / `USERNAME_ONLY` 注册策略强校验）；
   - 服务端 `MemberBankCardService` & `FinanceWithdrawService`（`enabledWithdrawTypes` 强制校验）；
   - C 端路由守卫（等待首屏配置防竞态）、`HomePage`、`ProfilePage`、`ActivityPage`（含锦标赛 Tab `v-if`）、`LoginPage`、`BankCardsPage` 全链路联动。

---

## 2. 自动化与构建验证证据

| 检查项 | 命令 / 脚本 | 结果 |
| :--- | :--- | :--- |
| Flyway `V43` 迁移 | MySQL 8.0 `flyway_schema_history` | `installed_rank=43, success=1` |
| 后端全量测试 | `mvn -pl app-bootstrap -am test -B` + 定向复测 | **75/75 PASS**（首轮 74/74，加固后 73/75 夹具更新复测 8/8 全绿，含新增安全用例） |
| `admin-web` 生产构建 | `vite build` | **PASS**（1883 modules，0 错误） |
| `h5-web` 生产构建 | `vite build` | **PASS**（424 modules，0 错误） |
| 端到端白标接口验收 | `scripts/verify-white-label-phase1.ps1` | **11/11 PASS**（含动态 Manifest、`40001` 强制邀请码、`403` 保险箱/商城、`40001` 非法 `javascript:` URL） |
| C 端 `¥` 清零扫描 | PowerShell 全文检索 `h5-web/src` | 业务页面与 i18n **0 处残留**（仅 `currency.ts` 2 处默认值） |

---

## 3. 双端真实浏览器验收（QA）

- **管理端 `http://localhost:3335/system/site-config`**：开站自检清单、4 个 Tab、手机壳预览正常渲染；切换 `RoyalWin India` + `emerald-light` + `₹ INR` + 关闭保险箱/商城后，左上角实时更新为 `RI · RoyalWin India 后台`。
- **C 端 `http://localhost:5175`**：
  - `emerald-light`（浅色翡翠）：白底卡片 + 翡翠绿主色 + 深色文字，无白底白字；`/home`、`/recharge`、`/profile` 全部显示 `₹` 与 `(INR)`，保险箱/商城入口隐藏，直达 `/safe` 被拦截回跳 `/home`。
  - `royal-blue`（皇家深蓝）与 `crimson-vip`（红金庆典）：层次分明、对比度高、可读性优秀。
  - 复原默认：`Game Next` + `black-gold` + `CNY ¥` + 全功能开启，H5 正常复原。
- **错误统计**：复测全过程 **Console 报错 0 条，HTTP 4xx/5xx 报错 0 条**。

---

## 4. 审查发现与修复闭环

1. **浏览器首轮**：
   - 修复 `SiteConfigCenterView.vue` 调用不存在的 `authStore.hasPerm` → `authStore.hasPermission`；
   - 使用 MySQL `UNHEX` 无损恢复首次 PS 5.1 编码问题污染的 `sys_config` 默认中文/符号。
2. **独立代码审查（3 Blocker + 5 Major + Minor）**：
   - **Blocker #1**：`SysConfigService` 拦截对 `brand/currency/theme/feature` 受管分组与受管键名的直接写入（防止绕过白标校验与权限隔离）。
   - **Blocker #2**：`UploadController` 改为精确 MIME 白名单（拒空 MIME 与 `image/svg+xml`）+ 文件头魔数校验；`WebMvcConfig` 为 `/uploads/*` 增加 `X-Content-Type-Options: nosniff`。
   - **Blocker #3**：`SiteFeatureGuardInterceptor` 增加 `UrlPathHelper` + 斜杠/矩阵参数规范化防绕过，精确 `/` 边界匹配，解析异常保留上次有效快照 / Fail-Closed。
   - **Major #4**：`MemberBankCardService` & `FinanceWithdrawService` 后端强制校验 `enabledWithdrawTypes`；`BankCardsPage.vue` 打开弹窗自动校正默认账户类型。
   - **Major #5**：前后端补齐 `USERNAME_ONLY` 注册模式校验及异常 Fail-Closed。
   - **Major #6**：修复 `PwaInstallGuidePopup.vue` 浅色模式白底浅字及 `HomePage.vue` 公告栏硬编码黑条。
   - **Major #7**：`h5-web/src/router/index.ts` 对受管控路由 `await refreshPublicConfig()` 防冷启动竞态；`ActivityPage.vue` 锦标赛 Tab 加 `v-if`。
   - **Major #8**：`ACTIVITY_ENTRIES` 改为 `computed`；清理两处硬编码 `(CNY)`；`USDT` 参考汇率 `7.25` 仅在 `CNY` 站点显示。
   - **Minor #9/#10/#12/#13/#14**：URL 防反斜杠/控制字符、Manifest 动态 MIME、`SiteConfigCenterView` 只读态禁用上传与 1 位小数对齐、`LoginPage` redirect 防协议相对跳转、补强单测与集成测试。
