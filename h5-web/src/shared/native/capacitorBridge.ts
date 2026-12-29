import { Capacitor, type PluginListenerHandle } from '@capacitor/core';
import { App } from '@capacitor/app';
import { Haptics, ImpactStyle, NotificationType } from '@capacitor/haptics';
import { StatusBar, Style } from '@capacitor/status-bar';
import { showToast } from 'vant';
import type { Router } from 'vue-router';

const ROOT_TAB_PATHS = new Set(['/home', '/recharge', '/withdraw', '/profile', '/login']);
const EXIT_INTERVAL_MS = 2000;

let lastBackPressAt = 0;
let backListenerHandle: PluginListenerHandle | null = null;
let initialized = false;

/**
 * 初始化 Capacitor 原生桥接：
 * 1. 设置深色沉浸式状态栏
 * 2. 拦截 Android 物理返回键（子页回退，Tab 根页双击退出）
 * 纯 Web 浏览器环境下静默降级，不触发任何原生插件调用。
 */
export async function initNativeBridge(router: Router): Promise<void> {
  if (!Capacitor.isNativePlatform() || initialized) {
    return;
  }
  initialized = true;

  try {
    await StatusBar.setStyle({ style: Style.Dark });
    await StatusBar.setBackgroundColor({ color: '#08090c' });
  } catch {
    // 忽略部分 Android 设备或 WebView 不支持状态栏着色的情况
  }

  try {
    backListenerHandle = await App.addListener('backButton', ({ canGoBack }) => {
      const currentPath = router.currentRoute.value.path;
      if (!ROOT_TAB_PATHS.has(currentPath)) {
        if (canGoBack || window.history.length > 1) {
          router.back();
        } else {
          void router.replace('/home');
        }
        return;
      }

      const now = Date.now();
      if (now - lastBackPressAt < EXIT_INTERVAL_MS) {
        void App.exitApp();
      } else {
        lastBackPressAt = now;
        showToast('再按一次退出应用');
      }
    });
  } catch {
    // 忽略监听注册异常，保证应用主流程可用
  }
}

/**
 * 释放原生桥接监听器
 */
export function disposeNativeBridge(): void {
  if (backListenerHandle) {
    void backListenerHandle.remove();
    backListenerHandle = null;
  }
  initialized = false;
}

/**
 * 轻量点击触感反馈（仅原生 App 环境生效，Web 环境静默跳过）
 */
export async function hapticLight(): Promise<void> {
  if (!Capacitor.isNativePlatform()) return;
  try {
    await Haptics.impact({ style: ImpactStyle.Light });
  } catch {
    // 静默兜底
  }
}

/**
 * 成功操作触感反馈（如下注/充值/提现提交成功）
 */
export async function hapticSuccess(): Promise<void> {
  if (!Capacitor.isNativePlatform()) return;
  try {
    await Haptics.notification({ type: NotificationType.Success });
  } catch {
    // 静默兜底
  }
}
