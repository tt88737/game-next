import axios, {
  type AxiosError,
  type AxiosInstance,
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig
} from 'axios'
import type { Result } from '@/types/api'
import { clearAuthStorage, getAccessToken } from '@/utils/token'

export interface HttpRequestConfig<D = unknown> extends AxiosRequestConfig<D> {
  /**
   * 显式禁止在 401/令牌刷新后自动重放请求（非幂等写接口强制开启）
   */
  noMutationReplay?: boolean
  /**
   * 跳过全局错误提示弹窗，由调用方自行处理
   */
  silentError?: boolean
}

export class ApiError extends Error {
  public readonly code: number
  public readonly status?: number

  constructor(message: string, code = -1, status?: number) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
  }
}

const MUTATION_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE'])

function emitUnauthorized(): void {
  window.dispatchEvent(new CustomEvent('admin:unauthorized'))
}

function emitHttpError(message: string): void {
  window.dispatchEvent(new CustomEvent('admin:http-error', { detail: { message } }))
}

const service: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json'
  }
})

service.interceptors.request.use(
  (config: InternalAxiosRequestConfig & { noMutationReplay?: boolean }) => {
    const token = getAccessToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    const method = (config.method || 'GET').toUpperCase()
    if (MUTATION_METHODS.has(method) && config.noMutationReplay === undefined) {
      config.noMutationReplay = true
    }
    return config
  },
  (error: unknown) => Promise.reject(error)
)

service.interceptors.response.use(
  (response) => {
    const payload = response.data as Result<unknown>
    if (payload && typeof payload.code === 'number') {
      if (payload.code === 0) {
        return payload.data as never
      }
      if (payload.code === 401) {
        clearAuthStorage()
        emitUnauthorized()
      }
      const message = payload.message || '业务请求失败'
      const reqConfig = response.config as HttpRequestConfig
      if (!reqConfig.silentError) {
        emitHttpError(message)
      }
      return Promise.reject(new ApiError(message, payload.code, response.status))
    }
    return response.data as never
  },
  (error: AxiosError<Result<unknown>>) => {
    const status = error.response?.status
    const reqConfig = (error.config || {}) as HttpRequestConfig
    if (status === 401) {
      clearAuthStorage()
      emitUnauthorized()
      // 严禁对非幂等写接口自动重放，直接 reject 交由用户重新登录后确认提交
      return Promise.reject(new ApiError('登录状态已过期，请重新登录', 401, status))
    }
    const message =
      error.response?.data?.message ||
      (status ? `请求失败（HTTP ${status}）` : '网络连接异常，请检查后端服务')
    if (!reqConfig.silentError) {
      emitHttpError(message)
    }
    return Promise.reject(new ApiError(message, error.response?.data?.code ?? -1, status))
  }
)

/**
 * 唯一 HTTP 客户端封装：自动解包 Result<T>
 */
export const http = {
  get<T>(url: string, config?: HttpRequestConfig): Promise<T> {
    return service.get<unknown, T>(url, config)
  },
  post<T, D = unknown>(url: string, data?: D, config?: HttpRequestConfig<D>): Promise<T> {
    return service.post<unknown, T, D>(url, data, {
      noMutationReplay: true,
      ...config
    })
  },
  put<T, D = unknown>(url: string, data?: D, config?: HttpRequestConfig<D>): Promise<T> {
    return service.put<unknown, T, D>(url, data, {
      noMutationReplay: true,
      ...config
    })
  },
  delete<T>(url: string, config?: HttpRequestConfig): Promise<T> {
    return service.delete<unknown, T>(url, {
      noMutationReplay: true,
      ...config
    })
  }
}
