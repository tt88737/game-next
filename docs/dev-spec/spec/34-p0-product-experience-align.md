# Spec 34: 第一批 P0 产品体验重塑与商业闭环优化（提案 #1/#2/#3）

## 1. 目标范围
落地 `docs/prd/product-discovery-batch1.md` 中的全部 3 项 P0 提案：
1. **提案 #1（C 端门面与个人中心重塑）**：
   - 清理 `V31` 中的历史研发测试公告并更新默认欢迎公告；为 `ops_banner` 与 `game_third_catalog` 补齐本地高清 SVG 视觉封面（`h5-web/public/assets/...`）。
   - `HomePage.vue` 首屏置顶“新手首充福利”转化卡片与精选主推游戏卡片（隐藏后台厂商编码），快捷功能收拢为 4 宫格；全站隐藏刺眼的白色原生横向滚动条；底部导航栏固定吸底。
   - `ProfilePage.vue` 重构：资产卡片内置“充值 / 提现”主按钮；21 项长列表重塑为“常用金刚区 6 宫格 + 分组功能卡”；清理 `Ledger 流水`、`UTR补单`、`多客服分流` 等 B 端/海外术语。
2. **提案 #2（C 端充提本地化与掉单闭环）**：
   - 清理 `RechargePage.vue`、`WithdrawPage.vue`、`BankCardsPage.vue`、`SelfServicePage.vue` 中的 `UTR`、`UPI`、`IFSC`、`冻结账户快照` 等海外/开发术语，统一为 CNY 盘口通俗文案（“转账回单号/TxID”、“收款账户/银行卡”）。
   - `RechargePage.vue`：USDT 通道支持实时汇率换算展示；提交充值订单后弹出/展示“收银台付款卡”（支付倒计时、一键复制金额/地址、常驻“已付款未到账？点此自助补单”携带单号跳转 `/self-service`）。
   - `SelfServicePage.vue`：支持下拉关联待确认充值单号，并将“凭证 URL”升级为支持本地图片上传（对接 `POST /api/v1/h5/common/upload`），标明预计审核时长。
   - `WithdrawPage.vue` & `BankCardsPage.vue`：增加打码量说明与进度条、费率/最低提现提示；未绑卡时主按钮改为可点击跳转绑卡页；银行卡支持常用银行快捷选择并提升黑金按钮对比度。
3. **提案 #3（B 端工作台待办雷达、会员侧滑抽屉与表格 Bug 修复）**：
   - 后端 `DashboardReportVO`（`ReportService.getDashboard`）新增 4 个实时待办统计：`pendingRechargeCount`、`pendingWithdrawCount`、`pendingReplenishCount`、`pendingWorkOrderCount`。
   - 后端 `MemberPageQuery`、`RechargePageQuery`、`WithdrawPageQuery` 统一支持 `userId` 或 `account`（`keyword`）联动查询。
   - `admin-web`：
     - 工作台 `/dashboard` 首屏顶部新增“实时待办横条”，显示待审充值/提现/补单/工单数，点击带 `?status=PENDING` 直达对应审核页。
     - 修复 `/ops/replenishment` 状态列空白与 `/activity/tasks` 任务类型列空白 Bug，优化充提/补单表格列宽，防止窄屏下右侧固定操作列遮挡金额与状态列。
     - 新增共享组件 `MemberQuickDrawer.vue`（会员全景侧滑抽屉：基础资料、余额与打码、最近充提与账变、提现卡与下级），在充值、提现、补单列表点击会员 ID/账号直接呼出；充提列表支持路由 Query 状态初始化与 `keep-alive` 筛选记忆。
     - `/member/list` 操作列收敛为“详情 + 人工加减款 + 更多▾”，详情弹窗扩充账变流水与充提记录页签。
