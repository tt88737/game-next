# Spec 39 (Wave C): Cohort 留存矩阵、同设备指纹风控、代理反自刷与补签卡/安装礼

## 1. 目标范围
1. **Cohort 留存队列分析（`module-report` + `admin-web`）**：
   - `AdminAdvancedReportController` 新增 `GET /api/v1/admin/report/cohort`（支持 `days` 7/14/30、`channelCode`），按注册日统计 `regCount` 及 `D1`/`D3`/`D7`/`D14`/`D30` 留存人数与留存率。
   - `admin-web/src/views/report/AdvancedReportView.vue` 新增「Cohort 留存矩阵」Tab，按留存率高低渲染热力底色。
2. **轻量设备指纹与同设备关联排查（`V36` + `module-member` + `h5-web` + `admin-web`）**：
   - `member_login_log` 新增 `device_fp`；H5 登录/注册携带 `deviceFp`（或请求头 `X-Device-Fp`）写入登录日志。
   - `AdminMemberRiskController` 新增 `GET /api/v1/admin/member/risk/same-device`；`RiskControlView.vue` 新增「同设备指纹关联」Tab。
3. **代理返佣模式与反自刷门禁（`V36` + `module-member` + `admin-web`）**：
   - `sys_config` 预置 `rebate_calc_mode`（`BET`/`PROFIT`）与 `rebate_anti_self_brush`（`1`/`0`）。
   - `MemberGrowthService` 返佣结算时校验同 IP/同设备上下级自刷剔除；B 端 `growth/rebate-config/index.vue` 增加模式切换与反自刷门禁配置卡。
4. **连续签到补签卡与客户端安装见面礼（`V36` + `module-activity` + `h5-web`）**：
   - `H5ActivityController` 新增 `POST /api/v1/h5/activity/check-in/makeup`（消耗积分 `checkin_makeup_score_cost` 补签）与 `POST /api/v1/h5/activity/app-install-bonus/claim`（幂等领取一次客户端/PWA 见面礼）。
   - `h5-web/src/pages/activity/ActivityPage.vue` 集成「积分补签」与「安装客户端领见面礼」卡片。
