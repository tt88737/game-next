<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowDown,
  Back,
  CircleClose,
  Close,
  FolderDelete,
  RefreshRight,
  Right
} from '@element-plus/icons-vue'
import { useAppStore } from '@/stores/app'
import { useTagsViewStore, type TagViewItem } from '@/stores/tagsView'

const route = useRoute()
const router = useRouter()
const appStore = useAppStore()
const tagsViewStore = useTagsViewStore()

const scrollContainerRef = ref<HTMLElement | null>(null)
const canScrollLeft = ref(false)
const canScrollRight = ref(false)
const contextMenuVisible = ref(false)
const contextMenuPos = ref({ left: 0, top: 0 })
const contextTargetTag = ref<TagViewItem | null>(null)

const visitedViews = computed(() => tagsViewStore.visitedViews)
const activePath = computed(() => route.path)

function updateScrollMasks(): void {
  const el = scrollContainerRef.value
  if (!el) {
    canScrollLeft.value = false
    canScrollRight.value = false
    return
  }
  canScrollLeft.value = el.scrollLeft > 4
  canScrollRight.value = el.scrollWidth - el.clientWidth - el.scrollLeft > 4
}

watch(
  () => route.path,
  () => {
    tagsViewStore.addView(route)
    void nextTick(() => {
      const activeEl = scrollContainerRef.value?.querySelector('.tag-item.is-active') as HTMLElement | null
      activeEl?.scrollIntoView({ behavior: 'smooth', inline: 'center', block: 'nearest' })
      updateScrollMasks()
    })
  },
  { immediate: true }
)

watch(
  () => visitedViews.value.length,
  () => {
    void nextTick(updateScrollMasks)
  }
)

function handleWheel(event: WheelEvent): void {
  const el = scrollContainerRef.value
  if (!el) return
  el.scrollLeft += event.deltaY !== 0 ? event.deltaY : event.deltaX
  updateScrollMasks()
}

function navigateToFallback(): void {
  const views = tagsViewStore.visitedViews
  const latest = views[views.length - 1]
  const targetPath = latest ? latest.path : '/dashboard'
  if (route.path !== targetPath) {
    void router.push(targetPath)
  }
}

function isTagActive(tag: TagViewItem): boolean {
  return tag.path === activePath.value
}

function handleTagClick(tag: TagViewItem): void {
  if (tag.path !== route.path) {
    void router.push(tag.path)
  }
}

function closeTag(tag: TagViewItem): void {
  if (tag.affix) return
  const wasActive = isTagActive(tag)
  const remaining = tagsViewStore.delView(tag.path)
  if (wasActive) {
    const latest = remaining[remaining.length - 1]
    void router.push(latest ? latest.path : '/dashboard')
  }
}

function refreshTag(tag: TagViewItem): void {
  if (tag.path !== route.path) {
    void router.push(tag.path).then(() => {
      appStore.triggerRefresh()
    })
  } else {
    appStore.triggerRefresh()
  }
}

function closeLeft(tag: TagViewItem): void {
  tagsViewStore.delLeftViews(tag.path)
  if (!tagsViewStore.visitedViews.some((v) => v.path === route.path)) {
    void router.push(tag.path)
  }
}

function closeRight(tag: TagViewItem): void {
  tagsViewStore.delRightViews(tag.path)
  if (!tagsViewStore.visitedViews.some((v) => v.path === route.path)) {
    void router.push(tag.path)
  }
}

function closeOthers(tag: TagViewItem): void {
  tagsViewStore.delOthersViews(tag.path)
  if (route.path !== tag.path) {
    void router.push(tag.path)
  }
}

function closeAll(): void {
  tagsViewStore.delAllViews()
  if (!tagsViewStore.visitedViews.some((v) => v.path === route.path)) {
    navigateToFallback()
  }
}

function openContextMenu(tag: TagViewItem, event: MouseEvent): void {
  contextTargetTag.value = tag
  const menuWidth = 148
  const maxLeft = window.innerWidth - menuWidth - 8
  contextMenuPos.value = {
    left: Math.min(event.clientX, maxLeft),
    top: event.clientY + 4
  }
  contextMenuVisible.value = true
}

function closeContextMenu(): void {
  contextMenuVisible.value = false
}

type TagActionCommand = 'refresh' | 'close' | 'closeLeft' | 'closeRight' | 'closeOthers' | 'closeAll'

