# Spec 46: 推广渠道、多域名防封池与 APK 分包管理（V40）

## 1. 目标范围
对齐旧项目 `promotion-management` 与 `website-management` 核心推广基础设施：
1. **数据库变更（`V40__init_domain_pool_and_apk_hub.sql`）**：
   - 新增 `ops_domain_pool`（多域名防封池，预置主备演示记录）。
   - 新增 `ops_app_download`（渠道 APK 下载与分包表，预置默认 Android 渠道记录）。
   - 新增菜单 `81`（`域名池与APK分包`，`/ops/promotion-hub`，`ops:promo:list`）与按钮权限 `163`（`ops:promo:save`）。
2. **后端与 B 端**：
   - 域名池 CRUD、一键切主备、健康检测；APK 分包 CRUD；渠道推广效果转化报表（含下载量、注册、首充、复充、净盈亏）。
   - 免登录 H5 公开接口：`GET /api/v1/h5/public/active-domain`、`GET /api/v1/h5/public/app-download`、`POST /api/v1/h5/public/app-download/{id}/track`。
