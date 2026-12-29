import { Capacitor } from '@capacitor/core';
import { Browser } from '@capacitor/browser';

function openWithWebFallback(url: string): boolean {
  if (typeof window === 'undefined') return false;
  try {
    const opened = window.open(url, '_blank', 'noopener,noreferrer');
    if (opened) {
      return true;
    }
  } catch {
    // 忽略 window.open 异常，继续尝试 <a> 标签降级
  }

  if (typeof document === 'undefined' || !document.body) {
    return false;
  }

  try {
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.target = '_blank';
    anchor.rel = 'noopener noreferrer';
    document.body.appendChild(anchor);
    anchor.click();
    document.body.removeChild(anchor);
    return true;
  } catch {
    return false;
  }
}

/**
 * 统一打开外部链接：
 * - 原生 Capacitor 环境且为 http(s) 协议时优先调用 @capacitor/browser（Chrome Custom Tabs / SFSafariViewController）
 * - Web 环境或非 http(s) 协议（如 tg://、mailto:、tel:）自动降级为 window.open / <a> 跳转
 */
export async function openExternalUrl(url: string): Promise<boolean> {
  const target = url.trim();
  if (!target) return false;

  if (Capacitor.isNativePlatform() && /^https?:\/\//i.test(target)) {
    try {
      await Browser.open({ url: target });
      return true;
    } catch {
      // 原生浏览器插件不可用时回退 Web 方式
    }
  }

  return openWithWebFallback(target);
}
