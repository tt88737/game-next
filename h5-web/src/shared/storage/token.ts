const TOKEN_STORAGE_KEY = 'gn_h5_access_token';

/**
 * 唯一 Token 存储模块（遵守红线 #8：严禁业务页面直接读写 localStorage 凭据）
 */
export function getAccessToken(): string {
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY) ?? '';
  } catch {
    return '';
  }
}

export function setAccessToken(token: string): void {
  try {
    window.localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } catch {
    // 忽略无痕模式等存储受限场景
  }
}

export function clearAccessToken(): void {
  try {
    window.localStorage.removeItem(TOKEN_STORAGE_KEY);
  } catch {
    // 忽略存储受限场景
  }
}
