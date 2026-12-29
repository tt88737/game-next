import { defineStore } from 'pinia'
import { ref } from 'vue'

const SIDEBAR_STORAGE_KEY = 'gn_admin_sidebar_collapsed'
const THEME_DARK_STORAGE_KEY = 'gn_admin_theme_dark'

function readBooleanStorage(key: string, fallback = false): boolean {
  try {
    const raw = localStorage.getItem(key)
    if (raw === null) return fallback
    return raw === 'true'
  } catch {
    return fallback
  }
}

function writeBooleanStorage(key: string, value: boolean): void {
  try {
    localStorage.setItem(key, String(value))
  } catch {
    // 忽略本地存储异常
  }
}

export const useAppStore = defineStore('admin-app', () => {
  const sidebarCollapsed = ref<boolean>(readBooleanStorage(SIDEBAR_STORAGE_KEY, false))
  const isDark = ref<boolean>(readBooleanStorage(THEME_DARK_STORAGE_KEY, false))
  const refreshKey = ref<number>(0)

  function syncDarkClass(dark: boolean): void {
    if (typeof document !== 'undefined') {
      document.documentElement.classList.toggle('dark', dark)
    }
  }

  // 初始化时立即同步暗黑模式类名
  syncDarkClass(isDark.value)

  function setSidebarCollapsed(collapsed: boolean): void {
    sidebarCollapsed.value = collapsed
    writeBooleanStorage(SIDEBAR_STORAGE_KEY, collapsed)
  }

  function toggleSidebar(): void {
    setSidebarCollapsed(!sidebarCollapsed.value)
  }

  function setDark(dark: boolean): void {
    isDark.value = dark
    syncDarkClass(dark)
    writeBooleanStorage(THEME_DARK_STORAGE_KEY, dark)
  }

  function toggleDark(): void {
    setDark(!isDark.value)
  }

  function triggerRefresh(): void {
    refreshKey.value += 1
  }

  return {
    sidebarCollapsed,
    isDark,
    refreshKey,
    setSidebarCollapsed,
    toggleSidebar,
    setDark,
    toggleDark,
    triggerRefresh
  }
})
