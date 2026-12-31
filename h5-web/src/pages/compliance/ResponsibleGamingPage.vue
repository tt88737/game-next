<template>
  <div class="rg-page">
    <van-nav-bar
      :title="t('rg.navTitle')"
      left-arrow
      fixed
      placeholder
      @click-left="goBack"
    />

    <div class="page-body">
      <div v-if="!compliance.enableResponsibleGaming" class="gold-card disabled-card">
        <van-empty :description="t('rg.disabledTip')" image-size="64" />
        <van-button round block type="primary" @click="goBack">
          {{ t('rg.backBtn') }}
        </van-button>
      </div>

      <template v-else>
        <div v-if="initialLoading" class="loading-wrap">
          <van-loading size="24px">{{ t('common.loading') }}</van-loading>
        </div>

        <template v-else>
          <!-- 顶部说明与状态提示 -->
          <div class="gold-card hero-card">
            <div class="hero-card__head">
              <van-icon name="shield-o" class="hero-icon" />
              <div class="hero-card__text">
                <div class="hero-title gold-text">{{ t('rg.heroTitle') }}</div>
                <div class="hero-desc">{{ t('rg.heroDesc') }}</div>
              </div>
            </div>

            <div v-if="isSelfExcludedActive" class="status-alert is-danger">
              <van-icon name="warning-o" />
              <span>
                {{ t('rg.selfExcludedActive', { time: formatDateTimeInSiteTz(info?.selfExcludedUntil) }) }}
              </span>
            </div>
            <div v-else-if="isCoolingOffActive" class="status-alert is-warning">
              <van-icon name="clock-o" />
              <span>
                {{ t('rg.coolingOffActive', { time: formatDateTimeInSiteTz(info?.coolingOffUntil) }) }}
              </span>
            </div>
          </div>

          <!-- 待生效的 24h 上调提醒 -->
          <div v-if="pendingLimitEntries.length > 0" class="gold-card pending-card">
            <div class="pending-title">
              <van-icon name="clock-o" />
              <span>{{ t('rg.pendingTitle') }}</span>
            </div>
            <div class="pending-grid">
              <div v-for="entry in pendingLimitEntries" :key="entry.key" class="pending-item">
                <span>{{ entry.label }}</span>
                <strong class="mono-num">{{ formatMoney(entry.value) }}</strong>
                <span v-if="entry.effectiveAt" class="pending-item__time mono-num">
                  {{ t('rg.pendingEffectiveAt', { time: formatDateTimeInSiteTz(entry.effectiveAt) }) }}
                </span>
              </div>
            </div>
          </div>

          <!-- 存款与亏损限额表单 -->
          <div class="gold-card section-card">
            <div class="section-title">{{ t('rg.limitsTitle') }}</div>
            <div class="section-tip">{{ t('rg.limitsTip') }}</div>

            <van-form @submit="handleSaveLimits">
              <van-cell-group inset class="rg-group">
                <van-field
                  v-model="form.dailyDepositLimit"
                  type="number"
                  :label="t('rg.dailyDepositLabel')"
                  :placeholder="t('rg.unlimitedPlaceholder')"
                  clearable
                />
                <van-field
                  v-model="form.weeklyDepositLimit"
                  type="number"
                  :label="t('rg.weeklyDepositLabel')"
                  :placeholder="t('rg.unlimitedPlaceholder')"
                  clearable
                />
                <van-field
                  v-model="form.monthlyDepositLimit"
                  type="number"
                  :label="t('rg.monthlyDepositLabel')"
                  :placeholder="t('rg.unlimitedPlaceholder')"
                  clearable
                />
                <van-field
                  v-model="form.dailyLossLimit"
                  type="number"
                  :label="t('rg.dailyLossLabel')"
                  :placeholder="t('rg.unlimitedPlaceholder')"
                  clearable
                />
              </van-cell-group>

              <div class="save-btn-wrap">
                <van-button
                  round
                  block
                  type="primary"
                  native-type="submit"
                  :loading="savingLimits"
                  :disabled="savingLimits"
                >
                  {{ t('rg.saveLimitsBtn') }}
                </van-button>
              </div>
            </van-form>
          </div>

          <!-- 冷静期自助申请 -->
          <div class="gold-card section-card">
            <div class="section-title">{{ t('rg.coolingOffTitle') }}</div>
            <div class="section-tip">{{ t('rg.coolingOffDesc') }}</div>
            <div v-if="isCoolingOffActive" class="current-until mono-num">
              {{ t('rg.currentUntil', { time: formatDateTimeInSiteTz(info?.coolingOffUntil) }) }}
            </div>
            <div class="option-grid">
              <button
                v-for="opt in coolingOffOptions"
                :key="opt.hours"
                type="button"
                class="option-btn tap-press"
                :disabled="applyingAction"
                @click="confirmCoolingOff(opt.hours, opt.label)"
              >
                {{ opt.label }}
              </button>
            </div>
          </div>

          <!-- 自我排除自助申请 -->
          <div class="gold-card section-card">
            <div class="section-title is-danger-text">{{ t('rg.selfExcludeTitle') }}</div>
            <div class="section-tip">{{ t('rg.selfExcludeDesc') }}</div>
            <div v-if="isSelfExcludedActive" class="current-until is-danger-text mono-num">
              {{ t('rg.currentUntil', { time: formatDateTimeInSiteTz(info?.selfExcludedUntil) }) }}
            </div>
            <div class="option-grid">
              <button
                v-for="opt in selfExcludeOptions"
                :key="opt.days"
                type="button"
                class="option-btn is-danger tap-press"
                :disabled="applyingAction"
                @click="confirmSelfExclude(opt.days, opt.label)"
              >
                {{ opt.label }}
              </button>
            </div>
          </div>

          <!-- 政策链接 -->
          <div class="policy-footer">
            <button type="button" class="policy-btn tap-press" @click="policyPopupVisible = true">
              {{ t('rg.viewPolicyBtn') }}
            </button>
          </div>
        </template>
      </template>
    </div>

    <legal-doc-popup v-model:show="policyPopupVisible" doc-type="RESPONSIBLE_GAMING" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showConfirmDialog, showSuccessToast, showToast } from 'vant';
