import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { RouteLocationNormalizedLoaded } from 'vue-router'

export interface TagViewItem {
  path: string
  name?: string
  title: string
  affix?: boolean
}

const TAGS_STORAGE_KEY = 'gn_admin_tags_view'
const MAX_VISITED_VIEWS = 12

const DEFAULT_AFFIX_VIEW: TagViewItem = {
  path: '/dashboard',
  name: 'Dashboard',
  title: '工作台',
  affix: true
}

function normalizeVisitedViews(items: TagViewItem[]): TagViewItem[] {
  const deduped: TagViewItem[] = []
  const seen = new Set<string>()

  for (const item of items) {
    if (!item || typeof item.path !== 'string' || !item.path.startsWith('/') || item.path === '/login') {
      continue
    }
    if (seen.has(item.path)) continue
    seen.add(item.path)

    if (item.path === DEFAULT_AFFIX_VIEW.path) {
      deduped.push({
        ...DEFAULT_AFFIX_VIEW,
        name: item.name || DEFAULT_AFFIX_VIEW.name
      })
    } else {
      deduped.push({
        path: item.path,
        name: item.name,
        title: item.title || '未命名页面',
        affix: Boolean(item.affix)
      })
    }
  }

  if (!seen.has(DEFAULT_AFFIX_VIEW.path)) {
    deduped.unshift({ ...DEFAULT_AFFIX_VIEW })
  } else {
    const idx = deduped.findIndex((v) => v.path === DEFAULT_AFFIX_VIEW.path)
    if (idx > 0) {
      const [affixItem] = deduped.splice(idx, 1)
      deduped.unshift(affixItem)
    }
  }

  while (deduped.length > MAX_VISITED_VIEWS) {
    const dropIdx = deduped.findIndex((v) => !v.affix)
    if (dropIdx === -1) break
    deduped.splice(dropIdx, 1)
  }

  return deduped
}

function loadStoredViews(): TagViewItem[] {
  try {
    const raw = localStorage.getItem(TAGS_STORAGE_KEY)
    if (!raw) return [{ ...DEFAULT_AFFIX_VIEW }]
    const parsed = JSON.parse(raw) as unknown
    if (!Array.isArray(parsed)) return [{ ...DEFAULT_AFFIX_VIEW }]
    return normalizeVisitedViews(parsed as TagViewItem[])
  } catch {
    return [{ ...DEFAULT_AFFIX_VIEW }]
  }
}

function persistViews(views: TagViewItem[]): void {
  try {
    localStorage.setItem(TAGS_STORAGE_KEY, JSON.stringify(views))
  } catch {
    // 忽略本地存储异常
  }
}

export const useTagsViewStore = defineStore('admin-tags-view', () => {
  const visitedViews = ref<TagViewItem[]>(loadStoredViews())

  function save(): void {
    persistViews(visitedViews.value)
  }

  function addView(route: Pick<RouteLocationNormalizedLoaded, 'path' | 'name' | 'meta'>): void {
    const path = route.path
    if (!path || path === '/login' || route.meta?.public) {
      return
    }

    const title =
      path === DEFAULT_AFFIX_VIEW.path
        ? DEFAULT_AFFIX_VIEW.title
        : ((route.meta?.title as string) || '未命名页面')
    const name = typeof route.name === 'string' ? route.name : undefined
    const existing = visitedViews.value.find((v) => v.path === path)

    if (existing) {
      existing.title = title
      if (name) existing.name = name
      if (path === DEFAULT_AFFIX_VIEW.path) {
        existing.affix = true
      }
      save()
      return
    }

    visitedViews.value.push({
      path,
      name,
      title,
      affix: path === DEFAULT_AFFIX_VIEW.path
    })
    while (visitedViews.value.length > MAX_VISITED_VIEWS) {
      const dropIdx = visitedViews.value.findIndex((v) => !v.affix)
      if (dropIdx === -1) break
      visitedViews.value.splice(dropIdx, 1)
    }
    save()
  }

  function delView(path: string): TagViewItem[] {
    const target = visitedViews.value.find((v) => v.path === path)
    if (target?.affix) {
      return visitedViews.value
    }
    visitedViews.value = visitedViews.value.filter((v) => v.path !== path)
    save()
    return visitedViews.value
  }

  function delLeftViews(path: string): void {
    const targetIdx = visitedViews.value.findIndex((v) => v.path === path)
    if (targetIdx <= 0) return
    visitedViews.value = visitedViews.value.filter(
      (v, idx) => idx >= targetIdx || Boolean(v.affix)
    )
    save()
  }

  function delRightViews(path: string): void {
    const targetIdx = visitedViews.value.findIndex((v) => v.path === path)
    if (targetIdx === -1) return
    visitedViews.value = visitedViews.value.filter(
      (v, idx) => idx <= targetIdx || Boolean(v.affix)
    )
    save()
  }

  function delOthersViews(path: string): void {
    visitedViews.value = visitedViews.value.filter(
      (v) => v.path === path || Boolean(v.affix)
    )
    save()
  }

  function delAllViews(): TagViewItem[] {
    visitedViews.value = visitedViews.value.filter((v) => Boolean(v.affix))
    if (visitedViews.value.length === 0) {
      visitedViews.value = [{ ...DEFAULT_AFFIX_VIEW }]
    }
    save()
    return visitedViews.value
  }

  return {
    visitedViews,
    addView,
    delView,
    delLeftViews,
    delRightViews,
    delOthersViews,
    delAllViews
  }
})
