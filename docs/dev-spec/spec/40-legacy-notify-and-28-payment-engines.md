# Spec 40: 公共代理 HTTP 客户端、短信/邮件补齐与 28 家旧版支付统一协议引擎

## 1. 目标范围
1. **公共三方 HTTP 客户端（`platform-common`）**：
   - 新增 `com.gamenext.common.http.ThirdHttpClient`：统一封装 `POST JSON`、`POST FORM`、`GET`，支持可选代理（`proxyHost`/`proxyPort`/`proxyUser`/`proxyPass`）、自定义请求头与连接/读取超时，屏蔽底层模板代码。
2. **短信 & 邮件对接补齐（`module-system`）**：
   - `SmsNotifyChannelProvider` 新增 `buka`（不卡国际短信）：完整对齐旧版 `BuKaSms` 协议（`Sign = md5(apiKey + apiSecret + timestamp)`、Header `Api-Key`/`Timestamp`/`Sign`、JSON body `{appId, numbers, content, orderId}`、`status == "0"` 判成功，支持代理配置）。
   - `EmailNotifyChannelProvider` 新增 `aliyun_dm`（阿里云邮件推送 HTTP API，HMAC-SHA1 签名）同时完全保留现有标准 SMTP（覆盖自建邮件与阿里云 SMTP）。
3. **28 家旧版支付商统一协议引擎（`module-finance` + `admin-web`）**：
   - 新增 `LegacyPaymentProfileRegistry`：内置旧版全部 **28 家** 上线运营过的支付商标准协议 Profile（`AG_PAY`, `CECO_PAY`, `CLOUDS_PAY`, `EASY_PAY`, `FINJA_PAY`, `GAAY_PAY`, `GLOBAL_PAY`, `HAPPY_PAY`, `HK_PAY`, `H_PAY`, `HP_PAY`, `INRU_PAY`, `MAGIC_PAY`, `OS_PAY`, `OX_PAY`, `RS_PAY`, `RUPEE_LINK_PAY`, `SEVEN77_PAY`, `SEVEN_DAY_PAY`, `SUPER_PAY`, `TB_PAY`, `THREE_C_PAY`, `T_PAY`, `TY_PAY`, `U_PAY`, `UU_PAY`, `VV_PAY`, `YAYA_PAY`），每家精确包含 `rechargePath`、`withdrawPath`、`queryPath`、`contentType(JSON/FORM)`、`signMode(MD5_ASCII_UPPER/MD5_ASCII_LOWER/MD5_CONCAT/HMAC_SHA256/RSA_SHA256)`、`signKeyParam`、`fieldMapping`、`successCode`。
   - 新增 `ConfigurableLegacyPaymentGatewayAdapter`（实现 `PaymentGatewayAdapter`，`gatewayCode = "LEGACY_CONFIG"` 并自动兼容路由器按 28 家编码路由）：支持真实 HTTP 下单、真实 HTTP 代付、回调多算法验签（含 `RSA` 公钥验签与 `MD5` 验签）及上游订单/UTR 查询。
   - `AdminFinanceController` 新增 `GET /api/v1/admin/finance/payment-profiles` 返回 28 家预置支付商模板列表；`admin-web` 支付通道弹窗新增「一键套用 28 家三方支付商模板」下拉选择器，并在消息通道页补齐 `buka` 短信与 `aliyun_dm` 邮件模板。