import { complianceApi } from '@/api/compliance';
import type {
  ResponsibleGamingInfo,
  ResponsibleGamingPendingLimitItem,
  ResponsibleGamingPendingLimitKey,
  ResponsibleGamingPendingLimits,
} from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import LegalDocPopup from '@/shared/ui/LegalDocPopup.vue';
import { formatMoney } from '@/shared/utils/currency';
import { formatDateTimeInSiteTz, parseUtcDate } from '@/shared/utils/datetime';
import { ApiError } from '@/utils/http';

const router = useRouter();
const { compliance, refreshPublicConfig } = usePublicConfig();
const { t } = useI18n();

const initialLoading = ref(true);
const savingLimits = ref(false);
const applyingAction = ref(false);
const policyPopupVisible = ref(false);
const info = ref<ResponsibleGamingInfo | null>(null);

const form = reactive({
  dailyDepositLimit: '',
  weeklyDepositLimit: '',
  monthlyDepositLimit: '',
  dailyLossLimit: '',
});

const coolingOffOptions = computed(() => [
  { hours: 24, label: t('rg.hours24') },
  { hours: 72, label: t('rg.hours72') },
  { hours: 168, label: t('rg.hours168') },
  { hours: 720, label: t('rg.hours720') },
]);

const selfExcludeOptions = computed(() => [
  { days: 30, label: t('rg.days30') },
  { days: 90, label: t('rg.days90') },
  { days: 180, label: t('rg.days180') },
  { days: 365, label: t('rg.days365') },
]);

function isFutureDate(value?: string | null): boolean {
  const parsed = parseUtcDate(value);
  return Boolean(parsed && parsed.getTime() > Date.now());
}

const isCoolingOffActive = computed(() => isFutureDate(info.value?.coolingOffUntil));
const isSelfExcludedActive = computed(() => isFutureDate(info.value?.selfExcludedUntil));

const PENDING_LIMIT_KEYS: ResponsibleGamingPendingLimitKey[] = [
  'dailyDepositLimit',
  'weeklyDepositLimit',
  'monthlyDepositLimit',
  'dailyLossLimit',
];

