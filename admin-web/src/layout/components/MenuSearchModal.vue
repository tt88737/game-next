<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Search } from '@element-plus/icons-vue'
import type { InputInstance } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  flattenMenusForSearch,
  getFallbackMenus,
  resolveMenuIcon,
  type SearchableMenuItem
} from '@/layout/menuUtils'

const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
}>()

const router = useRouter()
const authStore = useAuthStore()

const keyword = ref('')
const activeIndex = ref(0)
const inputRef = ref<InputInstance | null>(null)

const allMenus = computed<SearchableMenuItem[]>(() =>
  flattenMenusForSearch(getFallbackMenus(authStore.menus))
)

const quickActions = computed<SearchableMenuItem[]>(() => {
  const raw = keyword.value.trim()
  if (!raw) return []

  const actions: SearchableMenuItem[] = []
  const encoded = encodeURIComponent(raw)

  if (/^\d+$/.test(raw) || /^player/i.test(raw)) {
    actions.push({
      id: `quick-member-${raw}`,
      title: `按会员搜索：${raw}`,
      path: `/member/list?keyword=${encoded}`,
      breadcrumb: '快捷直达 / 会员列表',
      icon: 'member',
      isQuickAction: true
    })
  }
  if (/^rcg/i.test(raw)) {
    actions.push({
      id: `quick-rcg-${raw}`,
      title: `按充值单号搜索：${raw}`,
      path: `/finance/recharge?orderNo=${encoded}`,
      breadcrumb: '快捷直达 / 充值审核',
      icon: 'recharge',
      isQuickAction: true
    })
  }
  if (/^wdr/i.test(raw)) {
    actions.push({
      id: `quick-wdr-${raw}`,
      title: `按提现单号搜索：${raw}`,
      path: `/finance/withdraw?orderNo=${encoded}`,
      breadcrumb: '快捷直达 / 提现审核',
      icon: 'withdraw',
      isQuickAction: true
    })
  }
  if (/^rpl/i.test(raw)) {
    actions.push({
      id: `quick-rpl-${raw}`,
      title: `按补单号搜索：${raw}`,
      path: `/ops/replenishment?orderNo=${encoded}`,
      breadcrumb: '快捷直达 / UTR补单与工单配置',
      icon: 'ops',
      isQuickAction: true
    })
  }

  return actions
})

const filteredMenus = computed<SearchableMenuItem[]>(() => {
  const q = keyword.value.trim().toLowerCase()
  const matchedMenus = !q
    ? allMenus.value
    : allMenus.value.filter(
        (item) =>
          item.title.toLowerCase().includes(q) ||
          item.breadcrumb.toLowerCase().includes(q) ||
          item.path.toLowerCase().includes(q) ||
          Boolean(item.aliases?.some((alias) => alias.toLowerCase().includes(q)))
      )

  return [...quickActions.value, ...matchedMenus]
})

watch(filteredMenus, (list) => {
  if (list.length === 0) {
    activeIndex.value = -1
  } else if (activeIndex.value < 0 || activeIndex.value >= list.length) {
    activeIndex.value = 0
  }
})

watch(
  () => props.modelValue,
  async (visible) => {
    if (visible) {
      keyword.value = ''
      activeIndex.value = 0
      await nextTick()
      inputRef.value?.focus()
    }
  }
)

function closeModal(): void {
  emit('update:modelValue', false)
}

function selectItem(item: SearchableMenuItem): void {
  closeModal()
  if (router.currentRoute.value.fullPath !== item.path) {
    void router.push(item.path)
  }
}

function handleInputKeydown(event: KeyboardEvent): void {
  const list = filteredMenus.value
  if (list.length === 0) return

  if (event.key === 'ArrowDown') {
    event.preventDefault()
    activeIndex.value = (activeIndex.value + 1) % list.length
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    activeIndex.value = (activeIndex.value - 1 + list.length) % list.length
  } else if (event.key === 'Enter') {
    event.preventDefault()
    const target = list[activeIndex.value] ?? list[0]
    if (target) {
      selectItem(target)
    }
  }
}

function handleGlobalKeydown(event: KeyboardEvent): void {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    emit('update:modelValue', !props.modelValue)
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleGlobalKeydown)
})

onUnmounted(() => {
  window.removeEventListener('keydown', handleGlobalKeydown)
})
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    width="560px"
    :show-close="false"
    align-center
    append-to-body
    class="menu-search-dialog"
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
  >
    <template #header>
      <div class="flex items-center gap-2 border-b border-slate-100 pb-3 dark:border-slate-800">
        <el-input
          ref="inputRef"
          v-model="keyword"
          placeholder="搜索菜单、拼音首字母(如 czsh/txsh/bd/wf)，或输入会员号/单号(RCG/WDR/RPL)"
          clearable
          size="large"
          :prefix-icon="Search"
          @keydown="handleInputKeydown"
        />
      </div>
    </template>

    <div class="max-h-[340px] overflow-y-auto pr-1">
      <div
        v-if="filteredMenus.length === 0"
        class="py-10 text-center text-sm text-slate-400 dark:text-slate-500"
      >
        未找到匹配的授权菜单
      </div>

      <div v-else class="space-y-1">
        <button
          v-for="(item, index) in filteredMenus"
          :key="item.id"
          type="button"
          :class="[
            'flex w-full items-center justify-between rounded-lg px-3 py-2.5 text-left transition-colors',
            index === activeIndex
              ? 'bg-amber-500/15 text-amber-700 dark:bg-amber-400/15 dark:text-amber-300'
              : 'text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-800'
          ]"
          @mouseenter="activeIndex = index"
          @click="selectItem(item)"
        >
          <div class="flex min-w-0 items-center gap-3">
            <el-icon class="shrink-0 text-base">
              <component :is="resolveMenuIcon(item.icon, item.path)" />
            </el-icon>
            <div class="min-w-0">
              <div class="flex items-center gap-2 truncate text-sm font-medium">
                <span class="truncate">{{ item.title }}</span>
                <el-tag v-if="item.isQuickAction" size="small" type="warning" effect="plain">
                  快捷直达
                </el-tag>
              </div>
              <div class="truncate text-xs text-slate-400 dark:text-slate-500">
                {{ item.breadcrumb }}
              </div>
            </div>
          </div>
          <span class="ml-3 shrink-0 font-mono text-xs text-slate-400 dark:text-slate-500">
            {{ item.path }}
          </span>
        </button>
      </div>
    </div>

    <template #footer>
      <div
        class="flex items-center justify-between border-t border-slate-100 pt-2.5 text-xs text-slate-400 dark:border-slate-800 dark:text-slate-500"
      >
        <span>共 {{ filteredMenus.length }} 个可访问页面</span>
        <div class="flex items-center gap-3">
          <span><kbd class="rounded border px-1 py-0.5">↑</kbd> <kbd class="rounded border px-1 py-0.5">↓</kbd> 选择</span>
          <span><kbd class="rounded border px-1 py-0.5">Enter</kbd> 跳转</span>
          <span><kbd class="rounded border px-1 py-0.5">Esc</kbd> 关闭</span>
        </div>
      </div>
    </template>
  </el-dialog>
</template>
