import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { fetchPendingCounts } from '@/api/report'
import type { PendingCountsVO } from '@/types/api'
import { getAccessToken } from '@/utils/token'

const SOUND_STORAGE_KEY = 'gn_admin_todo_sound_enabled'

function readSoundPreference(): boolean {
  try {
    return window.localStorage.getItem(SOUND_STORAGE_KEY) === '1'
  } catch {
    return false
  }
}

function writeSoundPreference(enabled: boolean): void {
  try {
    window.localStorage.setItem(SOUND_STORAGE_KEY, enabled ? '1' : '0')
  } catch {
    // 忽略隐私模式下 localStorage 异常
  }
}

function clampPollIntervalSeconds(raw?: number): number {
  const num = Number(raw)
  if (!Number.isFinite(num) || num <= 0) return 30
  return Math.min(300, Math.max(10, Math.round(num)))
}

let audioCtx: AudioContext | null = null

function playGentleDoubleChime(): void {
  try {
    const AudioContextCtor =
      window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
    if (!AudioContextCtor) return
    if (!audioCtx) {
      audioCtx = new AudioContextCtor()
    }
    if (audioCtx.state === 'suspended') {
      void audioCtx.resume()
    }
    const now = audioCtx.currentTime
    const notes = [
      { freq: 659.25, start: 0, dur: 0.14 },
      { freq: 880, start: 0.16, dur: 0.2 }
    ]
    for (const note of notes) {
      const osc = audioCtx.createOscillator()
      const gain = audioCtx.createGain()
      osc.type = 'sine'
      osc.frequency.setValueAtTime(note.freq, now + note.start)
      gain.gain.setValueAtTime(0.0001, now + note.start)
      gain.gain.exponentialRampToValueAtTime(0.08, now + note.start + 0.02)
      gain.gain.exponentialRampToValueAtTime(0.0001, now + note.start + note.dur)
      osc.connect(gain)
      gain.connect(audioCtx.destination)
      osc.start(now + note.start)
      osc.stop(now + note.start + note.dur + 0.02)
    }
  } catch {
    // 浏览器未授权自动播放音频时静默忽略
  }
}

