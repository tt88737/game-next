import { http } from '@/utils/http';
import type {
  ActivityTaskItem,
  ActivityTaskOverview,
  AppInstallBonusResult,
  ApplyNewUserGiftPayload,
  ChampionshipItem,
  ChampionshipRankItem,
  ChampionshipRanksResponse,
  CheckInInfo,
  ClaimActivityTaskResult,
  ClaimCheckInResult,
  ClaimFirstLossBackResult,
  ClaimFirstRechargeResult,
  ClaimNewUserGiftPayload,
  ClaimNewUserGiftResult,
  ClaimReliefResult,
  ClaimSpecialBonusResult,
  ClaimSuperJackpotResult,
  DailyRankInfo,
  FirstLossBackInfo,
  FirstRechargeInfo,
  GiftCodeRedeemResult,
  InvitationBonusInfo,
  MakeupCheckInResult,
  MarketingClaimResult,
  NewUserGiftItem,
  NewUserGiftOverview,
  PddWheelClaimResult,
  PddWheelInfo,
  PddWheelSpinResult,
  PiggyBankInfo,
  RedepositBonusInfo,
  ReliefInfo,
  SpecialBonusesInfo,
  SuperJackpotItem,
  TurntableInfo,
  TurntableSpinResult,
} from './types';

