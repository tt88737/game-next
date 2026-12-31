import { emitUnauthorized } from '@/shared/events/auth-events';
import { clearAccessToken, getAccessToken } from '@/shared/storage/token';
import type { Result } from '@/shared/types/api';
import { getDeviceFingerprint } from '@/utils/device';
import { detectClientMode } from '@/utils/clientMode';

const BASE_URL = (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? '/api/v1';
const DEFAULT_TIMEOUT_MS = 15_000;

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface HttpRequestOptions {
  params?: Record<string, string | number | boolean | undefined | null>;
  body?: unknown;
  headers?: Record<string, string>;
  timeoutMs?: number;
  /** 是否跳过 Token 注入（如登录/注册接口） */
  skipAuth?: boolean;
  /**
   * 非幂等写接口禁止自动重放标志（红线 #4）：
   * 充值、提现、绑卡等写接口显式设为 true，绝不进行 401 自动重放
   */
  noMutationReplay?: boolean;
}

export class ApiError extends Error {
  readonly code: number;
  readonly httpStatus: number;

  constructor(message: string, code = -1, httpStatus = 200) {
    super(message);
    this.name = 'ApiError';
    this.code = code;
    this.httpStatus = httpStatus;
  }
}

function buildUrl(path: string, params?: HttpRequestOptions['params']): string {
  const normalizedBase = BASE_URL.endsWith('/') ? BASE_URL.slice(0, -1) : BASE_URL;
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  const fullPath = `${normalizedBase}${normalizedPath}`;

  if (!params) {
    return fullPath;
  }

  const searchParams = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      searchParams.append(key, String(value));
    }
  });

  const query = searchParams.toString();
  return query ? `${fullPath}?${query}` : fullPath;
}

async function request<T>(method: HttpMethod, path: string, options: HttpRequestOptions = {}): Promise<T> {
  const {
    params,
    body,
    headers = {},
    timeoutMs = DEFAULT_TIMEOUT_MS,
    skipAuth = false,
    // 默认非 GET 写接口均禁止自动重放，显式保留字段便于审计与契约约束
    noMutationReplay = method !== 'GET',
  } = options;

  void noMutationReplay;

  const controller = new AbortController();
  const timer = window.setTimeout(() => controller.abort(), timeoutMs);

  const requestHeaders: Record<string, string> = {
    Accept: 'application/json',
    'X-Device-Fp': getDeviceFingerprint(),
    'X-Client-Mode': detectClientMode(),
    ...headers,
  };

  if (body !== undefined && !(body instanceof FormData)) {
    requestHeaders['Content-Type'] = 'application/json';
  }

  if (!skipAuth) {
    const token = getAccessToken();
    if (token) {
      requestHeaders['Authorization'] = `Bearer ${token}`;
    }
  }

  const url = buildUrl(path, params);

  try {
    const response = await fetch(url, {
      method,
      headers: requestHeaders,
      body:
        body === undefined
          ? undefined
          : body instanceof FormData
            ? body
            : JSON.stringify(body),
      signal: controller.signal,
    });

    if (response.status === 401) {
      clearAccessToken();
      emitUnauthorized();
      throw new ApiError('登录状态已失效，请重新登录', 401, 401);
    }

    const contentType = response.headers.get('content-type') ?? '';
    const isJson = contentType.includes('application/json');

    if (!isJson) {
      if (!response.ok) {
        throw new ApiError(`请求失败 (${response.status})`, -1, response.status);
      }
      throw new ApiError('服务端返回格式异常', -1, response.status);
    }

    const payload = (await response.json()) as Result<T>;

    if (!response.ok && payload.code === undefined) {
      throw new ApiError(payload.message || `请求失败 (${response.status})`, -1, response.status);
    }

    if (payload.code === 401) {
      clearAccessToken();
      emitUnauthorized();
      throw new ApiError(payload.message || '登录状态已失效，请重新登录', 401, response.status);
    }

    if (payload.code !== 0) {
      throw new ApiError(payload.message || '业务处理失败', payload.code, response.status);
    }

    return payload.data;
  } catch (error) {
    if (error instanceof ApiError) {
      throw error;
    }
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw new ApiError('网络请求超时，请稍后重试', -1, 408);
    }
    throw new ApiError('网络连接异常，请检查服务是否可用', -1, 0);
  } finally {
    window.clearTimeout(timer);
  }
}

export const http = {
  get<T>(path: string, options?: Omit<HttpRequestOptions, 'body'>): Promise<T> {
    return request<T>('GET', path, options);
  },

  post<T>(path: string, body?: unknown, options?: Omit<HttpRequestOptions, 'body'>): Promise<T> {
    return request<T>('POST', path, {
      ...options,
      body,
      noMutationReplay: true,
    });
  },

  put<T>(path: string, body?: unknown, options?: Omit<HttpRequestOptions, 'body'>): Promise<T> {
    return request<T>('PUT', path, {
      ...options,
      body,
      noMutationReplay: true,
    });
  },

  delete<T>(path: string, options?: Omit<HttpRequestOptions, 'body'>): Promise<T> {
    return request<T>('DELETE', path, {
      ...options,
      noMutationReplay: true,
    });
  },
};
