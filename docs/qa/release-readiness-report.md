# `game-next` 全链路端到端验证与上线就绪报告

- **验证时间**：`2026-12-29`
- **基线版本**：`V1`–`V41`（Spec `01`–`47`）
- **整体结论**：**LOCAL_READY（本地全链路 E2E `25/25`、后端回归 `69/69`、生产配置阻塞项已修复；待 CEO 在生产环境注入真实密钥、完成外部三方沙箱实测及出正式签名 APK 后即可放量上线）**

---

## 一、本轮发现并修复的生产部署阻塞项

| # | 文件路径 | 原风险/阻塞问题 | 修复内容 |
| :--- | :--- | :--- | :--- |
| 1 | `backend/app-bootstrap/src/main/resources/application-prod.yml` | 强依赖 `REDIS_HOST`，但 `docker-compose.yml` 只传了 `SPRING_DATA_REDIS_HOST`，生产容器启动会直接报错崩溃 | 改为 `${REDIS_HOST:${SPRING_DATA_REDIS_HOST:redis}}` 与 `${REDIS_PORT:${SPRING_DATA_REDIS_PORT:6379}}` 双兼容 |
| 2 | `backend/app-bootstrap/src/main/resources/application.yml` | 上传目录未在主配置中显式绑定环境变量 | 增加 `game-next.upload.dir: ${UPLOAD_DIR:uploads}` |
| 3 | `backend/Dockerfile` | 以非 root 用户 `gamenext` 运行，未预先创建并授权 `/app/uploads`，线上图片上传会报权限错误 | 在 `USER gamenext` 前增加 `mkdir -p /app/uploads && chown -R gamenext:gamenext app.jar /app/uploads` |
| 4 | `docker-compose.yml` | 未挂载上传目录持久化卷（容器重建即丢失凭证/Banner 图）；未传 `REDIS_HOST`/`REDIS_PORT`/`UPLOAD_DIR` | 新增 `uploads_data:/app/uploads` 卷挂载及对应环境变量 |
| 5 | `admin-web/nginx.conf`、`h5-web/nginx.conf` | 缺失 `/uploads/` 反向代理（图片直接落入 SPA `index.html`）且未设 `client_max_body_size`（默认 1MB 会拦截 5MB 上传） | 双端 Nginx 新增 `client_max_body_size 10m;` 与 `location /uploads/` 反向代理至 `http://backend:8810/uploads/` |
| 6 | `backend/scripts/prod-cleanup.sql`、`docs/deploy-and-apk-guide.md` | 仍停留在 `V1~V26` 说明，未清洗 V40 演示 `.gamenext.example` 域名/APK 记录；本地签名变量名文档误写为 `ANDROID_KEYSTORE_FILE` | 升级至 `V1~V41`，新增第 7 步停用演示域名池与 APK 分包；文档修正为与 `build.gradle` / CI 一致的 `ANDROID_KEYSTORE_PATH` |

---

## 二、全链路端到端业务闭环验证（实测结果）

- **复跑脚本**：`scripts/e2e-full-closure.ps1`（参数化 `-BaseUrl`，无硬编码生产密钥）
- **实测环境**：`http://127.0.0.1:8810`（MySQL 8.0.46，`V1`–`V41` 实库）
- **实测账号**：代理 A `e2e_ag_1798552196`（ID `6`）、玩家 B `e2e_pl_1798552196`（ID `7`），流程末尾已自动标记 `isTest = 1`
- **汇总**：**`PASS=25 | FAIL=0 | TOTAL=25`**

| 环节 | 验证项 | 结果 | 实测关键证据 |
| :--- | :--- | :--- | :--- |
| **1. 安全门禁** | 健康检查 / 未登录访问 B&C 端 / 管理员登录 | **PASS (4/4)** | `status=UP`；未授权访问均返回 `HTTP 401`；管理员登录成功签发 JWT |
| **2. 落地页与裂变** | `store-main` 访问与点击埋点 / 代理 A 注册 / 邀请码注册玩家 B | **PASS (4/4)** | `click` `2 -> 3`；代理邀请码 `MZNF84EX` 成功绑定下级玩家 B |
| **3. 充值与账变** | 拉取启用通道 / 创建 `500.00` 充值单 / 后台审核 / 账变流水 | **PASS (4/4)** | 通道 `BANK_TRANSFER`；审核后余额 `0.0000 -> 500.0000`，流水 `total=1` |
| **4. 彩票下注与代理穿透** | 获取期号 / WinGo 下注 `100.00` / 后台注单核对 / 代理直属穿透 | **PASS (4/4)** | 余额 `500.0000 -> 400.0000`；后台注单可查；直属穿透显示 `directCount=1, totalRecharge=500.0000`（`totalValidBet` 仅统计 `status IN (1, 2)` 已结算注单，未开奖前为 `0.0000`，见 `AgentCenterStatsMapper.java`） |
| **5. 保险箱与代理申请** | 保险箱转入转出 `50.00` / 提交高级代理申请 / 后台审核通过 | **PASS (3/3)** | 保险箱余额达 `50.0000` 后转出，主钱包精确恢复 `400.0000`；代理申请审核通过 |
| **6. 提现与风控门禁** | 绑定银行卡 / 提现打码量拦截验证 / 后台清零打码量 / 提现 `100.00` 审核出款 | **PASS (3/3)** | 首次提现正确拦截（`剩余打码量未清零，暂不可提现`）；清零后下单并审核通过（`wdStatus=1`），最终余额 `300.0000`、`frozen=0.0000` |
| **7. 报表与返佣试算** | 10 项经营/财务报表对账 / 净负盈利返佣 `dryRun=true` 试算 | **PASS (2/2)** | `dashboard`/`daily`/`cohort`/`first-withdraw`/`withdraw-turnover`/`reward-overview`/`safe-daily`/`ltv-lifecycle`/`trial-roi`/`login-active` 全部 `10/10` 通过；试算 `code=0` |
| **8. 测试数据标识** | 标记 E2E 账号 `isTest=1` | **PASS (1/1)** | ID `6` / `7` 已标记，可供 `prod-cleanup.sql` 统一清洗 |

