import { http } from '@/utils/http';
import type { PageQuery, PageResult } from '@/shared/types/api';
import type {
  MallAccountInfo,
  MallAddressItem,
  MallExchangePayload,
  MallOrderItem,
  MallPointsRecordItem,
  MallProductItem,
  MallRaffleBuyPayload,
  MallRaffleBuyResult,
  SaveMallAddressPayload,
} from './types';

export const mallApi = {
  /** 查询当前会员积分账户余额 */
  getAccount(): Promise<MallAccountInfo> {
    return http.get<MallAccountInfo>('/h5/mall/account');
  },

  /** 查询商城与夺宝商品列表 */
  getProducts(kind?: number): Promise<MallProductItem[]> {
    return http.get<MallProductItem[]>('/h5/mall/products', {
      params: kind !== undefined ? { kind } : undefined,
    });
  },

  /** 实物商品积分兑换（非幂等写接口，禁止重放） */
  exchangeProduct(payload: MallExchangePayload): Promise<MallOrderItem> {
    return http.post<MallOrderItem>('/h5/mall/exchange', payload, {
      noMutationReplay: true,
    });
  },

  /** 夺宝活动购买票数（非幂等写接口，禁止重放） */
  buyRaffleTickets(payload: MallRaffleBuyPayload): Promise<MallRaffleBuyResult> {
    return http.post<MallRaffleBuyResult>('/h5/mall/raffle/buy', payload, {
      noMutationReplay: true,
    });
  },

  /** 查询我的兑换与夺宝订单 */
  getOrders(query?: Partial<PageQuery>): Promise<PageResult<MallOrderItem> | MallOrderItem[]> {
    return http.get<PageResult<MallOrderItem> | MallOrderItem[]>('/h5/mall/orders', {
      params: {
        pageNo: query?.pageNo ?? 1,
        pageSize: query?.pageSize ?? 30,
      },
    });
  },

  /** 分页查询积分收支流水 */
  getPointsRecords(query?: {
    page?: number;
    size?: number;
  }): Promise<PageResult<MallPointsRecordItem> | MallPointsRecordItem[]> {
    return http.get<PageResult<MallPointsRecordItem> | MallPointsRecordItem[]>(
      '/h5/mall/points-records',
      {
        params: {
          page: query?.page ?? 1,
          size: query?.size ?? 15,
        },
      },
    );
  },

  /** 查询常用收货地址簿 */
  getAddresses(): Promise<MallAddressItem[] | PageResult<MallAddressItem>> {
    return http.get<MallAddressItem[] | PageResult<MallAddressItem>>('/h5/mall/addresses');
  },

  /** 新增或更新收货地址（非幂等写接口，禁止重放） */
  saveAddress(payload: SaveMallAddressPayload): Promise<MallAddressItem> {
    return http.post<MallAddressItem>('/h5/mall/addresses', payload, {
      noMutationReplay: true,
    });
  },

  /** 删除收货地址（非幂等写接口，禁止重放） */
  deleteAddress(id: string | number): Promise<void> {
    return http.delete<void>(`/h5/mall/addresses/${encodeURIComponent(String(id))}`, {
      noMutationReplay: true,
    });
  },
};
