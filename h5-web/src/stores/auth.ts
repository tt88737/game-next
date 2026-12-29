import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import { authApi } from '@/api/auth';
import type { LoginPayload, MemberProfile, RegisterPayload } from '@/api/types';
import { clearAccessToken, getAccessToken, setAccessToken } from '@/shared/storage/token';

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(getAccessToken());
  const profile = ref<MemberProfile | null>(null);
  /** 会话代次：登录/登出/切号递增，防止异步回写串号 */
  const sessionEpoch = ref<number>(0);

  const isAuthenticated = computed(() => Boolean(token.value));

  function applyToken(nextToken: string): void {
    token.value = nextToken;
    setAccessToken(nextToken);
    sessionEpoch.value += 1;
  }

  async function login(payload: LoginPayload): Promise<void> {
    const res = await authApi.login(payload);
    applyToken(res.token);
    await fetchProfile();
  }

  async function register(payload: RegisterPayload): Promise<void> {
    const res = await authApi.register(payload);
    applyToken(res.token);
    await fetchProfile();
  }

  async function fetchProfile(): Promise<MemberProfile | null> {
    if (!token.value) {
      profile.value = null;
      return null;
    }
    const epochSnapshot = sessionEpoch.value;
    const data = await authApi.getProfile();
    if (epochSnapshot !== sessionEpoch.value) {
      return null;
    }
    profile.value = data;
    return data;
  }

  function logout(): void {
    token.value = '';
    profile.value = null;
    sessionEpoch.value += 1;
    clearAccessToken();
  }

  return {
    token,
    profile,
    sessionEpoch,
    isAuthenticated,
    login,
    register,
    fetchProfile,
    logout,
  };
});
