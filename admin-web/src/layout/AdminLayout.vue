<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowDown,
  Bell,
  Expand,
  Fold,
  FullScreen,
  Moon,
  MuteNotification,
  RefreshRight,
  Search,
  Sunny,
  SwitchButton,
  User,
  UserFilled
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAppStore } from '@/stores/app'
import { useAuthStore } from '@/stores/auth'
import { usePendingTodosStore } from '@/stores/pendingTodos'
import { useSiteBrandStore } from '@/stores/siteBrand'
import type { AdminMenuItem } from '@/types/api'
import MenuSearchModal from '@/layout/components/MenuSearchModal.vue'
import TagsView from '@/layout/components/TagsView.vue'
import {
  buildBreadcrumbs,
  getFallbackMenus,
  getMenuLabel,
  resolveMenuIcon
} from '@/layout/menuUtils'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const authStore = useAuthStore()
const pendingTodosStore = usePendingTodosStore()
const siteBrandStore = useSiteBrandStore()

const searchModalVisible = ref(false)
const isFullscreen = ref(false)

const activePath = computed(() => route.path)
const displayMenus = computed<AdminMenuItem[]>(() => getFallbackMenus(authStore.menus))

const breadcrumbs = computed(() =>
  buildBreadcrumbs(displayMenus.value, route.path, route.meta.title as string | undefined)
)

const ROLE_LABEL_MAP: Record<string, string> = {
  SUPER_ADMIN: '超级管理员',
  ADMIN: '管理员',
  OPERATOR: '运营专员',
  FINANCE: '财务专员',
  RISK: '风控专员',
  CS: '客服专员'
}

const roleLabel = computed(() => {
  const code = authStore.userInfo?.roles?.[0]
  if (!code) return '超级管理员'
  return ROLE_LABEL_MAP[code.toUpperCase()] || code
})