function executeTagAction(command: TagActionCommand, target?: TagViewItem | null): void {
  const tag =
    target ??
    visitedViews.value.find((v) => v.path === activePath.value) ??
    visitedViews.value[0]
  if (!tag) return

  switch (command) {
    case 'refresh':
      refreshTag(tag)
      break
    case 'close':
      closeTag(tag)
      break
    case 'closeLeft':
      closeLeft(tag)
      break
    case 'closeRight':
      closeRight(tag)
      break
    case 'closeOthers':
      closeOthers(tag)
      break
    case 'closeAll':
      closeAll()
      break
  }
  closeContextMenu()
}

function canCloseLeft(tag: TagViewItem | null): boolean {
  if (!tag) return false
  const idx = visitedViews.value.findIndex((v) => v.path === tag.path)
  return visitedViews.value.slice(0, idx).some((v) => !v.affix)
}

function canCloseRight(tag: TagViewItem | null): boolean {
  if (!tag) return false
  const idx = visitedViews.value.findIndex((v) => v.path === tag.path)
  return idx >= 0 && visitedViews.value.slice(idx + 1).some((v) => !v.affix)
}

const currentActiveTag = computed<TagViewItem | null>(
  () => visitedViews.value.find((v) => v.path === activePath.value) ?? null
)

onMounted(() => {
  document.addEventListener('click', closeContextMenu)
  window.addEventListener('resize', updateScrollMasks)
  void nextTick(updateScrollMasks)
})

onUnmounted(() => {
  document.removeEventListener('click', closeContextMenu)
  window.removeEventListener('resize', updateScrollMasks)
})
</script>

