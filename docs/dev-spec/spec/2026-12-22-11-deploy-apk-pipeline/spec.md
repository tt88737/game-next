---
spec_id: 2026-12-22-11-deploy-apk-pipeline
status: Implemented
risk_triggers: [deploy]
tech_stack: [spring-cloud, mysql, redis, vue3-web, vue3-h5, capacitor-android]
depends_on: [2026-12-21-08-h5-app-capacitor, 2026-12-21-10-audit-security]
replaces:
replaced_by:
related_bugs: []
---

# 容器化生产部署编排与 Android APK 出包流水线 Spec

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

**需求**：为 `game-next` 提供标准可落地的生产容器化部署编排（`Dockerfile` + `docker-compose.yml` + Nginx 反向代理）及 Android APK 自动化出包流水线与操作指南。

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 后端容器化 | 新增 `backend/Dockerfile`（Maven + JDK 21 多阶段构建 -> JRE 21 运行），使用非 root 用户与 `/actuator/health` 或端口探活，参数全部由环境变量注入 | 已确认：生产部署基线 |
| R2 | 双前端容器与 Nginx | 新增 `admin-web/Dockerfile`、`admin-web/nginx.conf`、`h5-web/Dockerfile`、`h5-web/nginx.conf`：支持 Vue Router `history` 模式 `try_files` 回退、静态资源缓存及 `/api/` 反代至 `backend:8810` | 已确认：前后端同域部署 |
| R3 | 一键编排与环境变量模板 | 新增 `docker-compose.yml`（`mysql:8.0`、`redis:7-alpine`、`backend`、`admin-web`、`h5-web`）与 `.env.prod.example`（所有密钥/密码使用占位符，严禁硬编码真实凭据） | 已确认：安全红线 |
| R4 | Android APK 出包流水线 | 新增 `.github/workflows/android-apk.yml`（支持手动触发并输入 `VITE_API_BASE_URL` 自动构建 H5 -> `cap sync android` -> Gradle 打出 `.apk` 上传 Artifact）及 `docs/deploy-and-apk-guide.md` | 已确认：解决本地无 Android SDK 出包需求 |

**不做**：不直接推送到任何远程服务器或云平台（仅生成并校验工程产物）；不提交真实 `.env` 密钥文件。

---

## §2 现状

- 当前 `game-next` 缺少 `Dockerfile`、`docker-compose.yml`、Nginx 配置与 CI APK 构建工作流；
- `backend/app-bootstrap/src/main/resources/application.yml` 已支持 `SERVER_PORT`、`DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`JWT_SECRET` 环境变量覆盖。

---

## §3 决策与机制清单

| 机制 | 结论 | 位置 | 依据规则 | 防的具体失败场景 / 不加的理由 |
|---|---|---|---|---|
| 多阶段 Docker 构建 + `.dockerignore` | 加 | `*/Dockerfile`, `.dockerignore` | R1, R2 | 防止把宿主机 `node_modules`/`target`/`android` 打进镜像导致构建缓慢或体积膨胀 |
| Compose `healthcheck` + `service_healthy` | 加 | `docker-compose.yml` | R3 | 防止后端先于 MySQL 就绪启动导致 Flyway 连接失败退出 |
| 真实密码硬编码进 Compose | 不加 | `docker-compose.yml` | R3 | 安全红线：强制通过 `.env` 注入并校验必填变量 `${VAR:?}` |

---

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 依赖 | 并发组 | 验收方式 |
|---|---|---|---|---|---|
| T1 容器化与 Nginx 编排 | `backend/Dockerfile`、`admin-web/Dockerfile+nginx.conf`、`h5-web/Dockerfile+nginx.conf`、`docker-compose.yml`、`.env.prod.example`、`.dockerignore` | `game-next/**`（仅新增部署文件） | 无 | A | `docker compose config`（如本机有 Docker）或语法/路径静态核验 |
| T2 APK CI 流水线与上线指南 | `.github/workflows/android-apk.yml`、`docs/deploy-and-apk-guide.md` | `game-next/.github/**`, `game-next/docs/**` | 无 | A | YAML 语法与路径核验 |
| T3 独立审查与归档 | Review 报告 | `docs/dev-spec/**` | T1, T2 | B | `code-reviewer` PASS |
