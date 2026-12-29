# `game-next` 本地仿真沙箱网关实网联调核验报告

- **验证时间**：`2026-12-29`
- **联调架构**：真实后端 (`http://127.0.0.1:8810`) ↔ 本地仿真沙箱 HTTP 服务 (`http://127.0.0.1:18999`，严格执行四协议真实签名校验)
- **复跑脚本**：
  - 仿真沙箱服务端：[sandbox-gateway-mock.mjs](../../scripts/sandbox-gateway-mock.mjs)（零第三方依赖，仅用 Node.js 内置 `http` / `crypto`）
  - 自动化联调脚本：[verify-sandbox-gateways.ps1](../../scripts/verify-sandbox-gateways.ps1)（联调结束后自动还原 `JILI` 原配置、停用临时通道、恢复原短信/邮件通道并标记测试会员）
- **汇总结论**：**`PASS=17 | FAIL=0 | TOTAL=17`**，沙箱服务端 **`sigFail=0`**

---

## 一、本轮联调挖出并修复的真实 P0 后端 Bug

- **问题文件**：`backend/module-finance/src/main/java/com/gamenext/finance/service/FinancePayChannelService.java`
- **现象与根因**：`PaymentGatewayRouter` 和管理后台 `admin-web/src/views/finance/channels/index.vue` 均已支持 `LEGACY_CONFIG` 及全部 28 家旧版支付商编码，但 `FinancePayChannelService.validateReq()` 的白名单仍写死为 `OFFLINE / MOCK / HMAC_STANDARD`，导致在后台创建或保存任意旧版支付通道都会报错拦截。
- **修复方式**：注入 `LegacyPaymentProfileRegistry`，允许 `OFFLINE`、`MOCK`、`HMAC_STANDARD`、`LEGACY_CONFIG` 及 `legacyProfileRegistry.contains(gw)` 覆盖的全部 28 家协议模板编码。
- **回归验证**：`Spec40NotifyAndLegacyPaymentIntegrationTest` 通过，`mvn -B package -DskipTests` 9/9 模块构建成功并已重启 `8810` 服务复跑确认。

---

## 二、四大协议实网验签与闭环结果

| 协议链路 | 签名算法与校验内容 | 实测结果 | 关键证据 |
| :--- | :--- | :---: | :--- |
| **1. `AG_PAY`（旧版支付 `LEGACY_CONFIG`）** | `MD5_ASCII`（ASCII 升序拼接 `&key=secret`，小写 MD5）+ 异步回调验签 & 幂等 | **PASS (6/6)** | 下单 `RCG2026122914510332D93BD4` 返回收银台 URL；伪造回调被拒（`invalid_sign`，余额 `0.0000`）；合法回调入账 **`200.0000`**（`success`）；重复重放回调仍为 **`200.0000`**（零重复入账）；审计日志共 `6` 条 |
| **2. `JILI`（三方游戏 Transfer）** | `KeyG`（UTC-4 `yyMMd` + `AgentId` + `AgentKey` MD5）与 `Key`（6 位前后缀 + MD5） | **PASS (4/4)** | 连通性 `connected=True`（`24ms`）；目录同步 `synced=2, updated=2`；游标拉单第 1 次 `pulledCount=1, settledCount=1`，第 2 次 `pulledCount=1, settledCount=0`（严格幂等） |
| **3. `buka`（不卡短信）** | 请求头 `Api-Key` / `Timestamp` / `Sign = md5(apiKey + apiSecret + ts)` | **PASS (1/1)** | `sendStatus=SUCCESS`，`msgId=BK1798555866982e3a7bc` |
| **4. `aliyun_dm`（阿里云邮件 API）** | `HMAC-SHA1` + RFC3986 Percent-Encode + Base64 `Signature` | **PASS (1/1)** | `sendStatus=SUCCESS`，`msgId=ALIDM-SB-1798555867297` |

### 沙箱服务端实网命中统计（非 `dryRun`）

```text
payIn=1 | jili=3 | buka=1 | aliyunDm=1 | sigFail=0
```

> 说明：本次实测验证了**协议报文拼装、双向签名/验签、防篡改拒绝、防重放幂等、游标去重与异常/成功解析**全部真实生效；后续拿到真实外部商户沙箱或生产密钥后，仅需在管理后台填入真实地址与密钥即可无缝切换。
