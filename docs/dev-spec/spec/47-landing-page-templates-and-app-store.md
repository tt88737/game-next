# Spec 47: 落地页模板引擎与仿应用商店下载页（V41）

## 1. 目标范围
对齐旧项目 `app-store-imitation-list`、`home-partners-list` 等高转化投放落地页能力：
1. **数据库变更（`V41__init_landing_pages_and_partners.sql`）**：
   - 新增 `ops_landing_page`（落地页配置表，预置 `store-main` 仿应用商店页、`bonus-100` 首充领彩金页、`vip-blackgold` 尊享黑金页 3 套模板）。
   - 新增 `ops_site_partner`（首页合作伙伴/合规认证徽标表，预置 4 条徽标）。
   - 新增菜单 `82`（`落地页与站点模板`，`/ops/landing-pages`，`ops:landing:list`）与按钮权限 `164`（`ops:landing:save`）。
2. **后端与双端**：
   - 后台 CRUD 管理落地页与合作伙伴徽标，一键复制 `/lp/{pageCode}` 推广链接并查看 PV、点击数与 CTR。
   - H5 端新增免登录公开落地页路由 `/lp/:code`（`LandingPage.vue`），支持高还原仿 Google Play / App Store 界面、首充彩金页、尊享黑金页 3 套模板与点击转化埋点。
