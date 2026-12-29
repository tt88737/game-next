# Spec 35: 第二批 P1 体验与运营效率升级（提案 #4/#5）

## 1. 目标范围
落地 `docs/prd/product-discovery-batch1.md` 中的 P1 提案 #4 与 #5：
1. **提案 #4（C 端彩票、活动与 VIP 体验升级）**：
   - `LotteryPage.vue`：顶部彩种期号与封盘倒计时吸顶；修复 `WinGo 5m/10m` 与长龙助手布局遮挡；`0` 余额下注弹出「余额不足 · 立即充值享福利」主引导卡；为每个彩种增加轻量 `玩法说明 (?)` 弹窗；开奖走势每行增加「大小 / 单双 / 红绿紫」可视化徽章及近 20 期冷热占比统计条。
   - `ActivityPage.vue`：将 15 个单行横向折叠 Tab 升级为「分类筛选（全部 / 新手 / 充值 / 返利 / 抽奖）+ 垂直/宫格卡片入口」，确保所有活动清晰曝光；「每日签到」未达充值门槛时按钮明确显示「去充值 ¥100 解锁签到」并支持点击跳转充值。
   - `VipPage.vue`：VIP0 玩家首屏高亮展示「VIP1 升级权益对比预览 + 立即充值冲刺 VIP1」转化按钮。
2. **提案 #5（B 端菜单规范、全局搜单与批量运营工具）**：
   - **后端**：
     - `V32__init_p1_ops_and_task_guard.sql`：`act_task_config` 新增 `turnover_multiplier`（打码倍数）与 `daily_budget_limit`（单日预算上限，0 不限）；统一 `sys_menu` 菜单命名与页签一致。
     - `AdminGameController` / `AdminGameConfigService`：校验玩法编辑时 `maxBet <= periodMaxBet`；新增 `POST /api/v1/admin/game/lottery/plays/batch-update`（批量启停/调限红）与 `POST /api/v1/admin/game/lottery/plays/sync-kind`（同类型彩种如 `WINGO` 一键同步赔率与限红到 `TRX_WINGO`）。
     - `AdminActivityController` / `TaskReliefService`：任务配置支持 `turnoverMultiplier` 与 `dailyBudgetLimit`（领奖时校验当日总发放不超过 `dailyBudgetLimit` 并按 `turnoverMultiplier` 增加打码量）；救济金支持 `POST /api/v1/admin/activity/relief-configs` 新增/更新与 `DELETE /api/v1/admin/activity/relief-configs/{id}` 删除。
   - **B 端 (`admin-web`)**：
     - `MenuSearchModal.vue`（`Ctrl+K`）：支持常见菜单拼音首字母/别名搜索（如 `czsh`、`txsh`、`bd`、`vip`），并支持输入会员账号或单号快捷跳转对应搜索页。
     - `game/plays/index.vue`：新增列表状态快捷 Switch、勾选批量修改限红/启停弹窗、「一键同步 WinGo -> TrxWinGo」按钮，以及 `单注最大金额 <= 单期累计限红` 实时表单校验。
     - `activity/tasks/index.vue`：支持任务编码自动生成、配置流水倍数与单日预算上限；救济金 Tab 开放「新增阶梯」与「删除阶梯」。
