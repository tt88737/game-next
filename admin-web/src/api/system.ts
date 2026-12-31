import { http } from '@/utils/http'
import type {
  AdminGoogleAuthSwitchResponse,
  AdminUserTotpSetupResponse,
  AuditLogRollbackParams,
  AuditLogRollbackResult,
  ComplianceConfig,
  CreateIpWhitelistParams,
  CreateSysConfigParams,
  CreateSysMenuParams,
  CreateSysRoleParams,
  CreateSysUserParams,
  PageQuery,
  PageResult,
  SaveSysAreaCodeParams,
  SaveSysI18nMessageParams,
  SaveSysNotifyChannelParams,
  SysAreaCodeRecord,
  SysAuditLogDiffVO,
  SysAuditLogPageQuery,
  SysAuditLogRecord,
  SysConfigRecord,
  SysI18nMessageRecord,
  SysIpWhitelistRecord,
  SysMenuNode,
  SysNotifyChannelRecord,
  SysNotifyLogRecord,
  SysRole,
  SysUser,
  TestNotifyChannelParams,
  TestNotifyChannelResult,
  UpdateSysConfigParams,
  UpdateSysMenuParams,
  UpdateSysRoleParams,
  UpdateSysUserParams
} from '@/types/api'

export interface SysUserQuery extends PageQuery {
  username?: string
  status?: number | ''
}

export interface SysConfigQuery extends PageQuery {
  keyword?: string
  configGroup?: string
}

export interface SysAreaCodeQuery {
  countryName?: string
  dialCode?: string
  status?: number | ''
}

/**
 * 分页查询系统用户
 */
export function fetchSystemUsers(params: SysUserQuery): Promise<PageResult<SysUser>> {
  return http.get<PageResult<SysUser>>('/admin/system/users', { params })
}

/**
 * 新增系统用户
 */
export function createSystemUser(data: CreateSysUserParams): Promise<void> {
  return http.post<void, CreateSysUserParams>('/admin/system/users', data, {
    noMutationReplay: true
  })
}

/**
 * 编辑系统用户（昵称与角色分配）
 */
export function updateSystemUser(id: string | number, data: UpdateSysUserParams): Promise<void> {
  return http.put<void, UpdateSysUserParams>(`/admin/system/users/${id}`, data)
}

/**
 * 切换系统用户状态（1正常 / 0停用）
 */
export function updateSystemUserStatus(id: string | number, status: number): Promise<void> {
  return http.post<void, { status: number }>(`/admin/system/users/${id}/status`, { status })
}

/**
 * 重置系统用户密码
 */
export function resetSystemUserPassword(id: string | number, newPassword: string): Promise<void> {
  return http.post<void, { newPassword: string }>(`/admin/system/users/${id}/reset-password`, {
    newPassword
  })
}

/**
 * 查询管理员谷歌二步登录全局开关
 */
export async function fetchAdminGoogleAuthSwitch(): Promise<boolean> {
  const res = await http.get<AdminGoogleAuthSwitchResponse | boolean>(
    '/admin/system/users/google-auth-switch'
  )
  if (typeof res === 'boolean') {
    return res
  }
  return Boolean(res?.enabled)
}

/**
 * 更新管理员谷歌二步登录全局开关
 */
export function updateAdminGoogleAuthSwitch(enabled: boolean): Promise<void> {
  return http.put<void, { enabled: boolean }>(
    '/admin/system/users/google-auth-switch',
    { enabled },
    { noMutationReplay: true }
  )
}

/**
 * 为指定管理员生成 Google 2FA 密钥与二维码链接
 */
export function setupAdminUserTotp(id: string | number): Promise<AdminUserTotpSetupResponse> {
  return http.post<AdminUserTotpSetupResponse>(
    `/admin/system/users/${id}/totp/setup`,
    undefined,
    { noMutationReplay: true }
  )
}

/**
 * 校验动态码并启用管理员 Google 2FA
 */
export function enableAdminUserTotp(id: string | number, code: string): Promise<void> {
  return http.post<void, { code: string }>(
    `/admin/system/users/${id}/totp/enable`,
    { code },
    { noMutationReplay: true }
  )
}

/**
 * 切换已绑定管理员的 Google 2FA 启用状态
 */
export function updateAdminUserTotpStatus(id: string | number, enabled: boolean): Promise<void> {
  return http.put<void, { enabled: boolean }>(
    `/admin/system/users/${id}/totp/status`,
    { enabled },
    { noMutationReplay: true }
  )
}

/**
 * 重置/解绑指定管理员的 Google 2FA
 */
export function resetAdminUserTotp(id: string | number): Promise<void> {
  return http.post<void>(`/admin/system/users/${id}/totp/reset`, undefined, {
    noMutationReplay: true
  })
}

