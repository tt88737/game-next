# Spec 45: 完整代理与净负盈利/合伙人中心（V39）

## 1. 目标范围
对齐旧项目代理审核、团队合伙人、净负盈利返佣结算与直属穿透查询能力：
1. **数据库变更（`V39__init_agent_center_and_partner.sql`）**：
   - 新增 `member_agent_application`（代理申请与审核表）。
   - 新增 `member_partner_tier`（团队合伙人阶梯奖励表，预置 3 档默认阶梯）。
   - 新增 `member_profit_rebate_record`（代理净负盈利返佣结算台账，含 Carry-Over 结转字段）。
   - 新增菜单 `80`（`代理与合伙人中心`，`/growth/agent-center`，`growth:agent:list`）与按钮权限 `162`（`growth:agent:save`）。
2. **后端与双端**：
   - 后台 4 大 Tab（代理申请审核、团队合伙人阶梯、净负盈利返佣试算/结算、代理直属穿透查询）。
   - H5 推广页新增「合伙人阶梯进度卡片」与「申请成为高级代理」弹窗。
