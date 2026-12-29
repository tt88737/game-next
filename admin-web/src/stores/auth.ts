import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { bindAndLoginTotp, fetchAdminMenus, fetchAdminPermissions, loginAdmin } from '@/api/auth'
import type {
  AdminBindTotpLoginParams,
  AdminLoginParams,
  AdminLoginResponse,
  AdminMenuItem,
  AdminUserInfo
} from '@/types/api'
import {
  clearAuthStorage,
  getAccessToken,
  getStoredUser,
  setAccessToken,
  setStoredUser
} from '@/utils/token'

/**
 * 将后端返回的菜单（可能是树形，也可能是带 parentId 的扁平数组）统一规范为树形结构
 */
function normalizeMenuTree(items: AdminMenuItem[]): AdminMenuItem[] {
  if (!Array.isArray(items) || items.length === 0) {
    return []
  }
  const hasChildrenField = items.some((item) => Array.isArray(item.children) && item.children.length > 0)
  if (hasChildrenField) {
    return items
  }
  const map = new Map<string | number, AdminMenuItem>()
  const roots: AdminMenuItem[] = []
  for (const item of items) {
    map.set(item.id, { ...item, children: [] })
  }
  for (const item of items) {
    const node = map.get(item.id)!
    const parentId = item.parentId
    if (parentId !== null && parentId !== undefined && parentId !== 0 && parentId !== '0' && map.has(parentId)) {
      map.get(parentId)!.children!.push(node)
    } else {
      roots.push(node)
    }
  }
  return roots
}

export const useAuthStore = defineStore('admin-auth', () => {
  const token = ref<string | null>(getAccessToken())
  const userInfo = ref<AdminUserInfo | null>(getStoredUser())
  const permissions = ref<string[]>(
    Array.isArray(userInfo.value?.permissions) ? userInfo.value.permissions : []
  )
  const menus = ref<AdminMenuItem[]>([])
  const menusLoaded = ref(false)

  const isAuthenticated = computed(() => Boolean(token.value))
  const displayName = computed(
    () => userInfo.value?.nickname || userInfo.value?.username || '管理员'
  )

  function syncPermissions(nextPerms: string[]): void {
    permissions.value = nextPerms
    if (userInfo.value) {
      const updatedProfile: AdminUserInfo = {
        ...userInfo.value,
        permissions: nextPerms
      }
      userInfo.value = updatedProfile
      setStoredUser(updatedProfile)
    }
  }

  function hasPermission(value: string | string[]): boolean {
    if (!value || (Array.isArray(value) && value.length === 0)) {
      return true
    }
    if (
      userInfo.value?.roles?.includes('SUPER_ADMIN') ||
      permissions.value.includes('*:*:*')
    ) {
      return true
    }
    if (Array.isArray(value)) {
      return value.some((perm) => permissions.value.includes(perm))
    }
    return permissions.value.includes(value)
  }

  function applyAuthSession(res: AdminLoginResponse, fallbackUsername: string): void {
    const nextToken = res.token || ''
    token.value = nextToken
    setAccessToken(nextToken)

    const resolvedPerms = Array.isArray(res.permissions)
      ? res.permissions
      : Array.isArray(res.userInfo?.permissions)
        ? res.userInfo.permissions
        : []

    const profile: AdminUserInfo = res.userInfo
      ? {
          ...res.userInfo,
          permissions: resolvedPerms
        }
      : {
          id: res.userId ?? '',
          username: res.username || fallbackUsername,
          nickname: res.nickname || fallbackUsername,
          roles: res.roles,
          permissions: resolvedPerms
        }
    userInfo.value = profile
    permissions.value = resolvedPerms
    setStoredUser(profile)

    menus.value = []
    menusLoaded.value = false
  }

  async function login(params: AdminLoginParams): Promise<AdminLoginResponse> {
    const res = await loginAdmin(params)
    if (res.needTotpBind || res.needTotpCode || !res.token) {
      return res
    }
    applyAuthSession(res, params.username)
    return res
  }

  async function bindAndLogin(
    params: AdminBindTotpLoginParams,
    fallbackUsername = ''
  ): Promise<AdminLoginResponse> {
    const res = await bindAndLoginTotp(params)
    if (!res.token) {
      throw new Error('绑定成功但未返回有效登录令牌')
    }
    applyAuthSession(res, fallbackUsername)
    return res
  }

  async function loadMenus(): Promise<AdminMenuItem[]> {
    const [rawMenus, remotePerms] = await Promise.all([
      fetchAdminMenus(),
      fetchAdminPermissions().catch(() => null)
    ])
    if (Array.isArray(remotePerms)) {
      syncPermissions(remotePerms)
    }
    const tree = normalizeMenuTree(rawMenus)
    menus.value = tree
    menusLoaded.value = true
    return tree
  }

  function syncNickname(nickname: string): void {
    if (!userInfo.value) {
      return
    }
    const updatedProfile: AdminUserInfo = {
      ...userInfo.value,
      nickname
    }
    userInfo.value = updatedProfile
    setStoredUser(updatedProfile)
  }

  function logout(): void {
    clearAuthStorage()
    token.value = null
    userInfo.value = null
    permissions.value = []
    menus.value = []
    menusLoaded.value = false
  }

  return {
    token,
    userInfo,
    permissions,
    menus,
    menusLoaded,
    isAuthenticated,
    displayName,
    hasPermission,
    login,
    bindAndLogin,
    loadMenus,
    syncNickname,
    logout
  }
})