export const usePendingTodosStore = defineStore('admin-pending-todos', () => {
  const counts = ref<PendingCountsVO>({
    pendingRechargeCount: 0,
    pendingWithdrawCount: 0,
    pendingReplenishCount: 0,
    pendingWorkOrderCount: 0,
    circuitOpenChannelCount: 0,
    totalPendingCount: 0,
    pollIntervalSeconds: 30
  })

  const soundEnabled = ref<boolean>(readSoundPreference())
  const pollingActive = ref(false)
  const loading = ref(false)
  const isFirstFetch = ref(true)
  const pollIntervalSeconds = ref(30)

  let timerId: number | null = null
  let visibilityBound = false

  const totalBadgeCount = computed(
    () =>
      Number(counts.value.pendingRechargeCount || 0) +
      Number(counts.value.pendingWithdrawCount || 0) +
      Number(counts.value.pendingReplenishCount || 0) +
      Number(counts.value.pendingWorkOrderCount || 0) +
      Number(counts.value.circuitOpenChannelCount || 0)
  )

  function clearTimer(): void {
    if (timerId !== null) {
      window.clearInterval(timerId)
      timerId = null
    }
  }

  function scheduleTimer(): void {
    clearTimer()
    if (!pollingActive.value || document.hidden) return
    timerId = window.setInterval(() => {
      if (!document.hidden && getAccessToken()) {
        void refreshOnce()
      }
    }, pollIntervalSeconds.value * 1000)
  }

  async function refreshOnce(): Promise<void> {
    if (!getAccessToken()) return
    if (loading.value) return
    loading.value = true
    try {
      const next = await fetchPendingCounts()
      const prev = counts.value
      const normalized: PendingCountsVO = {
        pendingRechargeCount: Number(next?.pendingRechargeCount ?? 0),
        pendingWithdrawCount: Number(next?.pendingWithdrawCount ?? 0),
        pendingReplenishCount: Number(next?.pendingReplenishCount ?? 0),
        pendingWorkOrderCount: Number(next?.pendingWorkOrderCount ?? 0),
        circuitOpenChannelCount: Number(next?.circuitOpenChannelCount ?? 0),
        totalPendingCount: Number(next?.totalPendingCount ?? 0),
        pollIntervalSeconds: next?.pollIntervalSeconds,
        serverTime: next?.serverTime
      }

      const anyDeltaPositive =
        normalized.pendingRechargeCount > prev.pendingRechargeCount ||
        normalized.pendingWithdrawCount > prev.pendingWithdrawCount ||
        normalized.pendingReplenishCount > prev.pendingReplenishCount ||
        normalized.pendingWorkOrderCount > prev.pendingWorkOrderCount ||
        normalized.circuitOpenChannelCount > prev.circuitOpenChannelCount

      if (soundEnabled.value && !isFirstFetch.value && anyDeltaPositive) {
        playGentleDoubleChime()
      }

      counts.value = normalized
      isFirstFetch.value = false

      const nextInterval = clampPollIntervalSeconds(next?.pollIntervalSeconds)
      if (nextInterval !== pollIntervalSeconds.value) {
        pollIntervalSeconds.value = nextInterval
        scheduleTimer()
      }
    } catch {
      // 轮询接口静默降级，不打扰当前操作
    } finally {
      loading.value = false
    }
  }

  function handleVisibilityChange(): void {
    if (!pollingActive.value) return
    if (document.hidden) {
      clearTimer()
    } else {
      void refreshOnce()
      scheduleTimer()
    }
  }

  function startPolling(): void {
    if (!getAccessToken()) return
    pollingActive.value = true
    if (!visibilityBound) {
      document.addEventListener('visibilitychange', handleVisibilityChange)
      visibilityBound = true
    }
    void refreshOnce()
    scheduleTimer()
  }

  function stopPolling(resetData = true): void {
    pollingActive.value = false
    clearTimer()
    if (visibilityBound) {
      document.removeEventListener('visibilitychange', handleVisibilityChange)
      visibilityBound = false
    }
    if (resetData) {
      isFirstFetch.value = true
      counts.value = {
        pendingRechargeCount: 0,
        pendingWithdrawCount: 0,
        pendingReplenishCount: 0,
        pendingWorkOrderCount: 0,
        circuitOpenChannelCount: 0,
        totalPendingCount: 0,
        pollIntervalSeconds: 30
      }
    }
  }

  function toggleSound(): void {
    soundEnabled.value = !soundEnabled.value
    writeSoundPreference(soundEnabled.value)
    if (soundEnabled.value) {
      playGentleDoubleChime()
    }
  }

  function getBadgeCountForPath(path?: string): number {
    if (!path) return 0
    const normalized = path.replace(/\/+$/, '')
    if (normalized === '/finance/recharge') return Number(counts.value.pendingRechargeCount || 0)
    if (normalized === '/finance/withdraw') return Number(counts.value.pendingWithdrawCount || 0)
    if (normalized === '/finance/channels') return Number(counts.value.circuitOpenChannelCount || 0)
    if (normalized === '/ops/replenishment') return Number(counts.value.pendingReplenishCount || 0)
    if (normalized === '/ops/work-orders') return Number(counts.value.pendingWorkOrderCount || 0)
    return 0
  }

  function isAlertPath(path?: string): boolean {
    if (!path) return false
    return path.replace(/\/+$/, '') === '/finance/channels'
  }

  function getSubMenuBadgeCount(children?: Array<{ path?: string }>): number {
    if (!Array.isArray(children) || children.length === 0) return 0
    return children.reduce((sum, child) => sum + getBadgeCountForPath(child.path), 0)
  }

  return {
    counts,
    soundEnabled,
    loading,
    pollIntervalSeconds,
    totalBadgeCount,
    startPolling,
    stopPolling,
    refreshOnce,
    toggleSound,
    getBadgeCountForPath,
    getSubMenuBadgeCount,
    isAlertPath
  }
})