function getPendingLimitLabel(key: ResponsibleGamingPendingLimitKey): string {
  switch (key) {
    case 'dailyDepositLimit':
      return t('rg.dailyDepositLabel');
    case 'weeklyDepositLimit':
      return t('rg.weeklyDepositLabel');
    case 'monthlyDepositLimit':
      return t('rg.monthlyDepositLabel');
    case 'dailyLossLimit':
      return t('rg.dailyLossLabel');
  }
}

const pendingLimitEntries = computed<
  Array<{
    key: ResponsibleGamingPendingLimitKey;
    label: string;
    value: string | number;
    effectiveAt: string;
  }>
>(() => {
  let rawMap: ResponsibleGamingPendingLimits | null = null;
  if (info.value?.pendingLimits && typeof info.value.pendingLimits === 'object') {
    rawMap = info.value.pendingLimits;
  } else if (info.value?.pendingLimitsJson) {
    try {
      rawMap = JSON.parse(info.value.pendingLimitsJson) as ResponsibleGamingPendingLimits;
    } catch {
      rawMap = null;
    }
  }
  if (!rawMap) return [];

  const entries: Array<{
    key: ResponsibleGamingPendingLimitKey;
    label: string;
    value: string | number;
    effectiveAt: string;
  }> = [];

  for (const key of PENDING_LIMIT_KEYS) {
    const item: ResponsibleGamingPendingLimitItem | undefined = rawMap[key];
    if (item && typeof item === 'object' && hasLimitVal(item.value)) {
      entries.push({
        key,
        label: getPendingLimitLabel(key),
        value: item.value,
        effectiveAt: item.effectiveAt || '',
      });
    }
  }
  return entries;
});

function hasLimitVal(v?: string | number | null): boolean {
  if (v === null || v === undefined || v === '') return false;
  const n = Number(v);
  return Number.isFinite(n) && n > 0;
}

function toInputText(v?: string | number | null): string {
  if (v === null || v === undefined || v === '') return '';
  const n = Number(v);
  if (!Number.isFinite(n) || n <= 0) return '';
  return String(v);
}

function parseOptionalLimit(text: string): number | null {
  const trimmed = text.trim();
  if (!trimmed) return null;
  const n = Number(trimmed);
  if (!Number.isFinite(n) || n < 0) return Number.NaN;
  return n === 0 ? null : n;
}

function applyInfo(data: ResponsibleGamingInfo | null): void {
  info.value = data;
  form.dailyDepositLimit = toInputText(data?.dailyDepositLimit);
  form.weeklyDepositLimit = toInputText(data?.weeklyDepositLimit);
  form.monthlyDepositLimit = toInputText(data?.monthlyDepositLimit);
  form.dailyLossLimit = toInputText(data?.dailyLossLimit);
}

async function loadData(): Promise<void> {
  try {
    const data = await complianceApi.getResponsibleGaming();
    applyInfo(data);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  }
}

