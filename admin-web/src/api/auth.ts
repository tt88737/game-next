import { http } from '@/utils/http'
import type {
  AdminBindTotpLoginParams,
  AdminLoginParams,
  AdminLoginResponse,
  AdminMenuItem,
  AdminProfileRecord,
  AdminUserTotpSetupResponse,
  ChangeAdminPasswordParams,
  UpdateAdminProfileParams
} from '@/types/api'

/**
 * 管理员登录
 */
export function loginAdmin(data: AdminLoginParams): Promise<AdminLoginResponse> {
  return http.post<AdminLoginResponse, AdminLoginParams>('/admin/auth/login', data, {
    noMutationReplay: true
  })
}

/**
 * 管理员绑定谷歌 2FA 并完成登录
 */
export function bindAndLoginTotp(data: AdminBindTotpLoginParams): Promise<AdminLoginResponse> {
  return http.post<AdminLoginResponse, AdminBindTotpLoginParams>(
    '/admin/auth/totp/bind-and-login',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 获取当前管理员动态菜单树
 */
export function fetchAdminMenus(): Promise<AdminMenuItem[]> {
  return http.get<AdminMenuItem[]>('/admin/auth/menus')
}

/**
 * 获取当前管理员权限标识列表
 */
export function fetchAdminPermissions(): Promise<string[]> {
  return http.get<string[]>('/admin/auth/permissions')
}

/**
 * 获取当前登录管理员个人资料
 */
export function fetchAdminProfile(): Promise<AdminProfileRecord> {
  return http.get<AdminProfileRecord>('/admin/auth/profile')
}

/**
 * 更新当前登录管理员基本资料
 */
export function updateAdminProfile(data: UpdateAdminProfileParams): Promise<void> {
  return http.put<void, UpdateAdminProfileParams>('/admin/auth/profile', data, {
    noMutationReplay: true
  })
}

/**
 * 修改当前登录管理员密码
 */
export function changeAdminPassword(data: ChangeAdminPasswordParams): Promise<void> {
  return http.put<void, ChangeAdminPasswordParams>('/admin/auth/password', data, {
    noMutationReplay: true
  })
}

/**
 * 为当前登录管理员生成 Google 2FA 密钥与二维码链接
 */
export function setupMyAdminTotp(): Promise<AdminUserTotpSetupResponse> {
  return http.post<AdminUserTotpSetupResponse>('/admin/auth/totp/setup', undefined, {
    noMutationReplay: true
  })
}

/**
 * 校验动态码并启用当前登录管理员 Google 2FA
 */
export function enableMyAdminTotp(code: string): Promise<void> {
  return http.post<void, { code: string }>(
    '/admin/auth/totp/enable',
    { code },
    { noMutationReplay: true }
  )
}

/**
 * 切换当前登录管理员 Google 2FA 启用状态
 */
export function updateMyAdminTotpStatus(enabled: boolean): Promise<void> {
  return http.put<void, { enabled: boolean }>(
    '/admin/auth/totp/status',
    { enabled },
    { noMutationReplay: true }
  )
}
