import { Capacitor } from '@capacitor/core';
import { showSuccessToast, showToast } from 'vant';
import { computed, ref } from 'vue';

interface BeforeInstallPromptEvent extends Event {
  readonly platforms: string[];
  readonly userChoice: Promise<{ outcome: 'accepted' | 'dismissed'; platform: string }>;
  prompt: () => Promise<void>;
}

const DISMISS_STORAGE_KEY = 'gn_pwa_banner_dismissed_at';
const DISMISS_TTL_MS = 7 * 24 * 60 * 60 * 1000;

const isNativeApp = ref(false);
const isInstalled = ref(false);
const isIos = ref(false);
const isSafari = ref(false);
const deferredPrompt = ref<BeforeInstallPromptEvent | null>(null);
const installGuideVisible = ref(false);
const dismissedBanner = ref(false);

let initialized = false;

function detectStandalone(): boolean {
  if (typeof window === 'undefined') return false;
  const mediaMatch =
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(display-mode: standalone)').matches;
  const iosStandalone = Boolean((window.navigator as { standalone?: boolean }).standalone);
  return mediaMatch || iosStandalone;
}

function loadBannerDismissed(): boolean {
  try {
    const raw = window.localStorage.getItem(DISMISS_STORAGE_KEY);
    if (!raw) return false;
    const ts = Number(raw);
    if (!Number.isFinite(ts) || ts <= 0) return false;
    return Date.now() - ts < DISMISS_TTL_MS;
  } catch {
    return false;
  }
}

export function initPwa(): void {
  if (initialized || typeof window === 'undefined') return;
  initialized = true;

  isNativeApp.value = Capacitor.isNativePlatform();
  if (isNativeApp.value) {
    // 原生 Capacitor APK 内不注册 Service Worker，避免干扰 WebView 资源缓存
    return;
  }

  const ua = window.navigator.userAgent || '';
  isIos.value = /iPad|iPhone|iPod/i.test(ua);
  isSafari.value = isIos.value && /Safari/i.test(ua) && !/CriOS|FxiOS|EdgiOS/i.test(ua);
  isInstalled.value = detectStandalone();
  dismissedBanner.value = loadBannerDismissed();

  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    deferredPrompt.value = event as BeforeInstallPromptEvent;
    isInstalled.value = false;
  });

  window.addEventListener('appinstalled', () => {
    deferredPrompt.value = null;
    isInstalled.value = true;
    installGuideVisible.value = false;
    showSuccessToast('已成功添加到主屏幕');
  });

  if (typeof window.matchMedia === 'function') {
    const mql = window.matchMedia('(display-mode: standalone)');
    const onChange = (e: MediaQueryListEvent) => {
      isInstalled.value = e.matches;
    };
    if (typeof mql.addEventListener === 'function') {
      mql.addEventListener('change', onChange);
    }
  }

  if ('serviceWorker' in window.navigator) {
    const registerSw = () => {
      window.navigator.serviceWorker
        .register('/sw.js', { scope: '/' })
        .then((reg) => {
          reg.addEventListener('updatefound', () => {
            const installing = reg.installing;
            if (!installing) return;
            installing.addEventListener('statechange', () => {
              if (installing.state === 'installed' && window.navigator.serviceWorker.controller) {
                installing.postMessage({ type: 'SKIP_WAITING' });
              }
            });
          });
        })
        .catch(() => {
          // 静默兜底，避免非 HTTPS 内网 IP 调试报错干扰主流程
        });
    };
    if (document.readyState === 'complete') {
      registerSw();
    } else {
      window.addEventListener('load', registerSw, { once: true });
    }
  }
}

export async function triggerPwaInstall(): Promise<void> {
  if (isNativeApp.value) return;
  if (isInstalled.value) {
    showToast('已在桌面 App 模式运行');
    return;
  }

  const promptEvent = deferredPrompt.value;
  if (promptEvent) {
    try {
      await promptEvent.prompt();
      const choice = await promptEvent.userChoice;
      if (choice.outcome === 'accepted') {
        deferredPrompt.value = null;
        isInstalled.value = true;
        showSuccessToast('正在添加至主屏幕...');
        return;
      }
      showToast('已取消安装，您随时可在「我的」中重新安装');
      return;
    } catch {
      // 回退到图文安装引导弹窗
    }
  }

  installGuideVisible.value = true;
}

export function dismissInstallBanner(): void {
  dismissedBanner.value = true;
  try {
    window.localStorage.setItem(DISMISS_STORAGE_KEY, String(Date.now()));
  } catch {
    // 忽略存储异常
  }
}

export function usePwaInstall() {
  const canNativePrompt = computed(() => Boolean(deferredPrompt.value));
  const shouldShowInstallEntry = computed(() => !isNativeApp.value && !isInstalled.value);
  const shouldShowHomeBanner = computed(
    () => shouldShowInstallEntry.value && !dismissedBanner.value,
  );

  return {
    isNativeApp,
    isInstalled,
    isIos,
    isSafari,
    canNativePrompt,
    shouldShowInstallEntry,
    shouldShowHomeBanner,
    installGuideVisible,
    dismissedBanner,
    initPwa,
    triggerPwaInstall,
    dismissInstallBanner,
  };
}
