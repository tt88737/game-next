import { http } from '@/utils/http';
import type { PageQuery, PageResult } from '@/shared/types/api';
import type {
  BetHistoryItem,
  BetHistoryQuery,
  LongDragonItem,
  LotteryBetItem,
  LotteryBetPayload,
  LotteryCurrentResp,
  LotteryIssueItem,
  LotteryMetaResp,
  ThirdFavoritesRecentResp,
  ThirdGameItem,
  ThirdLaunchPayload,
  ThirdLaunchResp,
  ThirdMetaResp,
  ThirdRoundItem,
  ThirdSimRoundPayload,
  ToggleThirdFavoritePayload,
  ToggleThirdFavoriteResp,
} from './types';

export interface LotteryHistoryQuery extends PageQuery {
  roomCode: string;
}

export interface LotteryMyBetsQuery extends PageQuery {
  gameKind?: string;
}

export interface ThirdCatalogQuery {
  categoryCode?: string;
  keyword?: string;
}

/** 获取启用的三方游戏大类与厂商元数据 */
export function fetchThirdMeta(): Promise<ThirdMetaResp> {
  return http.get<ThirdMetaResp>('/h5/game/third/meta');
}

/** 获取启用的彩票房间与玩法赔率/限红元数据 */
export function fetchLotteryMeta(): Promise<LotteryMetaResp> {
  return http.get<LotteryMetaResp>('/h5/game/lottery/meta');
}

export const gameApi = {
  fetchThirdMeta,
  fetchLotteryMeta,

  /** 获取指定房间当前期号、倒计时、封盘状态与近期开奖 */
  getLotteryCurrent(roomCode: string): Promise<LotteryCurrentResp> {
    return http.get<LotteryCurrentResp>('/h5/game/lottery/current', {
      params: { roomCode },
    });
  },

  /** 分页查询指定房间开奖走势 */
  getLotteryHistory(query: LotteryHistoryQuery): Promise<PageResult<LotteryIssueItem>> {
    return http.get<PageResult<LotteryIssueItem>>('/h5/game/lottery/history', {
      params: {
        roomCode: query.roomCode,
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 彩票下单（非幂等写接口，禁止重放） */
  placeBet(payload: LotteryBetPayload): Promise<LotteryBetItem> {
    return http.post<LotteryBetItem>('/h5/game/lottery/bet', payload, {
      noMutationReplay: true,
    });
  },

  /** 获取长龙助手连龙提醒 */
  getLongDragon(): Promise<LongDragonItem[]> {
    return http.get<LongDragonItem[]>('/h5/game/lottery/long-dragon');
  },

  /** 分页查询我的彩票注单 */
  getMyBets(query: LotteryMyBetsQuery): Promise<PageResult<LotteryBetItem>> {
    return http.get<PageResult<LotteryBetItem>>('/h5/game/lottery/my-bets', {
      params: {
        gameKind: query.gameKind || undefined,
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 查询三方游戏大厅目录 */
  getThirdCatalog(query: ThirdCatalogQuery = {}): Promise<ThirdGameItem[]> {
    return http.get<ThirdGameItem[]>('/h5/game/third/catalog', {
      params: {
        categoryCode: query.categoryCode || undefined,
        keyword: query.keyword || undefined,
      },
    });
  },

  /** 启动三方真实游戏获取 Launch URL（非幂等写接口，禁止重放） */
  launchThirdGame(payload: ThirdLaunchPayload): Promise<ThirdLaunchResp> {
    return http.post<ThirdLaunchResp>('/h5/game/third/launch', payload, {
      noMutationReplay: true,
    });
  },

  /** 提交三方本地试玩结算（非幂等写接口，禁止重放） */
  simRound(payload: ThirdSimRoundPayload): Promise<ThirdRoundItem> {
    return http.post<ThirdRoundItem>('/h5/game/third/sim-round', payload, {
      noMutationReplay: true,
    });
  },

  /** 分页查询我的三方试玩战绩 */
  getThirdMyRounds(query: PageQuery): Promise<PageResult<ThirdRoundItem>> {
    return http.get<PageResult<ThirdRoundItem>>('/h5/game/third/my-rounds', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 分页查询全局投注历史（全部 / 自研彩票 / 三方游戏） */
  getBetHistory(query: BetHistoryQuery): Promise<PageResult<BetHistoryItem>> {
    return http.get<PageResult<BetHistoryItem>>('/h5/game/bet-history', {
      params: {
        type: query.type,
        page: query.page,
        size: query.size,
      },
    });
  },

  /** 获取我的收藏与最近游玩三方游戏编码列表 */
  getThirdFavoritesRecent(): Promise<ThirdFavoritesRecentResp> {
    return http.get<ThirdFavoritesRecentResp>('/h5/game/third/favorites-recent');
  },

  /** 切换三方游戏收藏状态（写接口禁止自动重放） */
  toggleThirdFavorite(payload: ToggleThirdFavoritePayload): Promise<ToggleThirdFavoriteResp | boolean | void> {
    return http.post<ToggleThirdFavoriteResp | boolean | void>('/h5/game/third/favorite', payload, {
      noMutationReplay: true,
    });
  },
};
