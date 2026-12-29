# Spec 38 (Wave B): 沉默会员唤醒引擎、首充负盈利兜底与锦标赛阶梯热场

## 1. 目标范围
1. **沉默/流失会员自动唤醒引擎（`V35` + `module-member` + `admin-web`）**：
   - `AdminMemberController` 新增：
     - `GET /api/v1/admin/member/wakeup-radar`：支持按 `inactiveDays`（如 3/7/14/30 天未登录，或“注册满 N 小时未首充”模式 `onlyNeverRecharged`）、`minHistoryRecharge` 筛选高潜流失会员（返回会员ID、账号、最后登录/注册时间、历史总充值、可用余额）。
     - `POST /api/v1/admin/member/wakeup-batch`：接收 `{ userIds: List<Long>, sendSiteMessage: boolean, messageTitle, messageContent, bonusAmount, turnoverMultiplier }`，在事务内批量发送站内信（写入 `sys_site_message`）及可选发放唤醒彩金（增加余额与打码量并写 `finance_wallet_ledger`）。
   - `admin-web/src/views/member/GroupsVisitsView.vue`：新增「流失唤醒雷达」Tab，支持一键筛选并勾选批量发站内信/发唤醒彩金。
2. **首充当日净负盈利兜底包（`V35` + `module-activity` + `h5-web`）**：
   - `V35` 预置 `sys_config`：`first_recharge_loss_back_enabled`、`first_recharge_loss_back_rate`（默认 `0.10`）、`first_recharge_loss_back_max`（默认 `188.00`）。
   - 后端新增 `FirstRechargeLossBackService`（含定时/手动触发结算及 H5 端查询/领取 `GET/POST /api/v1/h5/activity/first-loss-back`）：计算会员首充当日（或最近首充日）有效投注净负盈利，达标后发放体验金（幂等写入 `act_reward_claim`，`act_code = 'FIRST_LOSS_BACK'`）。
   - `h5-web/src/pages/activity/ActivityPage.vue` 在新手福利区展示「首充包赔兜底」状态与一键领取。
3. **锦标赛多档奖励阶梯与榜单氛围（`V35` + `module-activity` + `h5-web` + `admin-web`）**：
   - `act_championship` 扩展 `reward_tiers_json` 与 `fill_virtual_bots`；后端锦标赛排行榜接口返回多档奖励比例及当前会员排名与距上一名差额（`gapToPrev`），开启热场且榜单不足 5 人时补充合规热场陪跑展示；B 端 `championship/index.vue` 支持配置奖励阶梯，C 端 `ActivityPage.vue` 展示“我的排名差额进度条”与多档奖励分布。
