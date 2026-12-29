import { http } from '@/utils/http';
import type { CommonUploadResp } from './types';

export const commonApi = {
  /** 上传本地图片（非幂等写接口，禁止重放） */
  uploadImage(file: File): Promise<CommonUploadResp> {
    const formData = new FormData();
    formData.append('file', file);
    return http.post<CommonUploadResp>('/h5/common/upload', formData, {
      noMutationReplay: true,
    });
  },
};
