# Spec 42: 三方游戏 Transfer 适配器第二批（6 家真人与棋牌厂商）

## 1. 目标范围
基于 Spec 41 的 `TransferGameAdapter` 与 `ThirdHttpClient`，参考旧项目 `D:\antigravity\opc\game\game-center-master\third-game-server\src\main\java\com\game\center\factory\` 对应源码，合并重复类目、彻底去除硬编码密钥，接入以下 6 家厂商：
1. `AgTransferAdapter`（`AG`：合并旧版 `AGStrategy` + `AGVideoStrategy`）
2. `MgTransferAdapter`（`MG`：合并旧版 `MGStrategy` + `MGVideoStrategy`）
3. `EzugiTransferAdapter`（`EZUGI`）
4. `SexyVideoTransferAdapter`（`SEXY_VIDEO`）
5. `KingMidasTransferAdapter`（`KING_MIDAS`）
6. `OgTransferAdapter`（`OG`）

## 2. 验收标准
- 全部 6 家适配器自动注册至 `TransferGameRegistry`，零硬编码密钥；
- 支持 `dryRun` 模式下的建号、余额、上下分、查单、启动 URL、拉单与目录同步；
- 新增 `Spec42ThirdGameBatch2IntegrationTest` 验证全部 6 家闭环并通过 `mvn test`。