function syncFullscreenState(): void {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

async function toggleFullscreen(): Promise<void> {
  try {
    if (!document.fullscreenElement) {
      await document.documentElement.requestFullscreen()
    } else {
      await document.exitFullscreen()
    }
  } catch {
    ElMessage.warning('当前浏览器不支持或已拒绝全屏操作')
  }
}

async function handleLogout(): Promise<void> {
  try {
    await ElMessageBox.confirm('确认退出当前管理员账号吗？', '退出确认', {
      confirmButtonText: '确认退出',
      cancelButtonText: '取消',
      type: 'warning'
    })
    pendingTodosStore.stopPolling(true)
    authStore.logout()
    await router.replace('/login')
  } catch {
    // 用户取消
  }
}

function handleUserCommand(command: 'profile' | 'refresh' | 'logout'): void {
  if (command === 'profile') {
    void router.push('/profile')
  } else if (command === 'refresh') {
    appStore.triggerRefresh()
  } else if (command === 'logout') {
    void handleLogout()
  }
}

onMounted(() => {
  syncFullscreenState()
  void siteBrandStore.loadPublicBrand()
  pendingTodosStore.startPolling()
  document.addEventListener('fullscreenchange', syncFullscreenState)
})

onUnmounted(() => {
  pendingTodosStore.stopPolling(false)
  document.removeEventListener('fullscreenchange', syncFullscreenState)
})
</script>

<template>
  <el-container class="admin-layout h-screen overflow-hidden">
    <el-aside
      :width="appStore.sidebarCollapsed ? '64px' : '228px'"
      class="admin-aside flex flex-col border-r border-slate-800 bg-slate-900 text-slate-50 transition-[width] duration-200"
    >
      <div
        class="brand-logo flex h-14 cursor-pointer select-none items-center gap-2.5 border-b border-slate-800 px-4"
        @click="router.push('/dashboard')"
      >
        <img
          v-if="siteBrandStore.siteLogoUrl"
          :src="siteBrandStore.siteLogoUrl"
          alt="logo"
          class="h-8 w-8 rounded-lg object-cover shrink-0"
        />
        <span v-else class="brand-badge">{{ siteBrandStore.badgeText }}</span>
        <span
          v-show="!appStore.sidebarCollapsed"
          class="truncate text-[15px] font-semibold text-slate-50"
        >
          {{ siteBrandStore.siteName }} 后台
        </span>
      </div>

      <el-scrollbar class="flex-1">
        <el-menu
          :default-active="activePath"
          :collapse="appStore.sidebarCollapsed"
          :collapse-transition="false"
          router
          background-color="#0f172a"
          text-color="#cbd5e1"
          active-text-color="#f59e0b"
          class="aside-menu !border-r-0"
        >
          <template v-for="item in displayMenus" :key="item.id">
            <el-sub-menu
              v-if="item.children && item.children.length > 0"
              :index="item.path || String(item.id)"
            >
              <template #title>
                <el-icon><component :is="resolveMenuIcon(item.icon, item.path)" /></el-icon>
                <span class="menu-title-with-badge">
                  <span class="truncate">{{ getMenuLabel(item) }}</span>
                  <span
                    v-if="!appStore.sidebarCollapsed && pendingTodosStore.getSubMenuBadgeCount(item.children) > 0"
                    class="menu-badge-pill"
                  >
                    {{
                      pendingTodosStore.getSubMenuBadgeCount(item.children) > 99
                        ? '99+'
                        : pendingTodosStore.getSubMenuBadgeCount(item.children)
                    }}
                  </span>
                </span>
                <span
                  v-if="appStore.sidebarCollapsed && pendingTodosStore.getSubMenuBadgeCount(item.children) > 0"
                  class="menu-collapsed-dot"
                />
              </template>
              <el-menu-item
                v-for="child in item.children"
                :key="child.id"
                :index="child.path"
              >
                <el-icon><component :is="resolveMenuIcon(child.icon, child.path)" /></el-icon>
                <template #title>
                  <span class="menu-title-with-badge">
                    <span class="truncate">{{ getMenuLabel(child) }}</span>
                    <span
                      v-if="pendingTodosStore.getBadgeCountForPath(child.path) > 0"
                      class="menu-badge-pill"
                      :class="{ 'is-alert': pendingTodosStore.isAlertPath(child.path) }"
                    >
                      {{
                        pendingTodosStore.getBadgeCountForPath(child.path) > 99
                          ? '99+'
                          : pendingTodosStore.getBadgeCountForPath(child.path)
                      }}
                    </span>
                  </span>
                </template>
              </el-menu-item>
            </el-sub-menu>

            <el-menu-item v-else :index="item.path">
              <el-icon><component :is="resolveMenuIcon(item.icon, item.path)" /></el-icon>
              <template #title>
                <span class="menu-title-with-badge">
                  <span class="truncate">{{ getMenuLabel(item) }}</span>
                  <span
                    v-if="pendingTodosStore.getBadgeCountForPath(item.path) > 0"
                    class="menu-badge-pill"
                    :class="{ 'is-alert': pendingTodosStore.isAlertPath(item.path) }"
                  >
                    {{
                      pendingTodosStore.getBadgeCountForPath(item.path) > 99
                        ? '99+'
                        : pendingTodosStore.getBadgeCountForPath(item.path)
                    }}
                  </span>
                </span>
              </template>
            </el-menu-item>
          </template>
        </el-menu>
      </el-scrollbar>
    </el-aside>

    <el-container class="flex min-w-0 flex-1 flex-col">
      <el-header
        class="admin-header !flex !h-14 items-center justify-between border-b border-slate-200 bg-white !px-4 dark:border-slate-800 dark:bg-slate-900"
      >
        <div class="flex min-w-0 items-center gap-3">
          <el-button
            link
            class="!p-1.5 text-slate-600 hover:text-slate-900 dark:text-slate-300 dark:hover:text-white"
            :aria-label="appStore.sidebarCollapsed ? '展开菜单' : '收起菜单'"
            @click="appStore.toggleSidebar()"
          >
            <el-icon :size="18">
              <Expand v-if="appStore.sidebarCollapsed" />
              <Fold v-else />
            </el-icon>
          </el-button>

          <el-breadcrumb separator="/" class="hidden sm:flex">
            <el-breadcrumb-item v-for="(crumb, idx) in breadcrumbs" :key="`${crumb.title}-${idx}`">
              <span
                :class="
                  idx === breadcrumbs.length - 1
                    ? 'font-medium text-slate-800 dark:text-slate-100'
                    : 'text-slate-500 dark:text-slate-400'
                "
              >
                {{ crumb.title }}
              </span>
            </el-breadcrumb-item>
          </el-breadcrumb>
        </div>

        <div class="flex shrink-0 items-center gap-2 sm:gap-3">
          <button
            type="button"
            class="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs text-slate-500 transition-colors hover:border-slate-300 hover:bg-slate-100 hover:text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300 dark:hover:border-slate-600 dark:hover:bg-slate-700"
            @click="searchModalVisible = true"
          >
            <el-icon><Search /></el-icon>
            <span class="hidden md:inline">快捷搜索</span>
            <kbd
              class="hidden rounded border border-slate-200 bg-white px-1.5 py-0.5 font-mono text-[10px] text-slate-400 md:inline dark:border-slate-600 dark:bg-slate-900 dark:text-slate-400"
            >
              Ctrl+K
            </kbd>
          </button>

          <el-tooltip
            :content="
              pendingTodosStore.soundEnabled
                ? '新待办/告警提示音已开启（点击静音）'
                : '新待办/告警提示音已静音（点击开启）'
            "
            placement="bottom"
          >
            <el-button
              circle
              text
              :class="
                pendingTodosStore.soundEnabled
                  ? '!text-amber-500 hover:!bg-amber-50 dark:!text-amber-300 dark:hover:!bg-slate-800'
                  : '!text-slate-500 hover:!bg-slate-100 dark:!text-slate-400 dark:hover:!bg-slate-800'
              "
              :aria-label="pendingTodosStore.soundEnabled ? '静音待办提示音' : '开启待办提示音'"
              @click="pendingTodosStore.toggleSound()"
            >
              <el-icon :size="17">
                <Bell v-if="pendingTodosStore.soundEnabled" />
                <MuteNotification v-else />
              </el-icon>
            </el-button>
          </el-tooltip>

          <el-tooltip :content="isFullscreen ? '退出全屏' : '全屏显示'" placement="bottom">
            <el-button
              circle
              text
              class="!text-slate-600 hover:!bg-slate-100 dark:!text-slate-300 dark:hover:!bg-slate-800"
              :aria-label="isFullscreen ? '退出全屏' : '全屏显示'"
              @click="toggleFullscreen"
            >
              <el-icon :size="17"><FullScreen /></el-icon>
            </el-button>
          </el-tooltip>

          <el-tooltip
            :content="appStore.isDark ? '切换亮色模式' : '切换暗黑模式'"
            placement="bottom"
          >
            <el-button
              circle
              text
              class="!text-slate-600 hover:!bg-slate-100 dark:!text-amber-300 dark:hover:!bg-slate-800"
              :aria-label="appStore.isDark ? '切换亮色模式' : '切换暗黑模式'"
              @click="appStore.toggleDark()"
            >
              <el-icon :size="17">
                <Sunny v-if="appStore.isDark" />
                <Moon v-else />
              </el-icon>
            </el-button>
          </el-tooltip>

          <el-tag type="warning" effect="plain" size="small" class="hidden sm:inline-flex">
            {{ roleLabel }}
          </el-tag>

          <el-dropdown trigger="click" @command="handleUserCommand">
            <div
              class="flex cursor-pointer items-center gap-1.5 rounded-lg px-2 py-1 text-sm text-slate-700 transition-colors hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800"
            >
              <el-avatar :size="26" class="!bg-amber-500 !text-slate-900">
                <el-icon><UserFilled /></el-icon>
              </el-avatar>
              <span class="max-w-[100px] truncate font-medium">{{ authStore.displayName }}</span>
              <el-icon class="text-xs text-slate-400"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile" :icon="User">
                  个人中心
                </el-dropdown-item>
                <el-dropdown-item command="refresh" :icon="RefreshRight">
                  刷新当前页面
                </el-dropdown-item>
                <el-dropdown-item command="logout" :icon="SwitchButton" divided>
                  退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <TagsView />

      <el-main class="admin-content flex-1 overflow-y-auto bg-slate-100 !p-5 dark:bg-slate-950">
        <router-view v-slot="{ Component, route: currentRoute }">
          <transition name="fade-transform" mode="out-in">
            <keep-alive :include="['FinanceRecharge', 'FinanceWithdraw', 'OpsReplenishment', 'OpsWorkOrders']">
              <component
                :is="Component"
                v-if="Component"
                :key="`${currentRoute.path}-${appStore.refreshKey}`"
              />
            </keep-alive>
          </transition>
        </router-view>
      </el-main>
    </el-container>

    <MenuSearchModal v-model="searchModalVisible" />
  </el-container>
</template>

<style scoped>
.brand-badge {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  background: linear-gradient(135deg, #f59e0b, #d97706);
  color: #0f172a;
  font-weight: 800;
  font-size: 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.menu-title-with-badge {
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
  min-width: 0;
  padding-right: 4px;
}

.menu-badge-pill {
  flex-shrink: 0;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9999px;
  background-color: #ef4444;
  color: #ffffff;
  font-size: 11px;
  font-weight: 700;
  line-height: 18px;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

.menu-badge-pill.is-alert {
  background-color: #dc2626;
  box-shadow: 0 0 0 2px rgba(220, 38, 38, 0.28);
}

.menu-collapsed-dot {
  position: absolute;
  top: 10px;
  right: 12px;
  width: 7px;
  height: 7px;
  border-radius: 9999px;
  background-color: #ef4444;
}
</style>