/**
 * 获取系统角色列表（兼容分页或数组返回）
 */
export function fetchSystemRoles(
  params?: Partial<PageQuery>
): Promise<PageResult<SysRole> | SysRole[]> {
  return http.get<PageResult<SysRole> | SysRole[]>('/admin/system/roles', {
    params: { pageNo: 1, pageSize: 100, ...params }
  })
}

/**
 * 新增角色
 */
export function createSystemRole(data: CreateSysRoleParams): Promise<void> {
  return http.post<void, CreateSysRoleParams>('/admin/system/roles', data)
}

/**
 * 编辑角色
 */
export function updateSystemRole(id: string | number, data: UpdateSysRoleParams): Promise<void> {
  return http.put<void, UpdateSysRoleParams>(`/admin/system/roles/${id}`, data)
}

/**
 * 删除非内置角色
 */
export function deleteSystemRole(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/system/roles/${id}`)
}

/**
 * 获取角色已分配的菜单 ID 列表
 */
export async function fetchRoleMenuIds(id: string | number): Promise<Array<string | number>> {
  const res = await http.get<Array<string | number> | { menuIds?: Array<string | number> }>(
    `/admin/system/roles/${id}/menus`
  )
  if (Array.isArray(res)) {
    return res
  }
  return Array.isArray(res?.menuIds) ? res.menuIds : []
}

/**
 * 保存角色分配的菜单权限
 */
export function updateRoleMenus(
  id: string | number,
  menuIds: Array<string | number>
): Promise<void> {
  return http.put<void, { menuIds: Array<string | number> }>(`/admin/system/roles/${id}/menus`, {
    menuIds
  })
}

/**
 * 获取完整菜单树
 */
export function fetchSystemMenuTree(): Promise<SysMenuNode[]> {
  return http.get<SysMenuNode[]>('/admin/system/menus/tree')
}

/**
 * 新增菜单或目录
 */
export function createSystemMenu(data: CreateSysMenuParams): Promise<void> {
  return http.post<void, CreateSysMenuParams>('/admin/system/menus', data)
}

/**
 * 编辑菜单或目录
 */
export function updateSystemMenu(id: string | number, data: UpdateSysMenuParams): Promise<void> {
  return http.put<void, UpdateSysMenuParams>(`/admin/system/menus/${id}`, data)
}

/**
 * 删除菜单或目录
 */
export function deleteSystemMenu(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/system/menus/${id}`)
}

/**
 * 分页查询系统参数
 */
export function fetchSystemConfigs(params: SysConfigQuery): Promise<PageResult<SysConfigRecord>> {
  return http.get<PageResult<SysConfigRecord>>('/admin/system/configs', { params })
}

/**
 * 新增系统参数
 */
export function createSystemConfig(data: CreateSysConfigParams): Promise<void> {
  return http.post<void, CreateSysConfigParams>('/admin/system/configs', data)
}

/**
 * 编辑系统参数
 */
export function updateSystemConfig(
  id: string | number,
  data: UpdateSysConfigParams
): Promise<void> {
  return http.put<void, UpdateSysConfigParams>(`/admin/system/configs/${id}`, data)
}

/**
 * 分页查询系统操作审计日志
 */
export function fetchSystemAuditLogs(
  params: SysAuditLogPageQuery
): Promise<PageResult<SysAuditLogRecord>> {
  return http.get<PageResult<SysAuditLogRecord>>('/admin/system/audit-logs', { params })
}

/**
 * 查询单条审计日志的脱敏配置快照 Diff（仅超管）
 */
export function fetchAuditLogDiff(id: string | number): Promise<SysAuditLogDiffVO> {
  return http.get<SysAuditLogDiffVO>(`/admin/system/audit-logs/${id}/diff`)
}

/**
 * 一键回滚审计日志对应的高危配置快照（仅超管，禁止重放）
 */
