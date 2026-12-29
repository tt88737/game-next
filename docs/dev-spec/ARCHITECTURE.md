# 总体架构设计（game-next）

## 1. 重构目标与核心取舍

- **彻底告别旧系统 337 张膨胀表与三轨割裂协议**：以领域聚合模型重新设计约 **40～50 张规范表**，统一前后端 REST JSON 契约（`Result<T>`）。
- **分期迭代演进（每期必须端到端闭环可用）**：
  - **Phase 1（核心底座与账务闭环）**：工程骨架（`backend` / `admin-web` / `h5-web`）+ 单轨 RBAC + 会员认证 + 钱包账变（Ledger）+ 充值/提现审核。
  - **Phase 2（统一彩票与游戏引擎）**：统一期号/注单/开奖结算引擎（覆盖 WinGo / TrxWinGo / 5D / K3）+ 三方游戏统一适配层。
  - **Phase 3（代理裂变与 VIP 洗码）**：代理关系闭包、下级投注事件驱动返佣、VIP 成长与洗码池。
  - **Phase 4（统一活动与积分商城）**：统一活动引擎（签到/首充/转盘/新会员礼包/锦标赛）+ 积分商城/夺宝 + 保险箱。
  - **Phase 5（报表汇总与工单客服）**：聚合运营报表 + 工单/站内信/公告闭环 + 上线运维基线。

## 2. 技术分层与模块依赖

```text
h5-web (Vue 3 + Vant 4) ──┐
                          ├──► REST /api/v1/** ──► backend (Spring Boot 3.4)
admin-web (Vue 3 + EP)  ──┘                          ├── platform-common
                                                     ├── module-system
                                                     ├── module-member
                                                     ├── module-finance
                                                     ├── module-game
                                                     ├── module-activity
                                                     └── module-report
```

## 3. 核心架构不变量

1. **账实一致**：任何余额变更必须伴随一条 `finance_wallet_ledger` 不可变流水记录，且与业务状态变更在同一事务内原子提交。
2. **最轻并发控制**：优先使用唯一索引与条件更新 `UPDATE ... WHERE status = ?`（或 `balance >= ?`），仅在跨多行强一致扣款时使用行锁。
3. **前后端统一契约**：后台列表分页统一 `{ pageNo, pageSize, ...flatFilters }`，彻底废除动态条件拼接与前端硬编码密钥。
