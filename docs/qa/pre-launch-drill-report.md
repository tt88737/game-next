# `game-next` 本地可执行的上线前演练报告

- **演练日期**：2026-12-25
- **演练范围**：`prod` Profile 密钥强制拦截、全新空库 `V1~V26` Flyway 迁移与 `prod-cleanup.sql` 清洗演练、Android APK 本地 Gradle 构建探测。

---

## 一、 演练 1：`prod` Profile 缺失密钥快速失败门禁

- **演练命令**：在 `D:\antigravity\opc\game-next\backend` 设置 `SPRING_PROFILES_ACTIVE=prod` 并清空 `JWT_SECRET`、`DB_PASSWORD`、`CORS_ALLOWED_ORIGINS` 后启动 `app-bootstrap-1.0.0-SNAPSHOT.jar`。
- **实测结果**：**通过**（`PROD_FAILFAST_EXIT=1`，Spring Boot 启动因缺少必填环境变量直接拒绝启动，杜绝生产环境误用默认弱密钥）。

---

## 二、 演练 2：全新空库 `V1~V26` 迁移与 `prod-cleanup.sql` 清洗

- **演练过程**：
  1. 在本地 MySQL 创建全新空库 `game_next_drill`，使用 `app-bootstrap` 执行 Flyway `V1~V26` 全量迁移并验证 `GET http://127.0.0.1:8819/api/v1/health` 返回 `UP`。
  2. 首次执行 `prod-cleanup.sql` 时成功暴露并修复了一处脚本 Bug：`game_third_catalog` 表无 `update_time` 列导致第 38 行报错中止（已同步修复 `prod-cleanup.sql` 并对齐注释中的 `admin_google_auth_enabled`）。
  3. 复跑 `prod-cleanup.sql` 后核对数据状态，随后清理删除临时库 `game_next_drill`。
- **复跑实测结果**：**全部通过**
  - `CLEANUP_EXIT=0`
  - `MIGRATIONS=26`（`V1~V26` 全部成功）
  - `ACTIVE_GIFT=0`（测试口令红包 `GAMENEXT88` 已停用）
  - `ACTIVE_PAY=0`（预置 `MOCK` 与演示收款通道已停用）
  - `ACTIVE_GAME_SIM=0`、`ACTIVE_SIM_CAT=0`（`GAME_SIM` 模拟厂商及目录已停用）
  - `ACTIVE_NOTIFY=0`（预置 `Mock` 通知通道已停用）
  - `ACTIVE_TEST_CHAN=0`（演示渠道 `fb_ad_01` 已停用）

---

## 三、 演练 3：Android Debug APK 本地出包探测

- **演练命令**：在 `D:\antigravity\opc\game-next\h5-web\android` 执行 `.\gradlew.bat assembleDebug --no-daemon`。
- **实测结果**：**环境受限（BLOCKED_BY_LOCAL_ENV）**
  - Gradle 9.8.2 Wrapper 下载与工程配置正常完成；
  - 构建止步于 `:app:compileDebugJavaWithJavac`：`SDK location not found`（本机未安装 Android SDK，`ANDROID_HOME` 为空）。
  - **结论与建议**：Android APK 打包需通过已配置的 GitHub Actions 流水线（`.github/workflows/android-apk.yml`，自带 Android SDK）或在本地安装 Android SDK 后执行。