export function rollbackAuditLog(
  id: string | number,
  data: AuditLogRollbackParams
): Promise<AuditLogRollbackResult> {
  return http.post<AuditLogRollbackResult, AuditLogRollbackParams>(
    `/admin/system/audit-logs/${id}/rollback`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 查询安全与合规 5 项全局开关
 */
export function fetchComplianceConfig(): Promise<ComplianceConfig> {
  return http.get<ComplianceConfig>('/admin/system/compliance-config')
}

/**
 * 保存安全与合规 5 项全局开关
 */
export function saveComplianceConfig(data: ComplianceConfig): Promise<ComplianceConfig | void> {
  return http.put<ComplianceConfig | void, ComplianceConfig>(
    '/admin/system/compliance-config',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 查询国际区号配置列表（兼容数组与分页响应）
 */
export function fetchAreaCodes(
  params?: SysAreaCodeQuery
): Promise<SysAreaCodeRecord[] | PageResult<SysAreaCodeRecord>> {
  return http.get<SysAreaCodeRecord[] | PageResult<SysAreaCodeRecord>>('/admin/system/area-codes', {
    params
  })
}

/**
 * 新增或更新国际区号配置
 */
export function saveAreaCode(data: SaveSysAreaCodeParams): Promise<SysAreaCodeRecord | void> {
  return http.post<SysAreaCodeRecord | void, SaveSysAreaCodeParams>(
    '/admin/system/area-codes',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除国际区号配置
 */
export function deleteAreaCode(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/system/area-codes/${id}`, {
    noMutationReplay: true
  })
}

export interface IpWhitelistQuery {
  ipAddress?: string
}

/**
 * 查询系统后台 IP 白名单列表（全量）
 */
export function fetchIpWhitelist(
  params?: IpWhitelistQuery
): Promise<SysIpWhitelistRecord[] | PageResult<SysIpWhitelistRecord>> {
  return http.get<SysIpWhitelistRecord[] | PageResult<SysIpWhitelistRecord>>(
    '/admin/system/ip-whitelist',
    { params }
  )
}

/**
 * 新增系统后台 IP 白名单
 */
export function createIpWhitelist(
  data: CreateIpWhitelistParams
): Promise<SysIpWhitelistRecord | void> {
  return http.post<SysIpWhitelistRecord | void, CreateIpWhitelistParams>(
    '/admin/system/ip-whitelist',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除系统后台 IP 白名单
 */
export function deleteIpWhitelist(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/system/ip-whitelist/${id}`, {
    noMutationReplay: true
  })
}

export interface NotifyLogQuery {
  channelType?: string
  target?: string
  page?: number
  size?: number
}

/**
 * 查询消息通知通道配置列表
 */
export function fetchNotifyChannels(): Promise<
  SysNotifyChannelRecord[] | PageResult<SysNotifyChannelRecord>
> {
  return http.get<SysNotifyChannelRecord[] | PageResult<SysNotifyChannelRecord>>(
    '/admin/system/notify-channels'
  )
}

/**
 * 新增或更新消息通知通道配置
 */
export function saveNotifyChannel(
  data: SaveSysNotifyChannelParams
): Promise<SysNotifyChannelRecord | void> {
  return http.post<SysNotifyChannelRecord | void, SaveSysNotifyChannelParams>(
    '/admin/system/notify-channels',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 测试发送消息（真实外发）
 */
export function testNotifyChannel(
  data: TestNotifyChannelParams
): Promise<TestNotifyChannelResult | void> {
  return http.post<TestNotifyChannelResult | void, TestNotifyChannelParams>(
    '/admin/system/notify-channels/test',
    data,
    {
      noMutationReplay: true
    }
  )
}

/**
 * 分页查询消息通道发送记录
 */
export function fetchNotifyLogs(
  params?: NotifyLogQuery
): Promise<PageResult<SysNotifyLogRecord> | SysNotifyLogRecord[]> {
  return http.get<PageResult<SysNotifyLogRecord> | SysNotifyLogRecord[]>(
    '/admin/system/notify-logs',
    { params }
  )
}

export interface SysI18nQuery {
  keyword?: string
  moduleName?: string
  page?: number
  size?: number
}

/**
 * 分页查询动态多语言词条列表
 */
export function fetchI18nMessages(
  params?: SysI18nQuery
): Promise<PageResult<SysI18nMessageRecord> | SysI18nMessageRecord[]> {
  return http.get<PageResult<SysI18nMessageRecord> | SysI18nMessageRecord[]>(
    '/admin/system/i18n',
    { params }
  )
}

/**
 * 新增或更新动态多语言词条
 */
export function saveI18nMessage(
  data: SaveSysI18nMessageParams
): Promise<SysI18nMessageRecord | void> {
  return http.post<SysI18nMessageRecord | void, SaveSysI18nMessageParams>(
    '/admin/system/i18n',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除动态多语言词条
 */
export function deleteI18nMessage(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/system/i18n/${id}`, {
    noMutationReplay: true
  })
}

export function exportI18nMessages(locale: string): Promise<Record<string, string>> {
  return http.get<Record<string, string>>('/admin/system/i18n/export', {
    params: { locale }
  })
}

export interface ImportI18nParams {
  locale: string
  moduleName?: string
  entries: Record<string, string>
}

export function importI18nMessages(
  data: ImportI18nParams
): Promise<{ locale: string; created: number; updated: number; imported: number }> {
  return http.post<{ locale: string; created: number; updated: number; imported: number }, ImportI18nParams>(
    '/admin/system/i18n/import',
    data,
    { noMutationReplay: true }
  )
}