<template>
  <div
    class="tags-view-bar flex h-10 select-none items-center justify-between border-b border-slate-200 bg-white px-3 dark:border-slate-800 dark:bg-slate-900"
  >
    <div class="relative min-w-0 flex-1">
      <div v-if="canScrollLeft" class="tags-mask tags-mask-left" />
      <div
        ref="scrollContainerRef"
        class="tags-scroll-container flex items-center gap-1.5 overflow-x-auto py-1 pr-5"
        @scroll="updateScrollMasks"
        @wheel.prevent="handleWheel"
      >
        <div
          v-for="tag in visitedViews"
          :key="tag.path"
          :class="[
            'tag-item group inline-flex h-7 shrink-0 cursor-pointer items-center gap-1.5 rounded-md border px-2.5 text-xs font-medium transition-all',
            isTagActive(tag)
              ? 'is-active border-amber-500/40 bg-amber-500/10 text-amber-600 dark:border-amber-400/40 dark:bg-amber-400/15 dark:text-amber-300'
              : 'border-slate-200 bg-slate-50 text-slate-600 hover:border-slate-300 hover:bg-slate-100 hover:text-slate-900 dark:border-slate-700 dark:bg-slate-800/80 dark:text-slate-300 dark:hover:border-slate-600 dark:hover:bg-slate-800 dark:hover:text-white'
          ]"
          :title="tag.title"
          @click="handleTagClick(tag)"
          @mousedown.middle.prevent="closeTag(tag)"
          @contextmenu.prevent="openContextMenu(tag, $event)"
        >
          <span
            :class="[
              'h-1.5 w-1.5 rounded-full transition-colors',
              isTagActive(tag) ? 'bg-amber-500 dark:bg-amber-400' : 'bg-slate-300 dark:bg-slate-600'
            ]"
          />
          <span class="max-w-[120px] truncate">{{ tag.title }}</span>
          <el-icon
            v-if="!tag.affix"
            class="ml-0.5 rounded-full p-0.5 text-[11px] opacity-65 transition-all hover:bg-slate-300/60 hover:opacity-100 dark:hover:bg-slate-600"
            @click.stop="closeTag(tag)"
          >
            <Close />
          </el-icon>
        </div>
      </div>
      <div v-if="canScrollRight" class="tags-mask tags-mask-right" />
    </div>

    <div class="flex shrink-0 items-center border-l border-slate-200 pl-3 dark:border-slate-800">
      <el-dropdown trigger="click" @command="(cmd: TagActionCommand) => executeTagAction(cmd)">
        <el-button size="small" text class="!px-2 text-slate-600 dark:text-slate-300">
          <span class="mr-1 text-xs">标签操作</span>
          <el-icon><ArrowDown /></el-icon>
        </el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="refresh" :icon="RefreshRight">刷新当前页</el-dropdown-item>
            <el-dropdown-item
              command="close"
              :icon="Close"
              :disabled="Boolean(currentActiveTag?.affix)"
            >
              关闭当前
            </el-dropdown-item>
            <el-dropdown-item
              command="closeLeft"
              :icon="Back"
              :disabled="!canCloseLeft(currentActiveTag)"
              divided
            >
              关闭左侧
            </el-dropdown-item>
            <el-dropdown-item
              command="closeRight"
              :icon="Right"
              :disabled="!canCloseRight(currentActiveTag)"
            >
              关闭右侧
            </el-dropdown-item>
            <el-dropdown-item command="closeOthers" :icon="CircleClose">关闭其他</el-dropdown-item>
            <el-dropdown-item command="closeAll" :icon="FolderDelete">关闭全部</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <Teleport to="body">
      <div
        v-if="contextMenuVisible && contextTargetTag"
        :style="{ left: `${contextMenuPos.left}px`, top: `${contextMenuPos.top}px` }"
        class="fixed z-[3000] min-w-[144px] rounded-lg border border-slate-200 bg-white py-1 text-xs shadow-lg dark:border-slate-700 dark:bg-slate-800"
        @click.stop
      >
        <button
          type="button"
          class="flex w-full items-center gap-2 px-3 py-1.5 text-left text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-700"
          @click="executeTagAction('refresh', contextTargetTag)"
        >
          <el-icon><RefreshRight /></el-icon>
          <span>刷新当前页</span>
        </button>
        <button
          type="button"
          :disabled="Boolean(contextTargetTag.affix)"
          class="flex w-full items-center gap-2 px-3 py-1.5 text-left text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-40 dark:text-slate-200 dark:hover:bg-slate-700"
          @click="executeTagAction('close', contextTargetTag)"
        >
          <el-icon><Close /></el-icon>
          <span>关闭当前</span>
        </button>
        <div class="my-1 border-t border-slate-100 dark:border-slate-700" />
        <button
          type="button"
          :disabled="!canCloseLeft(contextTargetTag)"
          class="flex w-full items-center gap-2 px-3 py-1.5 text-left text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-40 dark:text-slate-200 dark:hover:bg-slate-700"
          @click="executeTagAction('closeLeft', contextTargetTag)"
        >
          <el-icon><Back /></el-icon>
          <span>关闭左侧</span>
        </button>
        <button
          type="button"
          :disabled="!canCloseRight(contextTargetTag)"
          class="flex w-full items-center gap-2 px-3 py-1.5 text-left text-slate-700 hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-40 dark:text-slate-200 dark:hover:bg-slate-700"
          @click="executeTagAction('closeRight', contextTargetTag)"
        >
          <el-icon><Right /></el-icon>
          <span>关闭右侧</span>
        </button>
        <button
          type="button"
          class="flex w-full items-center gap-2 px-3 py-1.5 text-left text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-700"
          @click="executeTagAction('closeOthers', contextTargetTag)"
        >
          <el-icon><CircleClose /></el-icon>
          <span>关闭其他</span>
        </button>
        <button
          type="button"
          class="flex w-full items-center gap-2 px-3 py-1.5 text-left text-slate-700 hover:bg-slate-100 dark:text-slate-200 dark:hover:bg-slate-700"
          @click="executeTagAction('closeAll', contextTargetTag)"
        >
          <el-icon><FolderDelete /></el-icon>
          <span>关闭全部</span>
        </button>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.tags-scroll-container::-webkit-scrollbar {
  height: 4px;
}

.tags-scroll-container::-webkit-scrollbar-thumb {
  background-color: rgba(148, 163, 184, 0.35);
  border-radius: 9999px;
}

.tags-mask {
  pointer-events: none;
  position: absolute;
  top: 0;
  bottom: 0;
  width: 28px;
  z-index: 2;
}

.tags-mask-left {
  left: 0;
  background: linear-gradient(to right, #ffffff 15%, rgba(255, 255, 255, 0));
}

.tags-mask-right {
  right: 0;
  background: linear-gradient(to left, #ffffff 15%, rgba(255, 255, 255, 0));
}

:global(html.dark) .tags-mask-left {
  background: linear-gradient(to right, #0f172a 15%, rgba(15, 23, 42, 0));
}

:global(html.dark) .tags-mask-right {
  background: linear-gradient(to left, #0f172a 15%, rgba(15, 23, 42, 0));
}
</style>
