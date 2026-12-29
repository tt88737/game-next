# Spec 43: 三方游戏 Transfer 适配器第三批（8 家体育与特色厂商）

## 1. 目标范围
基于 Spec 41 的 `TransferGameAdapter` 与 `ThirdHttpClient`，参考旧项目 `D:\antigravity\opc\game\game-center-master\third-game-server\src\main\java\com\game\center\factory\` 对应源码，合并重复类目、彻底去除硬编码密钥，接入以下 8 家厂商：
1. `BtiTransferAdapter`（`BTI`）
2. `BetbyTransferAdapter`（`BETBY`）
3. `SbTransferAdapter`（`SB`）
4. `Sv388TransferAdapter`（`SV388`）
5. `PlayStarTransferAdapter`（`PLAYSTAR`）
6. `TbTransferAdapter`（`TB`：合并旧版 `TBStrategy` + `TBChessStrategy`）
7. `MpChessTransferAdapter`（`MP_CHESS`）
8. `Wickest9TransferAdapter`（`WICKEST9`）

## 2. 验收标准
- 全部 8 家适配器自动注册至 `TransferGameRegistry`，零硬编码密钥；
- 支持 `dryRun` 模式下的建号、余额、上下分、查单、启动 URL、拉单与目录同步；
- 新增 `Spec43ThirdGameBatch3IntegrationTest` 验证全部 8 家闭环并通过 `mvn test`。
