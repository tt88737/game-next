import { emitUnauthorized } from '@/shared/events/auth-events';
import { clearAccessToken, getAccessToken } from '@/shared/storage/token';
import { detectClientMode } from '@/utils/clientMode';
import { getDeviceFingerprint } from '@/utils/device';
import { ApiError, http } from '@/utils/http';
import type {
  CommonUploadResp,
  KycSubmissionInfo,
  LegalConsentPayload,
  LegalDocItem,
  LegalDocType,
  ResponsibleGamingInfo,
  SaveResponsibleGamingPayload,
  SubmitKycPayload,
} from './types';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? '/api/v1';

function unwrapList<T>(res: unknown): T[] {
  if (Array.isArray(res)) return res as T[];
  if (res && typeof res === 'object') {
    const obj = res as { list?: unknown; records?: unknown; items?: unknown };
    if (Array.isArray(obj.list)) return obj.list as T[];
    if (Array.isArray(obj.records)) return obj.records as T[];
    if (Array.isArray(obj.items)) return obj.items as T[];
  }
  return [];
}

export const complianceApi = {
  /** 获取已发布的多语言法律协议（免登录） */
  async getLegalDocs(params?: { locale?: string; docType?: LegalDocType }): Promise<LegalDocItem[]> {
    const res = await http.get<unknown>('/h5/public/legal-docs', {
      skipAuth: true,
      params: {
        locale: params?.locale,
        docType: params?.docType,
      },
    });
    return unwrapList<LegalDocItem>(res);
  },

  /** 获取当前登录用户待重签协议列表 */
  async getPendingReconsent(locale?: string): Promise<LegalDocItem[]> {
    const res = await http.get<unknown>('/h5/legal/pending-reconsent', {
      params: locale ? { locale } : undefined,
    });
    return unwrapList<LegalDocItem>(res);
  },

  /** 提交协议确认记录（幂等） */
  submitLegalConsent(payload: LegalConsentPayload): Promise<void> {
    return http.post<void>('/h5/legal/consent', payload, {
      noMutationReplay: true,
    });
  },

  /** 获取负责任博彩配置与状态 */
  getResponsibleGaming(): Promise<ResponsibleGamingInfo> {
    return http.get<ResponsibleGamingInfo>('/h5/member/responsible-gaming');
  },

  /** 保存负责任博彩限额、冷静期或自我排除设置 */
  saveResponsibleGaming(payload: SaveResponsibleGamingPayload): Promise<ResponsibleGamingInfo> {
    return http.put<ResponsibleGamingInfo>('/h5/member/responsible-gaming', payload, {
      noMutationReplay: true,
    });
  },

  /** 上传 KYC 证件照片（jpg/jpeg/png/webp，≤5MB） */
  uploadKycImage(file: File): Promise<CommonUploadResp> {
    const formData = new FormData();
    formData.append('file', file);
    return http.post<CommonUploadResp>('/h5/member/kyc/upload', formData, {
      noMutationReplay: true,
    });
  },

  /** 查询当前会员 KYC 实名状态（仅返回脱敏证件号） */
  getKycStatus(): Promise<KycSubmissionInfo> {
    return http.get<KycSubmissionInfo>('/h5/member/kyc');
  },

  /** 提交 KYC 实名认证资料 */
  submitKyc(payload: SubmitKycPayload): Promise<KycSubmissionInfo> {
    return http.post<KycSubmissionInfo>('/h5/member/kyc/submit', payload, {
      noMutationReplay: true,
    });
  },

  /** 鉴权流式读取本人 KYC 证件照，返回临时 Blob URL（调用方负责 revokeObjectURL） */
  async fetchKycFileBlobUrl(path: string): Promise<string> {
    const base = API_BASE_URL.endsWith('/') ? API_BASE_URL.slice(0, -1) : API_BASE_URL;
    const url = `${base}/h5/member/kyc/file?path=${encodeURIComponent(path)}`;
    const headers: Record<string, string> = {
      'X-Device-Fp': getDeviceFingerprint(),
      'X-Client-Mode': detectClientMode(),
    };
    const token = getAccessToken();
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    const response = await fetch(url, {
      method: 'GET',
      headers,
    });

    if (response.status === 401) {
      clearAccessToken();
      emitUnauthorized();
      throw new ApiError('登录状态已失效，请重新登录', 401, 401);
    }

    if (!response.ok) {
      throw new ApiError(`图片加载失败 (${response.status})`, -1, response.status);
    }

    const blob = await response.blob();
    return URL.createObjectURL(blob);
  },
};
