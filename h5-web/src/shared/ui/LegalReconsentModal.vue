<template>
  <div>
    <van-popup
      v-model:show="visible"
      position="bottom"
      round
      :close-on-click-overlay="false"
      :closeable="false"
      class="reconsent-popup"
    >
      <div class="reconsent-box">
        <div class="reconsent-head">
          <van-icon name="shield-o" class="reconsent-icon" />
          <div>
            <div class="reconsent-title gold-text">{{ t('compliance.reconsentTitle') }}</div>
            <div class="reconsent-desc">{{ t('compliance.reconsentDesc') }}</div>
          </div>
        </div>

        <div class="reconsent-list">
          <div
            v-for="item in pendingDocs"
            :key="`${item.docType}-${item.version}`"
            class="reconsent-item"
          >
            <div class="reconsent-item__info">
              <div class="reconsent-item__title">{{ item.title || getDocLabel(item.docType) }}</div>
              <div class="reconsent-item__meta mono-num">v{{ item.version }}</div>
            </div>
            <van-button
              size="small"
              plain
              round
              type="primary"
              class="tap-press"
              @click="openDoc(item)"
            >
              {{ t('compliance.viewDoc') }}
            </van-button>
          </div>
        </div>

        <div class="reconsent-check">
          <van-checkbox v-model="agreed" icon-size="18px">
            <span class="reconsent-check__text">{{ t('compliance.reconsentAgreeLabel') }}</span>
          </van-checkbox>
        </div>

        <van-button
          round
          block
          type="primary"
          :loading="submitting"
          :disabled="submitting || !agreed"
          @click="handleConfirm"
        >
          {{ t('compliance.reconsentSubmitBtn') }}
        </van-button>
      </div>
    </van-popup>

    <legal-doc-popup
      v-model:show="docPopupVisible"
      :doc-type="selectedDoc?.docType ?? 'TERMS'"
      :doc="selectedDoc"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { complianceApi } from '@/api/compliance';
import type { LegalDocItem, LegalDocType } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import LegalDocPopup from '@/shared/ui/LegalDocPopup.vue';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const route = useRoute();
const authStore = useAuthStore();
const { locale, t } = useI18n();

const visible = ref(false);
const pendingDocs = ref<LegalDocItem[]>([]);
const agreed = ref(false);
const submitting = ref(false);
const docPopupVisible = ref(false);
const selectedDoc = ref<LegalDocItem | null>(null);

let lastCheckedToken = '';
let checking = false;

function getDocLabel(docType: LegalDocType): string {
  if (docType === 'TERMS') return t('compliance.docTerms');
  if (docType === 'PRIVACY') return t('compliance.docPrivacy');
  if (docType === 'RESPONSIBLE_GAMING') return t('compliance.docResponsibleGaming');
  return t('compliance.docCookie');
}

function openDoc(doc: LegalDocItem): void {
  selectedDoc.value = doc;
  docPopupVisible.value = true;
}

async function checkPendingReconsent(): Promise<void> {
  const token = authStore.token;
  if (!token || route.path === '/login') {
    if (!token) {
      lastCheckedToken = '';
      pendingDocs.value = [];
      visible.value = false;
      agreed.value = false;
    }
    return;
  }

  if (checking || lastCheckedToken === token) return;
  checking = true;
  const epoch = authStore.sessionEpoch;
  try {
    const list = await complianceApi.getPendingReconsent(locale.value);
    if (epoch !== authStore.sessionEpoch) return;
    lastCheckedToken = token;
    pendingDocs.value = list;
    agreed.value = false;
    visible.value = list.length > 0;
  } catch {
    // 静默降级，避免阻断正常浏览
  } finally {
    checking = false;
  }
}

async function handleConfirm(): Promise<void> {
  if (submitting.value) return;
  if (!agreed.value) {
    showToast(t('compliance.acceptTermsRequired'));
    return;
  }
  submitting.value = true;
  try {
    for (const doc of pendingDocs.value) {
      await complianceApi.submitLegalConsent({
        docType: doc.docType,
        version: doc.version,
      });
    }
    showSuccessToast(t('compliance.reconsentSuccess'));
    pendingDocs.value = [];
    visible.value = false;
    agreed.value = false;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    submitting.value = false;
  }
}

watch(
  () => [authStore.token, route.path] as const,
  () => {
    void checkPendingReconsent();
  },
  { immediate: true },
);
</script>

<style scoped>
.reconsent-box {
  padding: 20px 18px calc(22px + var(--safe-bottom));
  background: var(--bg-card);
  color: var(--text-primary);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.reconsent-head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.reconsent-icon {
  font-size: 26px;
  color: var(--gold-primary);
  flex-shrink: 0;
  margin-top: 2px;
}

.reconsent-title {
  font-size: 16px;
  font-weight: 700;
}

.reconsent-desc {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.reconsent-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.reconsent-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.reconsent-item__info {
  min-width: 0;
  flex: 1;
}

.reconsent-item__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.reconsent-item__meta {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.reconsent-check {
  padding: 2px 0;
}

.reconsent-check__text {
  font-size: 12px;
  line-height: 1.45;
  color: var(--text-secondary);
}
</style>
