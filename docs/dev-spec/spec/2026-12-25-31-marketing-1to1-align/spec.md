---
spec_id: 2026-12-25-31-marketing-1to1-align
status: Implemented
risk_triggers: [money, state]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-25-30-automation-ops-bethistory]
replaces:
replaced_by:
related_bugs: []
---

# 1:1 对齐第二批：邀请阶梯、每日流水榜、存钱罐、复充返利与独立记录子列表 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 邀请有效充值阶梯奖金 | 新增 `act_invitation_tier`（预置 3 档），H5 展示有效充值下级数与阶梯领奖（`act_reward_claim` 防重领） | 1:1 比对第二批 #4 |
| R2 | 每日流水排行榜与存钱罐 | 新增 `GET /h5/activity/daily-rank`（Top 榜单与昨日宝箱领奖）；新增 `act_piggy_bank`（下注结算自动按比例蓄水，满额一键提取） | 1:1 比对第二批 #4 |
| R3 | 日常复充返利与独立记录 | 新增 `act_redeposit_tier`（每日/周期复充阶梯领奖）；VIP、洗码、推广中心页面各自提供独立领取/结算记录子列表；后台新增 `/activity/marketing-1to1`（`menu=71`）配置阶梯 | 1:1 比对第二批 #4/#5 |
