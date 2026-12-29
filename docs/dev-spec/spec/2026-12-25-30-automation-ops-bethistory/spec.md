---
spec_id: 2026-12-25-30-automation-ops-bethistory
status: Implemented
risk_triggers: [money, state, auth]
tech_stack: [spring-cloud, mysql, vue3-web, vue3-h5]
depends_on: [2026-12-25-29-admin-profile]
replaces:
replaced_by:
related_bugs: []
---

# 1:1 对齐第一批：定时调度、后台运营操作、文件上传与 H5 全局投注/收藏 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 后端定时任务与报表口径 | 新增 `SafeInterestScheduler`（每日派息）、`ChampionshipSyncScheduler`（到期自动结算派奖）、`SiteMessageCleanupScheduler`（过期站内信清理）；`dashboard`/`daily`/`advanced`/`agent` 报表默认剔除 `is_test=1` | 1:1 比对第一批 #1 |
| R2 | 后台运营、VIP编辑、上传与游戏报表 | 会员列表新增启用/禁用与重置密码；VIP配置支持编辑门槛与礼金；新增安全本地图片上传接口 `/admin/common/upload` 与 `/h5/common/upload`；新增游戏维度盈亏报表 `/admin/reports/game` 与 CSV 导出（`menu=70`, `report:game:list`） | 1:1 比对第一批 #2 |
| R3 | H5 全局投注历史与收藏/最近游玩 | 新增 `GET /h5/game/bet-history` 与 `/bet-history` 页面；`V27` 新增 `member_game_favorite` 与 `member_game_recent`，首页大厅支持游戏收藏星标与「收藏/最近游玩」筛选 | 1:1 比对第一批 #3 |
