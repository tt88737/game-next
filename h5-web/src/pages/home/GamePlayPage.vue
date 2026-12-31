<template>
  <div class="game-play-page">
    <header class="play-toolbar">
      <button type="button" class="toolbar-btn tap-press" :disabled="exiting" @click="handleExit">
        <van-icon name="arrow-left" />
        <span>{{ t('gamePlay.exitBtn') }}</span>
      </button>

      <div class="toolbar-title">
        <span class="game-title">{{ gameName }}</span>
        <span v-if="providerCode" class="provider-badge">{{ providerCode }}</span>
      </div>

      <div class="toolbar-actions">
        <button type="button" class="icon-btn tap-press" :title="t('gamePlay.reloadTitle')" @click="reloadFrame">
          <van-icon name="replay" />
        </button>
        <button
          v-if="launchUrl"
          type="button"
          class="icon-btn tap-press"
          :title="t('gamePlay.openExternalTitle')"
          @click="openExternal"
        >
          <van-icon name="share-o" />
        </button>
      </div>
    </header>

    <div class="play-stage">
      <div v-if="loading" class="stage-overlay">
        <van-loading size="28px" color="var(--gold-primary)" vertical>{{ t('gamePlay.loadingGame') }}</van-loading>
      </div>

      <div v-else-if="errorMsg || !launchUrl" class="stage-error">
        <van-icon name="warning-o" size="36" color="var(--status-warning)" />
        <p class="error-text">{{ errorMsg || t('gamePlay.missingUrl') }}</p>
        <div class="error-actions">
          <van-button v-if="gameCode" size="small" round type="primary" @click="fetchLaunchUrl">
            {{ t('gamePlay.reconnectBtn') }}
          </van-button>
          <van-button size="small" round plain type="primary" @click="handleExit">
            {{ t('gamePlay.backLobbyBtn') }}
          </van-button>
        </div>
      </div>

      <iframe
        v-else
        :key="frameKey"
        :src="launchUrl"
        class="game-iframe"
        allow="fullscreen; autoplay; clipboard-write"
        allowfullscreen
        referrerpolicy="no-referrer-when-downgrade"
        @load="onIframeLoad"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showToast } from 'vant';
import { financeApi } from '@/api/finance';
import { gameApi } from '@/api/game';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';
import { openExternalUrl } from '@/utils/externalUrl';
import { ApiError } from '@/utils/http';

const { t } = useI18n();
const route = useRoute();
const router = useRouter();

const gameCode = ref(typeof route.query.gameCode === 'string' ? route.query.gameCode.trim() : '');
const gameName = ref(
  typeof route.query.gameName === 'string' && route.query.gameName.trim()
    ? route.query.gameName.trim()
    : '三方游戏大厅',
);
const providerCode = ref(
  typeof route.query.providerCode === 'string' ? route.query.providerCode.trim() : '',
);
const launchUrl = ref(
  typeof route.query.launchUrl === 'string' ? route.query.launchUrl.trim() : '',
);

const loading = ref(false);
const exiting = ref(false);
const errorMsg = ref('');
const frameKey = ref(0);

async function fetchLaunchUrl(): Promise<void> {
  if (!gameCode.value) {
    errorMsg.value = '缺少游戏编码参数，无法启动游戏';
    return;
  }
  loading.value = true;
  errorMsg.value = '';
  try {
    const res = await gameApi.launchThirdGame({
      gameCode: gameCode.value,
      mode: 'REAL',
      device: 'H5',
      returnUrl: `${window.location.origin}/home`,
    });
    if (!res?.launchUrl) {
      errorMsg.value = '游戏启动地址为空，请稍后重试';
      return;
    }
    launchUrl.value = res.launchUrl;
    if (res.gameName) gameName.value = res.gameName;
    if (res.providerCode) providerCode.value = res.providerCode;
    frameKey.value += 1;
  } catch (error) {
    errorMsg.value = error instanceof ApiError ? error.message : '启动游戏失败，请稍后重试';
  } finally {
    loading.value = false;
  }
}

function onIframeLoad(): void {
  loading.value = false;
}

function reloadFrame(): void {
  void hapticLight();
  if (!launchUrl.value) {
    void fetchLaunchUrl();
    return;
  }
  loading.value = true;
  frameKey.value += 1;
}

async function openExternal(): Promise<void> {
  if (!launchUrl.value) return;
  void hapticLight();
  await openExternalUrl(launchUrl.value);
  showToast('已尝试在外部窗口打开');
}

async function handleExit(): Promise<void> {
  if (exiting.value) return;
  exiting.value = true;
  void hapticLight();
  try {
    // 退出游戏时主动刷新钱包余额，触发或同步最新可用余额
    await financeApi.getWallet();
  } catch {
    // 忽略网络异常，确保用户可以顺利返回大厅
  } finally {
    exiting.value = false;
  }
  if (window.history.length > 1) {
    router.back();
  } else {
    void router.replace('/home');
  }
}

onMounted(() => {
  if (launchUrl.value) {
    loading.value = true;
    // 兜底：部分三方站点 iframe onload 可能受跨域策略影响，超时自动隐藏遮罩
    window.setTimeout(() => {
      loading.value = false;
    }, 3500);
  } else if (gameCode.value) {
    void fetchLaunchUrl();
  } else {
    errorMsg.value = '缺少游戏启动参数';
  }
});
</script>

<style scoped>
.game-play-page {
  position: fixed;
  inset: 0;
  display: flex;
  flex-direction: column;
  background: var(--bg-canvas);
  padding-top: env(safe-area-inset-top, 0px);
  padding-bottom: env(safe-area-inset-bottom, 0px);
  z-index: 20;
}

.play-toolbar {
  height: 46px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 0 10px;
  background: var(--header-bg);
  border-bottom: 1px solid var(--border-gold);
}

.toolbar-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: var(--surface-accent-soft);
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  flex-shrink: 0;
}

.toolbar-title {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-width: 0;
  flex: 1;
}

.game-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.provider-badge {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--surface-accent-soft);
  color: var(--gold-primary);
  border: 1px solid var(--border-gold);
  flex-shrink: 0;
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.icon-btn {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  border: 1px solid var(--border-subtle);
  background: var(--surface-tint);
  color: var(--text-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.play-stage {
  position: relative;
  flex: 1;
  width: 100%;
  overflow: hidden;
  background: var(--bg-canvas);
}

.game-iframe {
  width: 100%;
  height: 100%;
  border: none;
  display: block;
  background: var(--bg-canvas);
}

.stage-overlay,
.stage-error {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  padding: 24px;
  background: var(--bg-shell);
  z-index: 2;
}

.error-text {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
  text-align: center;
}

.error-actions {
  display: flex;
  gap: 10px;
}
</style>
