# Spec 44: 全维度经营与财务专项报表中心（V38）

## 1. 目标范围
合并收敛旧项目 `report-management` 中散落的专项统计报表，构建高内聚的财务与经营决策中心：
1. **财务专项报表（`/report/finance-analytics`，菜单 `79`）**：
   - 首提报表（`GET /api/v1/admin/report/first-withdraw`）：每日首提人数、首提总额、首提占比。
   - 每日提现与打码（`GET /api/v1/admin/report/withdraw-turnover`）：每日提现笔数、通过率、提现金额与有效投注打码汇总。
   - 系统赠送成本总览（`GET /api/v1/admin/report/reward-overview`）：按活动/VIP/洗码/返佣/优惠赠送汇总平台每日彩金支出与占比。
   - 保险箱日报（`GET /api/v1/admin/report/safe-daily`）：每日转入、转出、日结派息汇总。
2. **多维分析报表扩展（`/report/advanced`）**：
   - 会员 LTV 生命周期（`GET /api/v1/admin/report/ltv-lifecycle`）：按注册日/渠道统计累计充值、累计提现、净贡献、ARPU/ARPPU。
   - 试玩转化与 ROI 测算（`GET /api/v1/admin/report/trial-roi`）：试玩人数 -> 注册 -> 首充转化及按渠道 ROI 测算。
   - 登录活跃与同号排查（`GET /api/v1/admin/report/login-active`）：每日 DAU / 登录频次及同手机号异常关联排查。
3. **统一可视化与导出**：全部报表支持 `excludeTest` 开关、时间范围筛选、`TrendChartCard` SVG 图表与 `exportCsv` 导出。
