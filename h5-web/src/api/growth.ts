import { http } from '@/utils/http';
import type { PageQuery, PageResult } from '@/shared/types/api';
import type {
  AgentApplyPayload,
  AgentApplyResp,
  AgentGiftCodeItem,
  ClaimRebateResult,
  ClaimVipRewardPayload,
  ClaimVipRewardResult,
  ClaimWashResult,
  CreateAgentGiftCodePayload,
  GrowthRecordsPageResp,
  PartnerProgressResp,
  PromotionOverview,
  PromotionTeamItem,
  RebateRecordItem,
  SharePosterItem,
  TeamSubordinateFilter,
  TeamSubordinatesResp,
  VipOverview,
  VipRecordItem,
  WashInfo,
  WashRecordItem,
} from './types';

export const growthApi = {
  /** 查询推广概览（邀请码、直属/团队人数、待领/累计返佣） */
  getPromotionOverview(): Promise<PromotionOverview> {
    return http.get<PromotionOverview>('/h5/growth/promotion/overview');
  },

  /** 分页查询下级团队明细 */
  getPromotionTeam(query: PageQuery): Promise<PageResult<PromotionTeamItem>> {
    return http.get<PageResult<PromotionTeamItem>>('/h5/growth/promotion/team', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 一键全领返佣（非幂等写接口，禁止重放） */
  claimRebate(): Promise<ClaimRebateResult> {
    return http.post<ClaimRebateResult>('/h5/growth/promotion/claim-rebate', undefined, {
      noMutationReplay: true,
    });
  },

  /** 查询 VIP 成长概览与 VIP0~10 权益状态 */
  getVipOverview(): Promise<VipOverview> {
    return http.get<VipOverview>('/h5/growth/vip/overview');
  },

  /** 领取 VIP 升级/周/月礼金（非幂等写接口，禁止重放） */
  claimVipReward(payload: ClaimVipRewardPayload): Promise<ClaimVipRewardResult> {
    return http.post<ClaimVipRewardResult>('/h5/growth/vip/claim-reward', payload, {
      noMutationReplay: true,
    });
  },

  /** 查询会员洗码池信息 */
  getWashInfo(): Promise<WashInfo> {
    return http.get<WashInfo>('/h5/growth/wash/info');
  },

  /** 一键手动洗码领取（非幂等写接口，禁止重放） */
  claimWash(): Promise<ClaimWashResult> {
    return http.post<ClaimWashResult>('/h5/growth/wash/claim', undefined, {
      noMutationReplay: true,
    });
  },

  /** 分页查询下级团队明细与今日团队充值/投注汇总 */
  getTeamSubordinates(query: {
    level?: number | string;
    onlyUnrecharged?: boolean;
    filter?: TeamSubordinateFilter;
    page?: number;
    size?: number;
  }): Promise<TeamSubordinatesResp> {
    return http.get<TeamSubordinatesResp>('/h5/growth/team/subordinates', {
      params: {
        level: query.level ?? '',
        onlyUnrecharged: query.onlyUnrecharged ? 'true' : undefined,
        filter: query.filter || undefined,
        page: query.page ?? 1,
        size: query.size ?? 10,
      },
    });
  },

  /** 查询推广海报列表 */
  getSharePosters(): Promise<SharePosterItem[]> {
    return http.get<SharePosterItem[]>('/h5/growth/posters');
  },

  /** 查询代理自建礼包码列表 */
  getAgentGiftCodes(): Promise<AgentGiftCodeItem[] | { list?: AgentGiftCodeItem[]; records?: AgentGiftCodeItem[] }> {
    return http.get<AgentGiftCodeItem[] | { list?: AgentGiftCodeItem[]; records?: AgentGiftCodeItem[] }>(
      '/h5/growth/gift-codes',
    );
  },

  /** 代理生成自建礼包码（非幂等写接口，禁止重放） */
  createAgentGiftCode(payload: CreateAgentGiftCodePayload): Promise<AgentGiftCodeItem> {
    return http.post<AgentGiftCodeItem>('/h5/growth/gift-codes', payload, {
      noMutationReplay: true,
    });
  },

  /** 分页查询 VIP 领奖记录 */
  getVipRecords(query: {
    page?: number;
    size?: number;
  }): Promise<GrowthRecordsPageResp<VipRecordItem> | VipRecordItem[]> {
    return http.get<GrowthRecordsPageResp<VipRecordItem> | VipRecordItem[]>(
      '/h5/growth/vip/records',
      {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 10,
        },
      },
    );
  },

  /** 分页查询洗码领取记录 */
  getWashRecords(query: {
    page?: number;
    size?: number;
  }): Promise<GrowthRecordsPageResp<WashRecordItem> | WashRecordItem[]> {
    return http.get<GrowthRecordsPageResp<WashRecordItem> | WashRecordItem[]>(
      '/h5/growth/wash/records',
      {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 10,
        },
      },
    );
  },

  /** 分页查询佣金结算明细 */
  getRebateRecords(query: {
    page?: number;
    size?: number;
  }): Promise<GrowthRecordsPageResp<RebateRecordItem> | RebateRecordItem[]> {
    return http.get<GrowthRecordsPageResp<RebateRecordItem> | RebateRecordItem[]>(
      '/h5/growth/rebate/records',
      {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 10,
        },
      },
    );
  },

  /** 查询团队合伙人阶梯进度（Spec 45） */
  getPartnerProgress(): Promise<PartnerProgressResp> {
    return http.get<PartnerProgressResp>('/h5/growth/partner-progress');
  },

  /** 申请成为高级代理（Spec 45，非幂等写接口禁止重放） */
  applyAgent(payload: AgentApplyPayload): Promise<AgentApplyResp> {
    return http.post<AgentApplyResp>('/h5/growth/agent-apply', payload, {
      noMutationReplay: true,
    });
  },
};
