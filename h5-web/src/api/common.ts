import { http } from '@/utils/http';
import type { CommonUploadResp, JackpotTickerResp } from './types';

export const commonApi = {
  /** 上传本地图片（非幂等写接口，禁止重放） */
  uploadImage(file: File): Promise<CommonUploadResp> {
    const formData = new FormData();
    formData.append('file', file);
    return http.post<CommonUploadResp>('/h5/common/upload', formData, {
      noMutationReplay: true,
    });
  },

  /** 获取首页实时累计奖池与中奖喜报播报 */
  getJackpotTicker(): Promise<JackpotTickerResp> {
    return http.get<JackpotTickerResp>('/h5/public/jackpot-ticker', {
      skipAuth: true,
    });
  },
};
