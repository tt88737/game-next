import { http } from '@/utils/http';
import type { CommonUploadResp, JackpotTickerResp, LandingClickResp, LandingPageConfig } from './types';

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

  /** 获取免登录公开落地页配置（Spec 47） */
  getLandingPage(pageCode: string): Promise<LandingPageConfig> {
    return http.get<LandingPageConfig>(`/h5/public/landing/${encodeURIComponent(pageCode)}`, {
      skipAuth: true,
    });
  },

  /** 上报落地页主按钮点击埋点（Spec 47） */
  reportLandingClick(pageCode: string, payload?: { channel?: string }): Promise<LandingClickResp> {
    return http.post<LandingClickResp>(
      `/h5/public/landing/${encodeURIComponent(pageCode)}/click`,
      payload ?? {},
      {
        skipAuth: true,
        noMutationReplay: true,
      },
    );
  },
};
