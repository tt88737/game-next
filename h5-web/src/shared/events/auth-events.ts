type UnauthorizedListener = () => void;

const listeners = new Set<UnauthorizedListener>();

/**
 * 订阅未登录/会话失效（401）事件，避免网络层反向依赖上层路由或 Store
 */
export function onUnauthorized(listener: UnauthorizedListener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/**
 * 派发 401 会话失效通知
 */
export function emitUnauthorized(): void {
  listeners.forEach((listener) => {
    try {
      listener();
    } catch {
      // 忽略单订阅者异常，防止阻断通知链
    }
  });
}