export const activityApi = {
  /** 查询每日签到信息与 7 天阶梯奖励 */
  getCheckInInfo(): Promise<CheckInInfo> {
    return http.get<CheckInInfo>('/h5/activity/check-in/info');
  },

  /** 每日签到领奖（非幂等写接口，禁止重放） */
  claimCheckIn(): Promise<ClaimCheckInResult> {
    return http.post<ClaimCheckInResult>('/h5/activity/check-in/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 连续签到积分补签（非幂等写接口，禁止重放） */
  makeupCheckIn(): Promise<MakeupCheckInResult> {
    return http.post<MakeupCheckInResult>('/h5/activity/check-in/makeup', undefined, {
      noMutationReplay: true,
    });
  },

  /** 领取客户端/桌面安装见面礼（非幂等写接口，禁止重放） */
  claimAppInstallBonus(): Promise<AppInstallBonusResult> {
    return http.post<AppInstallBonusResult>('/h5/activity/app-install-bonus/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询首充礼包信息与 4 档配置 */
  getFirstRechargeInfo(): Promise<FirstRechargeInfo> {
    return http.get<FirstRechargeInfo>('/h5/activity/first-recharge/info');
  },

  /** 领取首充礼包（非幂等写接口，禁止重放） */
  claimFirstRecharge(): Promise<ClaimFirstRechargeResult> {
    return http.post<ClaimFirstRechargeResult>('/h5/activity/first-recharge/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询幸运大转盘配置与今日剩余次数 */
  getTurntableInfo(): Promise<TurntableInfo> {
    return http.get<TurntableInfo>('/h5/activity/turntable/info');
  },

  /** 幸运大转盘一键抽奖（非幂等写接口，禁止重放） */
  spinTurntable(): Promise<TurntableSpinResult> {
    return http.post<TurntableSpinResult>('/h5/activity/turntable/spin', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询新会员礼包档位与申请状态 */
  getNewUserGifts(): Promise<NewUserGiftOverview | NewUserGiftItem[]> {
    return http.get<NewUserGiftOverview | NewUserGiftItem[]>('/h5/activity/new-user/list');
  },

  /** 申请新会员礼包（非幂等写接口，禁止重放） */
  applyNewUserGift(payload: ApplyNewUserGiftPayload): Promise<NewUserGiftItem> {
    return http.post<NewUserGiftItem>('/h5/activity/new-user/apply', payload, {
      noMutationReplay: true,
    });
  },

  /** 领取已审核通过的新会员礼包（非幂等写接口，禁止重放） */
  claimNewUserGift(payload: ClaimNewUserGiftPayload): Promise<ClaimNewUserGiftResult> {
    return http.post<ClaimNewUserGiftResult>('/h5/activity/new-user/claim', payload, {
      noMutationReplay: true,
    });
  },

  /** 查询锦标赛列表 */
  getChampionshipList(): Promise<ChampionshipItem[]> {
    return http.get<ChampionshipItem[]>('/h5/activity/championship/list');
  },

  /** 锦标赛报名（非幂等写接口，禁止重放） */
  applyChampionship(id: string): Promise<{ entryId?: string; joined?: boolean }> {
    return http.post<{ entryId?: string; joined?: boolean }>(
      `/h5/activity/championship/${encodeURIComponent(id)}/apply`,
      undefined,
      { noMutationReplay: true },
    );
  },

  /** 查询锦标赛实时排名 */
  getChampionshipRanks(id: string): Promise<ChampionshipRankItem[] | ChampionshipRanksResponse> {
    return http.get<ChampionshipRankItem[] | ChampionshipRanksResponse>(
      `/h5/activity/championship/${encodeURIComponent(id)}/ranks`,
    );
  },

  /** 查询首充当日净负盈利兜底包状态 */
  getFirstLossBack(): Promise<FirstLossBackInfo> {
    return http.get<FirstLossBackInfo>('/h5/activity/first-loss-back');
  },

  /** 一键领取首充包赔体验金（非幂等写接口，禁止重放） */
  claimFirstLossBack(): Promise<ClaimFirstLossBackResult> {
    return http.post<ClaimFirstLossBackResult>('/h5/activity/first-loss-back/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 核销口令红包/兑换码（非幂等写接口，禁止重放） */
  redeemGiftCode(code: string): Promise<GiftCodeRedeemResult> {
    return http.post<GiftCodeRedeemResult>(
      '/h5/activity/gift-codes/redeem',
      { code },
      { noMutationReplay: true },
    );
  },

  /** 查询裂变大转盘当前轮次与进度 */
  fetchPddWheelInfo(): Promise<PddWheelInfo> {
    return http.get<PddWheelInfo>('/h5/activity/pdd-wheel/info');
  },

  /** 裂变大转盘抽奖一次（非幂等写接口，禁止重放） */
  spinPddWheel(): Promise<PddWheelSpinResult> {
    return http.post<PddWheelSpinResult>('/h5/activity/pdd-wheel/spin', undefined, {
      noMutationReplay: true,
    });
  },

  /** 裂变大转盘满额领奖并开启下一轮（非幂等写接口，禁止重放） */
  claimPddWheel(): Promise<PddWheelClaimResult> {
    return http.post<PddWheelClaimResult>('/h5/activity/pdd-wheel/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询每日/每周任务中心与打码进度 */
  fetchActivityTasks(): Promise<ActivityTaskOverview | ActivityTaskItem[]> {
    return http.get<ActivityTaskOverview | ActivityTaskItem[]>('/h5/activity/tasks');
  },

  /** 领取已达标任务奖励（非幂等写接口，禁止重放） */
  claimActivityTask(id: string | number): Promise<ClaimActivityTaskResult> {
    return http.post<ClaimActivityTaskResult>(
      `/h5/activity/tasks/${encodeURIComponent(String(id))}/claim`,
      undefined,
      { noMutationReplay: true },
    );
  },

  /** 查询亏损救济金昨日净亏损与阶梯档位 */
  fetchReliefInfo(): Promise<ReliefInfo> {
    return http.get<ReliefInfo>('/h5/activity/relief/info');
  },

  /** 一键领取昨日亏损救济金（非幂等写接口，禁止重放） */
  claimRelief(): Promise<ClaimReliefResult> {
    return http.post<ClaimReliefResult>('/h5/activity/relief/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询绑卡送礼与老会员回归福利状态 */
  getSpecialBonuses(): Promise<SpecialBonusesInfo> {
    return http.get<SpecialBonusesInfo>('/h5/activity/special-bonuses');
  },

  /** 一键领取绑卡送礼（非幂等写接口，禁止重放） */
  claimBindCardBonus(): Promise<ClaimSpecialBonusResult> {
    return http.post<ClaimSpecialBonusResult>('/h5/activity/bind-card/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 一键领取老会员回归礼（非幂等写接口，禁止重放） */
  claimReturnBonus(): Promise<ClaimSpecialBonusResult> {
    return http.post<ClaimSpecialBonusResult>('/h5/activity/return-bonus/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询超级大奖列表 */
  getSuperJackpots(): Promise<SuperJackpotItem[] | { list?: SuperJackpotItem[]; records?: SuperJackpotItem[] }> {
    return http.get<SuperJackpotItem[] | { list?: SuperJackpotItem[]; records?: SuperJackpotItem[] }>(
      '/h5/activity/super-jackpots',
    );
  },

  /** 一键领取超级大奖（非幂等写接口，禁止重放） */
  claimSuperJackpot(id: string | number): Promise<ClaimSuperJackpotResult> {
    return http.post<ClaimSuperJackpotResult>(
      `/h5/activity/super-jackpots/${encodeURIComponent(String(id))}/claim`,
      undefined,
      { noMutationReplay: true },
    );
  },

  /** 查询邀请阶梯奖进度与档位 */
  getInvitationBonus(): Promise<InvitationBonusInfo> {
    return http.get<InvitationBonusInfo>('/h5/activity/invitation-bonus');
  },

  /** 领取邀请阶梯奖（非幂等写接口，禁止重放） */
  claimInvitationBonus(tierId: string | number): Promise<MarketingClaimResult> {
    return http.post<MarketingClaimResult>(
      `/h5/activity/invitation-bonus/${encodeURIComponent(String(tierId))}/claim`,
      undefined,
      { noMutationReplay: true },
    );
  },

  /** 查询每日流水榜与昨日宝箱 */
  getDailyRank(): Promise<DailyRankInfo> {
    return http.get<DailyRankInfo>('/h5/activity/daily-rank');
  },

  /** 领取每日流水榜昨日奖励（非幂等写接口，禁止重放） */
  claimDailyRank(): Promise<MarketingClaimResult> {
    return http.post<MarketingClaimResult>('/h5/activity/daily-rank/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询存钱罐蓄水余额与提取门槛 */
  getPiggyBank(): Promise<PiggyBankInfo> {
    return http.get<PiggyBankInfo>('/h5/activity/piggy-bank');
  },

  /** 一键提取存钱罐（非幂等写接口，禁止重放） */
  claimPiggyBank(): Promise<MarketingClaimResult> {
    return http.post<MarketingClaimResult>('/h5/activity/piggy-bank/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询日常复充阶梯进度与档位 */
  getRedepositBonus(): Promise<RedepositBonusInfo> {
    return http.get<RedepositBonusInfo>('/h5/activity/redeposit-bonus');
  },

  /** 领取日常复充阶梯奖励（非幂等写接口，禁止重放） */
  claimRedepositBonus(tierId: string | number): Promise<MarketingClaimResult> {
    return http.post<MarketingClaimResult>(
      `/h5/activity/redeposit-bonus/${encodeURIComponent(String(tierId))}/claim`,
      undefined,
      { noMutationReplay: true },
    );
  },
};
