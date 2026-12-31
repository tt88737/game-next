import { Capacitor } from '@capacitor/core';

export type ClientMode = 'capacitor-android' | 'capacitor-ios' | 'pwa-standalone' | 'browser';

/**
 * 探测当前客户端运行模式（用于安装见面礼 X-Client-Mode 请求头）
 * - 原生壳环境：capacitor-android / capacitor-ios
 * - PWA 独立桌面模式：pwa-standalone
 * - 普通浏览器：browser
 */
export function detectClientMode(): ClientMode {
  try {
    if (typeof Capacitor !== 'undefined' && typeof Capacitor.isNativePlatform === 'function') {
      if (Capacitor.isNativePlatform()) {
        const platform = typeof Capacitor.getPlatform === 'function' ? Capacitor.getPlatform() : '';
        if (platform === 'android') return 'capacitor-android';
        if (platform === 'ios') return 'capacitor-ios';
      }
    }
  } catch {
    // 忽略 Capacitor 探测异常，继续回退判断 PWA / 浏览器
  }

  if (typeof window !== 'undefined') {
    try {
      if (typeof window.matchMedia === 'function') {
        const isStandalone = window.matchMedia('(display-mode: standalone)').matches;
        const isFullscreen = window.matchMedia('(display-mode: fullscreen)').matches;
        if (isStandalone || isFullscreen) {
          return 'pwa-standalone';
        }
      }
      const nav = window.navigator as Navigator & { standalone?: boolean };
      if (nav && nav.standalone === true) {
        return 'pwa-standalone';
      }
    } catch {
      // 忽略 matchMedia 异常
    }
  }

  return 'browser';
}
