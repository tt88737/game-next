<template>
  <van-popup
    :show="show"
    round
    position="bottom"
    class="cs-popup"
    @update:show="emit('update:show', $event)"
  >
    <div class="cs-sheet">
      <div class="cs-sheet__head">
        <div>
          <div class="cs-sheet__title">{{ t('profile.servicePopupTitle') }}</div>
          <div class="cs-sheet__sub">{{ t('profile.servicePopupSub') }}</div>
        </div>
        <button type="button" class="cs-close-btn" @click="emit('update:show', false)">
          <van-icon name="cross" />
        </button>
      </div>

      <div v-if="loading" class="cs-loading">
        <van-loading size="24px" color="#d4af37">{{ t('common.loading') }}</van-loading>
      </div>

      <div v-else-if="displayList.length === 0" class="cs-empty">
        <van-icon name="service-o" class="cs-empty__icon" />
        <div class="cs-empty__text">{{ t('profile.serviceEmpty') }}</div>
        <van-button
          round
          size="small"
          type="primary"
          @click="goWorkOrders"
        >
          {{ t('profile.workOrdersTitle') }}
        </van-button>
      </div>

      <div v-else class="cs-list">
        <div
          v-for="item in displayList"
          :key="item.id"
          class="cs-item tap-press"
          @click="handleOpenService(item)"
        >
          <div class="cs-item__main">
            <div class="cs-item__tags">
              <span class="cs-tag cs-tag--group">{{ item.groupName || t('profile.defaultServiceGroup') }}</span>
              <span class="cs-tag cs-tag--channel">{{ item.channelType || 'ONLINE' }}</span>
            </div>
            <div class="cs-item__name">{{ item.serviceName }}</div>
            <div class="cs-item__url">{{ item.contactUrl }}</div>
          </div>
          <div class="cs-item__actions">
            <van-button
              size="mini"
              round
              plain
              type="warning"
              @click.stop="handleCopyUrl(item.contactUrl)"
            >
              {{ t('profile.serviceCopyBtn') }}
            </van-button>
            <van-button
              size="mini"
              round
              type="primary"
              @click.stop="handleOpenService(item)"
            >
              {{ t('profile.serviceOpenBtn') }}
            </van-button>
          </div>
        </div>
      </div>
    </div>
  </van-popup>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { opsApi } from '@/api/ops';
import type { CustomerServiceItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';
import { openExternalUrl } from '@/utils/externalUrl';

const props = defineProps<{
  show: boolean;
  fallbackUrl?: string;
}>();

const emit = defineEmits<{
  'update:show': [value: boolean];
}>();

const router = useRouter();
const { t } = useI18n();

const loading = ref(false);
const services = ref<CustomerServiceItem[]>([]);

const displayList = computed<CustomerServiceItem[]>(() => {
  if (services.value.length > 0) {
    return services.value;
  }
  const fallback = props.fallbackUrl?.trim();
  if (fallback) {
    return [
      {
        id: 'fallback-default',
        groupName: t('profile.defaultServiceGroup'),
        serviceName: t('profile.serviceTitle'),
        channelType: 'ONLINE',
        contactUrl: fallback,
      },
    ];
  }
  return [];
});

async function loadCustomerServices(): Promise<void> {
  loading.value = true;
  try {
    const list = await opsApi.getCustomerServices();
    services.value = Array.isArray(list) ? list : [];
  } catch {
    services.value = [];
  } finally {
    loading.value = false;
  }
}

watch(
  () => props.show,
  (visible) => {
    if (visible) {
      void loadCustomerServices();
    }
  },
);

async function copyText(text: string): Promise<boolean> {
  if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // 降级 execCommand
    }
  }
  try {
    const textarea = document.createElement('textarea');
    textarea.value = text;
    textarea.style.position = 'fixed';
    textarea.style.opacity = '0';
    document.body.appendChild(textarea);
    textarea.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(textarea);
    return ok;
  } catch {
    return false;
  }
}

async function handleCopyUrl(contactUrl: string): Promise<void> {
  void hapticLight();
  const target = contactUrl?.trim();
  if (!target) {
    showToast(t('common.copyFail'));
    return;
  }
  const ok = await copyText(target);
  if (ok) {
    showSuccessToast(t('common.copySuccess'));
  } else {
    showToast(t('common.copyFail'));
  }
}

async function handleOpenService(item: CustomerServiceItem): Promise<void> {
  void hapticLight();
  const url = item.contactUrl?.trim();
  if (!url) {
    showToast(t('profile.notConfigured'));
    return;
  }
  if (url.startsWith('/')) {
    emit('update:show', false);
    void router.push(url);
    return;
  }
  if (/^(https?:\/\/|tg:\/\/|mailto:|tel:)/i.test(url)) {
    const opened = await openExternalUrl(url);
    if (!opened) {
      // WebView 或受限环境阻止新窗口打开时，降级为复制链接并提示
      void handleCopyUrl(url);
    }
    return;
  }
  // 非 URL 的账号文本（如微信号/Telegram 用户名）自动复制
  void handleCopyUrl(url);
}

function goWorkOrders(): void {
  void hapticLight();
  emit('update:show', false);
  void router.push('/work-orders');
}
</script>

<style scoped>
.cs-sheet {
  padding: 18px 16px 24px;
  background: var(--bg-card, #151821);
  color: var(--text-primary, #f5f5f5);
  max-height: 75vh;
  overflow-y: auto;
}

.cs-sheet__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.cs-sheet__title {
  font-size: 16px;
  font-weight: 700;
  color: #f4dc8f;
}

.cs-sheet__sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, #9aa0ae);
}

.cs-close-btn {
  width: 28px;
  height: 28px;
  border: 1px solid rgba(212, 175, 55, 0.25);
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.04);
  color: var(--text-secondary, #9aa0ae);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
}

.cs-loading {
  padding: 32px 0;
  text-align: center;
}

.cs-empty {
  padding: 28px 12px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.cs-empty__icon {
  font-size: 32px;
  color: #d4af37;
}

.cs-empty__text {
  font-size: 13px;
  color: var(--text-secondary, #9aa0ae);
}

.cs-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cs-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid rgba(212, 175, 55, 0.22);
}

.cs-item__main {
  min-width: 0;
  flex: 1;
}

.cs-item__tags {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
  flex-wrap: wrap;
}

.cs-tag {
  display: inline-block;
  padding: 2px 7px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
}

.cs-tag--group {
  background: rgba(212, 175, 55, 0.16);
  color: #f4dc8f;
  border: 1px solid rgba(212, 175, 55, 0.35);
}

.cs-tag--channel {
  background: rgba(74, 222, 128, 0.14);
  color: #86efac;
  border: 1px solid rgba(74, 222, 128, 0.3);
}

.cs-item__name {
  font-size: 14px;
  font-weight: 600;
  color: #f5f5f5;
  margin-bottom: 3px;
}

.cs-item__url {
  font-size: 11px;
  color: var(--text-secondary, #9aa0ae);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cs-item__actions {
  display: flex;
  flex-direction: column;
  gap: 6px;
  flex-shrink: 0;
}
</style>
