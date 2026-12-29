import type { AdminUserInfo } from '@/types/api'

const TOKEN_STORAGE_KEY = 'game_next_admin_token'
const USER_STORAGE_KEY = 'game_next_admin_user'

/**
 * 统一读取后台访问令牌，禁止业务模块直接访问 localStorage
 */
export function getAccessToken(): string | null {
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY)
  } catch {
    return null
  }
}

/**
 * 统一写入后台访问令牌
 */
export function setAccessToken(token: string): void {
  window.localStorage.setItem(TOKEN_STORAGE_KEY, token)
}

/**
 * 读取当前登录管理员信息
 */
export function getStoredUser(): AdminUserInfo | null {
  try {
    const raw = window.localStorage.getItem(USER_STORAGE_KEY)
    return raw ? (JSON.parse(raw) as AdminUserInfo) : null
  } catch {
    return null
  }
}

/**
 * 写入当前登录管理员信息
 */
export function setStoredUser(user: AdminUserInfo): void {
  window.localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(user))
}

/**
 * 清除所有后台认证凭据
 */
export function clearAuthStorage(): void {
  window.localStorage.removeItem(TOKEN_STORAGE_KEY)
  window.localStorage.removeItem(USER_STORAGE_KEY)
}
