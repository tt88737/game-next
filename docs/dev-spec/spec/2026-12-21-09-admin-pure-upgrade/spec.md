---
spec_id: 2026-12-21-09-admin-pure-upgrade
status: Implemented
risk_triggers: []
tech_stack: [vue3-web]
depends_on: [2026-12-21-06-system-refine]
replaces:
replaced_by:
related_bugs: []
---

# B 端管理后台 Pure Admin 商业标准升级 Spec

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

**需求**：依据 `AGENTS.md §6` 基线，在不改动后端接口与现有 18+ 业务页面功能的前提下，将 `admin-web` 升级对齐 `Vue Pure Admin` 商业中后台标准（引入 Tailwind CSS、多标签页、面包屑、快捷菜单搜索、全屏、暗黑/亮色主题切换与内容区转场动效）。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | Tailwind CSS 兼容 | 引入 `tailwindcss@^3.4.0`（配置 `corePlugins: { preflight: false }` 兼容 Element Plus）并升级全局 SaaS 样式体系（圆角、阴影、卡片间距与 `html.dark` 暗黑模式变量） | 已确认：`AGENTS.md §6` |
| R2 | 多标签页（TagsView） | 新增 `stores/tagsView.ts` 与 `TagsView.vue`：支持自动记录已打开页面（`工作台 /dashboard` 固定不可关闭）、点击切换、关闭当前、右键/下拉关闭其他/左侧/右侧/全部、以及「重新加载当前页」 | 已确认：`AGENTS.md §6` |
| R3 | 顶部商业导航栏 | 升级顶部栏：侧边栏折叠、动态面包屑（`el-breadcrumb`）、**菜单快捷搜索（支持 `Ctrl+K` / 点击搜索跳转）**、**全屏切换**、**亮色/暗黑主题切换（持久化至 `localStorage`）**、用户头像下拉菜单 | 已确认：`AGENTS.md §6` |
| R4 | 内容区过渡与保持 | `AdminLayout.vue` 内容区支持平滑路由过渡动画与局部刷新（`refreshKey`），所有现有业务路由与动态菜单权限 100% 保持可用 | 已确认：平滑升级不破坏业务 |

**不做**：不改动 `backend/` 接口与数据库，不重写现有 18+ 个业务页面的业务表单与表格逻辑（确保零回归风险）。

---

## §2 现状

- `admin-web` 当前仅有基础 `AdminLayout.vue`（侧边栏 + 顶栏标题 + 退出按钮），无多标签页、无面包屑、无快捷搜索、无全屏与暗黑主题切换，无 Tailwind CSS。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| Tailwind `preflight: false` | 加 | `tailwind.config.js` | R1 | 防止 Tailwind Reset 破坏 Element Plus 按钮/表格/弹窗默认样式 |
| `localStorage` 主题与标签持久化 | 加 | `stores/app.ts` / `tagsView.ts` | R2, R3 | 刷新浏览器后保留用户的暗黑/亮色偏好与打开的标签页 |
| 重写全量业务页面 | 不加 | `views/**` | R4 | 现有 18+ 业务页已联调通过，升级布局壳子与全局样式即可零风险提体验 |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 Pure Admin 布局与样式升级 | `tailwind.config.js`、`stores/tagsView.ts`、`stores/app.ts`、`layout/components/**`、`AdminLayout.vue`、全局样式 | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T2 独立代码审查与构建验收 | Review 报告与无 regression 核验 | `docs/dev-spec/**` | T1 | B | `code-reviewer` PASS |
