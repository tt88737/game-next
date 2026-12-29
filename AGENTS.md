# game-next AI 工程规范

> 本文件是 `game-next`（从 0 重构的新一代综合娱乐与运营平台）唯一工程契约主文件。

## 1. 项目定位与技术栈标识

- **业务定位**：基于原 `D:\antigravity\opc\game` 全业务域从 0 重新设计的现代化平台（**零历史包袱、零旧表/旧协议兼容**）。原仓库仅作为只读业务参考。
- **技术栈（供 `z-skills` 知识路由）**：`spring-cloud, mysql, redis, vue3-web`
- **目录与部署形态**：
  - `backend/`：Java 21 + Spring Boot 3.4 + MyBatis-Plus + Flyway（MySQL 8.0 + Redis），清晰分域的模块化单体（按领域边界隔离，可平滑拆微服务）。
  - `admin-web/`：Vue 3 + TypeScript + Vite + Element Plus + Tailwind CSS（向 `Vue Pure Admin` 商业后台标准演进，支持动态路由权限与多标签页）。
  - `h5-web/`：Vue 3 + TypeScript + Vite + Tailwind CSS + Vant 4 + `Capacitor`（一套代码同时产出 H5 网页与 Android `.apk`，移动优先 + PC 居中适配，统一深色黑金 App 级体验）。

## 2. 模块地图与单向依赖硬约束

- **后端领域划分（`backend/`）**：
  - `platform-common`：统一返回 `Result<T>` / `PageResult<T>`、错误码、基础异常、幂等与安全工具。
  - `module-system`：RBAC 权限（单轨）、系统参数、站点公告/站内信/工单。
  - `module-member`：会员认证、等级 VIP、代理关系闭包、洗码与返佣钱包。
  - `module-finance`：资金账户、不可变账变流水（Ledger）、充提订单、打码量风控、保险箱。
  - `module-game`：统一自研彩票引擎（Issue/Bet/Settle）、三方游戏统一适配层。
  - `module-activity`：统一活动引擎（签到/首充/转盘/新会员礼包/锦标赛/积分商城）。
  - `module-report`：每日/代理/平台聚合报表。
- **依赖硬约束**：
  - 严禁跨模块直接 `Mapper` 跨表写入；写他域状态必须走显式 Service 接口或领域事件。
  - **机制准入**：所有事务、锁、缓存、幂等键、异步任务必须先在 `z-spec` 的「机制清单」登记论证，严禁无理由过度设计。

## 3. 常用命令与提交门禁

```bash
# 后端全量编译与测试（在 backend/ 目录）
mvn test

# 管理后台构建与类型检查（在 admin-web/ 目录）
pnpm typecheck && pnpm build

# H5 端构建与类型检查（在 h5-web/ 目录）
pnpm typecheck && pnpm build
```

## 4. 本项目编码约定与工程红线

- **全程简体中文交互与注释**：所有文档、接口注释、错误提示面向中文团队清晰表达。
- **统一协议**：全站统一 `Result<T>`（`code=0` 成功）与标准 RESTful JSON，禁止动态条件拼接黑魔法（`singleConditionals`）和硬编码前端密钥。
- **金额与并发**：所有金额字段使用 `DECIMAL(18,2)` / `BigDecimal`，严禁浮点计算；账务变动与流水写入必须在同一最小事务内，状态机流转优先采用第 2 档条件更新 `WHERE status = ?`。
- **安全禁区**：严禁读取输出或提交 `.env` / `.env.*` 真实凭据；严禁在代码中硬编码密钥与内部域名。

## 5. `z-skills` 研发工作流路由规则

> 新增功能或改变业务行为，且尚无已确认方案时，先用 `z-spec`。确认书面或对话方案并要求开工时，用 `z-execute`，无需再次确认。修复已发生的故障用 `z-debug`，只读调研用 `z-explore`，发布用 `z-deploy`。

| 触发场景 | 必读文档路径 |
|---|---|
| 总体架构与分期蓝图 | `docs/dev-spec/ARCHITECTURE.md` |
| 旧系统业务摸底参考 | `docs/dev-explore/2026-12-21-legacy-baseline.md` |
| 机制准入与多模型路由 | `z-skills/conventions/mechanism-gate.md`、`z-skills/conventions/model-routing.md` |

## 6. C 端（App/APK）/ B 端体验标准与全局配置红线（默认自动遵守）

> 以下标准已固化为本仓库长期工程基线；后续任何新功能设计与研发均默认遵守，**无需用户每次重复强调**。

1. **C 端 App 级体验与 APK 兼容硬约束（`h5-web/`）**
   - **视觉与交互**：统一深色黑金设计规范与 `Tailwind CSS` 原子化样式；所有列表/详情页默认具备骨架屏（Skeleton）加载态、下拉刷新、页面转场动效及底部/顶部安全区（`safe-area-inset`）适配；PC 浏览器访问时保持居中手机视口体验。
   - **APK（Capacitor）兼容**：禁止使用破坏 Android WebView 的桌面端专属特性（如 `window.open` 新开多标签页、写死绝对域名或 `alert/confirm` 原生阻塞弹窗）；路由与导航需兼容 Android 物理返回键回退栈及沉浸式状态栏预留。
2. **B 端管理后台体验基线（`admin-web/`）**
   - 对齐 `Vue Pure Admin` 商业中后台标准：具备多标签页（Tabs）、面包屑、折叠侧边栏、主题切换及统一搜索栏/表格/弹窗表单契约；表单字段必须与后端 DTO 严格一致，禁止展示后端未入库的“假字段”。
3. **全局参数联动红线（`sys_config`）**
   - 新增或修改任何 `sys_config` 全局运营参数时，**必须同步打通后端业务读取（`SysConfigQueryApi` + 异常/范围兜底）与 C 端公开接口 `/api/v1/h5/public/config` 实时生效**，严禁只做后台 CRUD 导致前后端“两张皮”。
