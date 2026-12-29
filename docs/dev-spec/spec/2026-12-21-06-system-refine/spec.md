---
spec_id: 2026-12-21-06-system-refine
status: Implemented
risk_triggers: [state]
tech_stack: [spring-cloud, mysql, redis, vue3-web]
depends_on: [2026-12-21-01-phase1-core-wallet]
replaces:
replaced_by:
related_bugs: []
---

# 系统管理细化（管理员 / 角色权限树 / 菜单管理 / 系统参数）Spec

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

**需求**：细化管理后台「系统管理」模块，补全管理员完整管理、角色增改与菜单权限树分配、菜单树 CRUD、以及系统参数配置管理。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 成功标准 | **管理员管理**：支持列表筛选（账号/状态）、新增管理员、编辑管理员（昵称 + 多选角色分配）、启用/禁用状态切换、重置密码 | 已确认：用户指明细化「系统管理」 |
| R2 | 成功标准 | **角色管理**：支持新增角色、编辑角色（名称/状态）、删除非内置角色、以及**弹窗树形勾选分配菜单权限**，保存后对应角色管理员重新获取菜单即刻生效 | 已确认：完整 RBAC 闭环 |
| R3 | 成功标准 | **菜单管理**：以树形表格展示所有目录/菜单，支持新增目录/子菜单、编辑（名称/路由/图标/权限标识/排序/显隐）、删除（存在子菜单时拦截） | 已确认：完整 RBAC 闭环 |
| R4 | 成功标准 | **系统参数**：新增 `sys_config` 参数表并预置常用参数（站点名称、最低提现额、保险箱日利率、签到日充门槛、彩票抽水比例），后台支持分页/关键词查看、新增与修改保存 | 已推断：补齐原系统 `option` 管理能力 |
| R5 | 安全边界 | 不允许禁用或删除超级管理员（`admin` / `id=1` / `SUPER_ADMIN` 角色）及当前登录者自身；修改角色权限在单事务内先删后插 `sys_role_menu` | 已推断：RBAC 防自锁安全规则 |

**不做**：暂不做操作审计日志表与按钮级细粒度权限实时拦截改造（保持现有角色鉴权）。

---

## §2 现状

- `sys_user`、`sys_role`、`sys_menu`、`sys_user_role`、`sys_role_menu` 表结构已在 `V1__init_phase1.sql` 完备；
- 当前 `AdminSystemController` 仅暴露 `GET /users`、`POST /users`、`GET /roles`，缺少编辑、启禁用、改密、角色权限分配、菜单管理与系统参数接口。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 本地事务 `@Transactional(rollbackFor = Exception.class)` | 加 | 编辑管理员分配角色、分配角色菜单权限 | R1, R2, R5 | 防止先删除旧关联后插入新关联失败导致角色/管理员权限丢失 |
| 唯一索引 `uk_config_key` | 加 | `sys_config` | R4 | 防重复配置同一参数 Key |
| 分布式锁 / 缓存 | 不加 | 角色/菜单/参数修改 | R1–R4 | 后台低频管理操作，直接读写库即可 |

---

## §4 契约变动（Flyway `V6__init_system_refine.sql` 与 REST `/api/v1/admin/system/**`）

### 4.1 数据库表
- 新增 `sys_config`：`id`, `config_key` (UK), `config_name`, `config_value`, `config_group`, `remark`, `update_time`；
- 预置 5 条系统参数，并新增菜单 `/system/menus`（菜单管理）与 `/system/configs`（系统参数）授权给 `role_id=1`。

### 4.2 API 契约（`/api/v1/admin/system/**`）
- **管理员**：`PUT /users/{id}`（改昵称与角色 `roleIds`）、`POST /users/{id}/status`（`{ status }`）、`POST /users/{id}/reset-password`（`{ newPassword }`）
- **角色**：`POST /roles`（新增）、`PUT /roles/{id}`（编辑）、`DELETE /roles/{id}`、`GET /roles/{id}/menus`（已选 `menuIds`）、`PUT /roles/{id}/menus`（`{ menuIds }` 保存权限）
- **菜单**：`GET /menus/tree`（完整树）、`POST /menus`、`PUT /menus/{id}`、`DELETE /menus/{id}`
- **系统参数**：`GET /configs`、`POST /configs`、`PUT /configs/{id}`

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 后端系统管理完善 | `module-system` 补全全部接口 + `V6` 迁移 + `SystemRefineIntegrationTest` | `backend/**` | 无 | A | `mvn test` 全过 |
| T2 管理后台系统管理 4 页完善 | `admin-web/` 完善管理员/角色（含权限树），新增菜单管理/系统参数 | `admin-web/**` | 无 | A | `pnpm typecheck && pnpm build` 通过 |
| T3 集成与真机联调 | 重启后端联调全部操作 | `docs/dev-spec/**` | T1, T2 | B | 全部用例通过并完成收口审查 |
