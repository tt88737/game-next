import { http } from '@/utils/http';
import type { PageQuery, PageResult } from '@/shared/types/api';
import type {
  SafeInfo,
  SafeRecordItem,
  SafeTransferPayload,
  SafeTransferResult,
} from './types';

export const safeApi = {
  /** 查询保险箱与主钱包余额及日利率 */
  getInfo(): Promise<SafeInfo> {
    return http.get<SafeInfo>('/h5/safe/info');
  },

  /** 主钱包转入保险箱（非幂等写接口，禁止重放） */
  transferIn(payload: SafeTransferPayload): Promise<SafeTransferResult> {
    return http.post<SafeTransferResult>('/h5/safe/transfer-in', payload, {
      noMutationReplay: true,
    });
  },

  /** 保险箱转出至主钱包（非幂等写接口，禁止重放） */
  transferOut(payload: SafeTransferPayload): Promise<SafeTransferResult> {
    return http.post<SafeTransferResult>('/h5/safe/transfer-out', payload, {
      noMutationReplay: true,
    });
  },

  /** 分页查询保险箱流水记录 */
  getRecords(query: PageQuery): Promise<PageResult<SafeRecordItem>> {
    return http.get<PageResult<SafeRecordItem>>('/h5/safe/records', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },
};
