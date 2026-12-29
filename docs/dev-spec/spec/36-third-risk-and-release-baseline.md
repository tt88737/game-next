# Spec 36: 上线前风控增强与生产安全基线对齐（V33）

## 1. 目标范围
1. **三方厂商级准入黑名单与异常盈利告警（`V33`）**：
   - 新增 `game_third_blacklist` 表，并在三方游戏启动（`ThirdGameService`）时拦截被封禁指定厂商的会员。
   - 后台新增 `/game/third-risk`（`ThirdRiskView.vue`）：支持「厂商级黑名单」增删查，以及「三方大额盈利/高倍异常告警」实时看板（查询高倍或大额中奖注单，支持一键将异常会员拉入该厂商黑名单）。
2. **生产安全基线（`saas-release-checklist`）**：
   - 核查并完善 `application-prod.yml` 与 `.env.example`，确保生产环境强制依赖环境变量注入 `DB_PASSWORD`、`JWT_SECRET`、`REDIS_HOST` 等敏感配置，禁止弱默认密钥进入生产。