### 资金守恒对账表（玩家 B，ID `7`）

| 变动节点 | 变动金额 | 变动后可用余额 | 冻结余额 | 保险箱 |
| :--- | :---: | :---: | :---: | :---: |
| 初始注册 | `0.0000` | `0.0000` | `0.0000` | `0.0000` |
| 充值审核通过 | `+500.0000` | `500.0000` | `0.0000` | `0.0000` |
| WinGo 下注扣款 | `-100.0000` | `400.0000` | `0.0000` | `0.0000` |
| 保险箱转入 / 转出 | `-50.0000` / `+50.0000` | `400.0000` | `0.0000` | `0.0000`（峰值 `50.0000`） |
| 提现审核出款 | `-100.0000` | **`300.0000`** | **`0.0000`** | `0.0000` |

---

## 三、自动化构建与测试基线

- **后端全量回归**：`mvn test -B`（9 个模块）→ **`BUILD SUCCESS`**（`Tests run: 69, Failures: 0, Errors: 0, Skipped: 0`，耗时 `03:21 min`）。
- **管理后台构建**：`admin-web` `pnpm build` → **通过**（`1879 modules transformed`，`51.36s`，含 4 个合作伙伴 SVG 徽标资源）。
- **H5 与 Android 同步**：`h5-web` `pnpm build` 与 `npx cap sync android` 已于 Spec 44–47 验收时通过（本轮未修改 `h5-web` 源码）。

---

## 四、`saas-release-checklist` 上线检查矩阵

### 1. 配置与密钥安全
- [x] 代码仓库无硬编码生产密钥、Token 或真实数据库连接串；`.env.prod.example` 与部署变量一致。
- [x] CORS 已在 `SecurityConfig.java` 中过滤 `*`，仅允许配置域名列表。
- [x] **已修复**：`application-prod.yml`、`docker-compose.yml`、双端 `nginx.conf`、非 root `/app/uploads` 权限。
- [ ] **待 CEO 上线前执行**：在服务器复制 `.env.prod.example` 为 `.env`，填入强密码、32 位以上随机 `JWT_SECRET` 与正式 HTTPS 域名；配置宿主机前置 Nginx/Caddy SSL 证书。

### 2. 数据库与迁移
- [x] `V1`–`V41` Flyway 迁移已在本地 MySQL 8.0 实库连续迁移通过。
- [x] 核心业务表均含主键、查询索引及关键幂等唯一索引（如 `uk_profit_rebate_period_agent`、`uk_landing_page_code`、`uk_domain_url`）。
- [ ] **待 CEO 上线前执行**：首次生产建库启动后运行 `backend/scripts/prod-cleanup.sql` 清洗演示数据；配置每日 MySQL 自动备份（含 `uploads_data` 卷）。

### 3. 认证、计费与防滥用
- [x] 管理端与 C 端私有接口均已通过服务端 JWT/RBAC 鉴权与 `401` 拦截验证。
- [x] 支付与三方游戏回调已实现验签与幂等控制（`application-prod.yml` 强制 `allow-empty-callback-secret: false`）。
- [x] 提现打码量门禁、资金行锁扣减、Google 2FA 强制绑定、管理端 IP 白名单均已就绪。
- [ ] **待 CEO 上线前执行**：修改默认 `admin` 密码为强密码；开启全局管理员 Google 2FA；配置运维出口 IP 白名单。

### 4. 构建、外部联调与移动端出包
- [x] 全量 `mvn test` (`69/69`)、`admin-web` 构建、全链路 E2E (`25/25`) 全部通过。
- [x] 健康检查 `/api/v1/health` 仅返回 `{"status":"UP"}`，不泄露内部状态。
- [ ] **待 CEO 上线前执行（本机无 Docker 与 Android SDK）**：
  1. 在管理后台填入**真实三方商户密钥**（主支付商、主游戏商、不卡短信 `buka`、阿里云邮件 `aliyun_dm`），各跑一笔真实小额沙箱/回调实测；
  2. 在 GitHub 仓库配置 `ANDROID_KEYSTORE_*` Secrets，通过 Actions（`Build Android APK`）打出正式签名 Release APK 并做真机安装验收；
  3. 生产放量前建议接入外部日志/告警平台（如 Sentry / Prometheus / 阿里云监控）。

---

## 五、CEO 正式上线 5 步执行手册

1. **准备服务器**：安装 Docker & Docker Compose，克隆 `https://github.com/tt88737/game-next.git`，复制 `.env.prod.example` 为 `.env` 并填写真实强密钥与正式域名。
2. **启动栈并清洗演示数据**：执行 `docker compose up -d --build`，待 `backend` 健康后导入 `backend/scripts/prod-cleanup.sql`。
3. **后台安全加固**：登录管理后台 → 修改 `admin` 密码 → 开启管理员强制 Google 2FA 并绑定 → 添加办公/运维 IP 白名单。
4. **接入真实三方并冒烟**：配置至少 1 家主支付商、1 家主游戏商、短信/邮件凭证 → 在线上域名用 `-BaseUrl` 跑 `scripts/e2e-full-closure.ps1`（或人工走一笔小额真金充提）并核对真实回调日志。
5. **出正式 APK 与备份**：在 GitHub Actions 触发 `Build Android APK`（填入正式 API 域名与 `release`），真机验证安装与登录充提；同时在服务器配置每日 `mysqldump` 与 `uploads_data` 定时备份。
