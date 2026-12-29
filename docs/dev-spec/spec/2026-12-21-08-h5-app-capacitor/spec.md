---
spec_id: 2026-12-21-08-h5-app-capacitor
status: Implemented
risk_triggers: [compat]
tech_stack: [vue3-h5, capacitor-android]
depends_on: [2026-12-21-07-config-wiring]
replaces:
replaced_by:
related_bugs: []
---

# C 端 App 级交互升级与 Capacitor Android APK 工程接入 Spec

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

**需求**：依据 `AGENTS.md §6` 基线，在不改动后端业务接口的前提下，将 `h5-web` 升级为具备 App 级流畅交互与视觉质感的前端应用，并接入 `Capacitor` 生成可打包 Android `.apk` 的原生工程。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | App 级交互壳子 | 引入 `Tailwind CSS`，升级 `App.vue` 全局容器：支持路由切换滑动/渐隐转场动效、底部/顶部安全区（`safe-area-inset`）适配、PC 端居中精致手机视口壳，并提供统一 `AppSkeleton.vue` 骨架屏组件 | 已确认：`AGENTS.md §6` |
| R2 | 核心页面手感升级 | 为 `HomePage`、`LotteryPage`、`RechargePage`、`WithdrawPage`、`ProfilePage` 补齐骨架屏加载态、下拉刷新手感、点击微反馈与黑金卡片视觉打磨，禁止使用原生 `alert/confirm` 或 `window.open` | 已确认：`AGENTS.md §6` |
| R3 | Capacitor Android 工程 | 安装 `@capacitor/core`、`@capacitor/cli`、`@capacitor/android`、`@capacitor/app`、`@capacitor/status-bar`、`@capacitor/haptics`，生成 `capacitor.config.ts` 与 `h5-web/android/` 完整 Gradle 原生工程，配置 `pnpm cap:sync` 等脚本 | 已确认：用户需求“打包成APK” |
| R4 | 原生桥接与浏览器降级 | 新增 `src/shared/native/capacitorBridge.ts`：App 环境自动设置深色状态栏、监听 Android 物理返回键（非 Tab 根页回退上一页，根页提示“再按一次退出”）、提供安全触感反馈；纯浏览器环境自动静默降级 | 已推断：双端同一套代码零报错 |
| R5 | APK 通信配置 | 完善 `h5-web/.env.example`（补充 `VITE_API_BASE_URL` 示例，指向真实后端地址供打 APK 时使用），Web 开发代理保持 `/api/v1` 不变 | 已推断：APK 无 Vite dev proxy |

**不做**：暂不引入第三方原生推送/热更新 SDK（后续有域名与证书后独立接入）；后端 `backend/` 不做改动。

---

## §2 现状

- `h5-web` 当前基于 `Vue 3.5 + Vant 4 + Vite 6`，尚无 `Tailwind CSS`、页面转场动画、全局骨架屏组件及 Capacitor 原生工程。
- 本地 Windows 环境尚未安装 Android SDK（`ANDROID_HOME` 未配置），本次完成 `h5-web/android/` 工程生成与 `npx cap sync android` 资源同步，后续在任意装有 Android Studio / Android SDK 的机器上即可直接构建 `.apk`。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| `Capacitor.isNativePlatform()` 环境隔离 | 加 | `capacitorBridge.ts` | R4 | 防止纯 Web/H5 浏览器访问时调用原生插件报错 |
| Tailwind `preflight: false`（或与 Vant 样式兼容配置） | 加 | `tailwind.config` / CSS | R1 | 防止 Tailwind Reset 破坏 Vant 4 既有组件样式 |
| 新建独立原生推送/热更新服务 | 不加 | — | R3 | 当前阶段聚焦本地 APK 工程打通与 UI 交互升级 |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 Tailwind + App 壳子与页面体验升级 | `App.vue`、`AppSkeleton.vue`、核心页面动效与样式 | `h5-web/src/**`, `h5-web/package.json` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T2 Capacitor 接入与 Android 工程生成 | `capacitor.config.ts`、`android/`、`capacitorBridge.ts`、`.env.example` | `h5-web/**` | T1（同工程师串行完成） | A | `npx cap sync android` 与 `pnpm build` 通过 |
| T3 独立审查与真机浏览器验证 | Review 报告 + PC/移动端视口实测 | `docs/dev-spec/**` | T1, T2 | B | `code-reviewer` PASS |
