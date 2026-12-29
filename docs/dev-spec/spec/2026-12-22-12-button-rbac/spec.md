---
spec_id: 2026-12-22-12-button-rbac
status: Implemented
risk_triggers: [state]
tech_stack: [spring-cloud, mysql, vue3-web]
depends_on: [2026-12-21-06-system-refine]
replaces:
replaced_by:
related_bugs: []
---

# RBAC 按钮级细粒度权限控制 Spec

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

**需求**：打通从数据库 `sys_menu (menu_type=3)` -> 后端 `@PreAuthorize` 鉴权拦截 -> 前端 `v-perm` 按钮级显隐控制的完整 RBAC 按钮权限闭环。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 按钮权限种子 | 新增 Flyway `V9__init_button_permissions.sql`，在系统管理（用户/角色/菜单/参数）、财务管理（充值/提现审核/人工调账）、游戏管理（预设开奖/三方状态）下预置 `menu_type = 3` 按钮节点（`id` 从 `101` 起）并授权给 `role_id = 1` | 已确认：按钮级权限控制 |
| R2 | 权限下发与菜单隔离 | `GET /api/v1/admin/auth/menus` 仅返回 `menu_type IN (1, 2)` 的目录与菜单（防止按钮节点渲染进侧边栏）；`AdminLoginResp` 与新增 `GET /api/v1/admin/auth/permissions` 返回当前用户拥有的权限标识列表（`SUPER_ADMIN` 返回 `["*:*:*"]`） | 已确认：前后端权限同步 |
| R3 | 后端接口级鉴权拦截 | `SecurityConfig` 启用 `@EnableMethodSecurity`，新增 `@Component("perm")` 权限校验器（`SUPER_ADMIN` 直接放行，普通角色实时校验 `sys_menu.permission`）；为系统管理、财务审核/调账、游戏预设/状态等高危写接口挂载 `@PreAuthorize("@perm.has('...')")` | 已确认：服务端强制鉴权 |
| R4 | 管理后台 `v-perm` 指令 | `admin-web` 注册全局 `v-perm` 指令与 `authStore.hasPermission()`，在系统管理、财务审核、人工调账、游戏管理等核心操作按钮上挂载控制 | 已确认：UI 按钮控制 |

**不做**：暂不改造 H5 端（H5 无后台角色概念）；普通只读查询列表保持既有 `hasRole("ADMIN")` 放行。

---

## §2 现状

- `sys_menu` 已有 `menu_type = 3` 与 `permission` 字段，角色「分配权限」弹窗已支持菜单树（含按钮节点）勾选入库；
- 但后端 `SysAuthService.getCurrentUserMenus()` 未过滤 `menu_type = 3`，也未启用 `@EnableMethodSecurity`；前端无 `v-perm` 指令。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 实时查库校验权限（`@perm.has(...)`） | 加 | `PermissionChecker` | R3 | 角色权限在后台修改后无需重新登录即可在下一次请求立即生效 |
| `SUPER_ADMIN` 角色兜底放行 | 加 | `PermissionChecker` & `authStore` | R2, R3 | 防止超级管理员因漏配某按钮种子而被误拦截 |
| 权限前端本地写死映射 | 不加 | `admin-web` | R4 | 所有按钮权限标识统一由后端 `GET /auth/permissions` 下发 |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端按钮权限种子与拦截 | `V9`、`PermissionChecker`、`@EnableMethodSecurity`、`/auth/permissions`、`@PreAuthorize`、`ButtonRbacIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台 `v-perm` 与按钮控制 | `authStore`、`directives/perm.ts`、核心页面按钮挂载 `v-perm` | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 审查、重启与真机联调 | 重启 `8810` 并验证普通角色无权限返回 403、有权限正常放行 | `docs/dev-spec/**` | T1, T2 | B | `code-reviewer` PASS + HTTP 联调通过 |
