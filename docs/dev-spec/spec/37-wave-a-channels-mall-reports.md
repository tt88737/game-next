# Spec 37 (Wave A): 通道熔断与阶梯加赠、报表可视化导出、爆奖氛围与商城/洗码/推广升级

## 1. 目标范围
1. **支付通道健康度监控、自动熔断与充值阶梯加赠（`V34`）**：
   - `finance_pay_channel` 扩展 `weight`（调度权重）、`fail_threshold`（连续失败熔断阈值，0 不熔断）、`consecutive_fails`（当前连续失败数）、`circuit_open_until`（熔断截止时间）、`bonus_tiers_json`（阶梯加赠规则，如 `[{"minAmount":500,"bonusRate":0.02},{"minAmount":2000,"bonusRate":0.03}]`）。
   - `AdminFinanceController` / `FinancePayChannelService`：通道列表返回近 24h 订单成功率与熔断状态，支持编辑权重/熔断阈值/阶梯加赠及手动重置熔断；充值订单创建与审核入账时按命中最高阶梯加赠比例计算赠送彩金；通道拉单/回调连续失败达到阈值时自动触发熔断。
   - H5 `RechargePage.vue` 展示通道阶梯加赠角标与实时预计赠送金额。
2. **B 端运营报表可视化与统一 CSV 导出（`admin-web`）**：
   - 新建轻量零依赖 `TrendChartCard.vue`（SVG 响应式折线图/柱状图，支持悬停 Tooltip）。
   - `/report/daily`、`/report/agent`、`/report/game` 接入可视化趋势图/对比柱状图，并为 `/report/daily` 与 `/report/agent` 补齐「导出 CSV」按钮。
3. **C 端爆奖氛围、三方试玩与二线高频页面升级（`h5-web` + `backend`）**：
   - **首页（`/home`）**：新增顶部实时累计奖池滚动数字与玩家中奖喜报跑马灯（后端 `H5PublicConfigController` 或 `H5GameController` 提供脱敏近期爆奖播报列表）；三方游戏卡片支持「试玩（`DEMO`）」与「立即游戏（`REAL`）」双入口（复用 `GameSimDialog` 或 `launch` demo 模式）。
   - **积分商城（`/mall`）**：`V34` 修复默认商品本地 SVG 封面并新增虚拟彩金券商品与 1 期进行中夺宝；`MallService` 在夺宝满员自动开奖后自动创建下一期夺宝；前端积分不足时置灰兑换按钮并增加积分获取规则与跳转入口。
   - **洗码页（`/wash`）**：待领 `< ¥1.00` 时置灰“一键洗码”并展示距门槛进度条与「去投注累计洗码」引导；增加 VIP 0~10 洗码率阶梯对比表。
   - **推广代理页（`/promotion`）**：使用前端 Canvas 实时合成带用户专属邀请二维码的裂变海报支持「一键保存海报」；下级列表新增「已注册未首充」快捷筛选标签；完善代理自建礼包码规则与扣款说明。