async function handleSaveLimits(): Promise<void> {
  if (savingLimits.value) return;
  const daily = parseOptionalLimit(form.dailyDepositLimit);
  const weekly = parseOptionalLimit(form.weeklyDepositLimit);
  const monthly = parseOptionalLimit(form.monthlyDepositLimit);
  const dailyLoss = parseOptionalLimit(form.dailyLossLimit);

  if (Number.isNaN(daily) || Number.isNaN(weekly) || Number.isNaN(monthly) || Number.isNaN(dailyLoss)) {
    showToast(t('rg.invalidAmount'));
    return;
  }

  if (daily !== null && weekly !== null && daily > weekly) {
    showToast(t('rg.dailyExceedsWeekly'));
    return;
  }
  if (weekly !== null && monthly !== null && weekly > monthly) {
    showToast(t('rg.weeklyExceedsMonthly'));
    return;
  }
  if (daily !== null && monthly !== null && daily > monthly) {
    showToast(t('rg.dailyExceedsMonthly'));
    return;
  }

  savingLimits.value = true;
  try {
    const updated = await complianceApi.saveResponsibleGaming({
      dailyDepositLimit: daily,
      weeklyDepositLimit: weekly,
      monthlyDepositLimit: monthly,
      dailyLossLimit: dailyLoss,
    });
    applyInfo(updated);
    showSuccessToast(t('rg.saveSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    savingLimits.value = false;
  }
}

async function confirmCoolingOff(hours: number, label: string): Promise<void> {
  if (applyingAction.value) return;
  try {
    await showConfirmDialog({
      title: t('rg.coolingOffConfirmTitle'),
      message: t('rg.coolingOffConfirmMsg', { duration: label }),
      confirmButtonText: t('common.confirm'),
      cancelButtonText: t('common.cancel'),
    });
  } catch {
    return;
  }

  applyingAction.value = true;
  try {
    const updated = await complianceApi.saveResponsibleGaming({
      coolingOffHours: hours,
    });
    applyInfo(updated);
    showSuccessToast(t('rg.coolingOffSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    applyingAction.value = false;
  }
}

async function confirmSelfExclude(days: number, label: string): Promise<void> {
  if (applyingAction.value) return;
  try {
    await showConfirmDialog({
      title: t('rg.selfExcludeConfirmTitle'),
      message: t('rg.selfExcludeConfirmMsg', { duration: label }),
      confirmButtonText: t('common.confirm'),
      cancelButtonText: t('common.cancel'),
    });
  } catch {
    return;
  }

  applyingAction.value = true;
  try {
    const updated = await complianceApi.saveResponsibleGaming({
      selfExcludeDays: days,
    });
    applyInfo(updated);
    showSuccessToast(t('rg.selfExcludeSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    applyingAction.value = false;
  }
}

function goBack(): void {
  if (window.history.length > 1) {
    router.back();
  } else {
    void router.replace('/profile');
  }
}

onMounted(async () => {
  try {
    await refreshPublicConfig();
    if (compliance.value.enableResponsibleGaming) {
      await loadData();
    }
  } finally {
    initialLoading.value = false;
  }
});
</script>

<style scoped>
.rg-page {
  min-height: 100dvh;
}

.page-body {
  padding: 14px 16px calc(28px + var(--safe-bottom));
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.loading-wrap {
  padding: 48px 0;
  display: flex;
  justify-content: center;
}

.disabled-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.hero-card__head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.hero-icon {
  font-size: 28px;
  color: var(--gold-primary);
  flex-shrink: 0;
  margin-top: 2px;
}

.hero-title {
  font-size: 16px;
  font-weight: 700;
}

.hero-desc {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.status-alert {
  margin-top: 12px;
  padding: 9px 12px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  font-weight: 600;
}

.status-alert.is-warning {
  background: var(--surface-accent-soft);
  border: 1px solid var(--border-gold);
  color: var(--status-warning);
}

.status-alert.is-danger {
  background: rgba(229, 83, 83, 0.12);
  border: 1px solid rgba(229, 83, 83, 0.35);
  color: var(--status-danger);
}

.pending-card {
  border-color: var(--status-warning);
  background: var(--bg-elevated);
}

.pending-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
  color: var(--status-warning);
}

.pending-time {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}

.pending-grid {
  margin-top: 10px;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
}

.pending-item {
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.pending-item strong {
  font-size: 13px;
  color: var(--text-primary);
}

.pending-item__time {
  margin-top: 2px;
  font-size: 10px;
  line-height: 1.35;
  color: var(--text-secondary);
}

.section-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.section-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}

.section-tip {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.is-danger-text {
  color: var(--status-danger);
}

.current-until {
  font-size: 12px;
  font-weight: 600;
  color: var(--status-warning);
}

.rg-group {
  margin: 0 !important;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
}

.save-btn-wrap {
  margin-top: 14px;
}

.option-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.option-btn {
  padding: 11px 8px;
  border-radius: 10px;
  border: 1px solid var(--border-gold);
  background: var(--bg-elevated);
  color: var(--gold-light);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.option-btn.is-danger {
  border-color: rgba(229, 83, 83, 0.4);
  color: var(--status-danger);
}

.option-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.policy-footer {
  display: flex;
  justify-content: center;
  padding-top: 4px;
}

.policy-btn {
  border: none;
  background: transparent;
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  text-decoration: underline;
  cursor: pointer;
}
</style>
