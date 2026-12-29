<template>
  <div class="promotion-page">
    <van-nav-bar
      :title="t('promotion.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshAll"
    />

    <div class="page-body">
      <!-- 邀请码卡片 -->
      <section class="invite-card gold-card">
        <div class="invite-card__head">
          <span class="invite-label">{{ t('promotion.inviteCodeTitle') }}</span>
          <span class="invite-badge">{{ t('promotion.inviteBadge') }}</span>
        </div>

        <div class="invite-code-row">
          <span class="invite-code mono-num gold-text">{{ overview?.inviteCode || '--' }}</span>
          <div class="invite-actions">
            <van-button
              size="small"
              round
              plain
              type="primary"
              :disabled="!overview?.inviteCode"
              @click="copyInviteLink"
            >
              {{ t('promotion.copyLink') }}
            </van-button>
            <van-button
              size="small"
              round
              type="primary"
              :disabled="!overview?.inviteCode"
              @click="copyInviteCode"
            >
              {{ t('common.copy') }}
            </van-button>
          </div>
        </div>

        <div class="invite-tip">
          {{ t('promotion.inviteTip') }}
        </div>
      </section>

      <!-- 核心统计与今日团队业绩汇总 -->
      <section class="stats-grid">
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.directCount') }}</div>
          <div class="stat-value mono-num">{{ overview?.directCount ?? 0 }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.teamCount') }}</div>
          <div class="stat-value mono-num">{{ overview?.teamCount ?? 0 }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.todayTeamDeposit') }}</div>
          <div class="stat-value mono-num is-highlight">¥ {{ formatMoney(todayTeamDeposit) }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.todayTeamBet') }}</div>
          <div class="stat-value mono-num is-highlight">¥ {{ formatMoney(todayTeamBet) }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.pendingRebate') }}</div>
          <div class="stat-value mono-num is-highlight">¥ {{ formatMoney(overview?.pendingRebate) }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.totalClaimedRebate') }}</div>
          <div class="stat-value mono-num">¥ {{ formatMoney(overview?.totalClaimedRebate) }}</div>
        </div>
      </section>

      <!-- 领取返佣 -->
      <section class="claim-card gold-card">
        <div class="claim-card__info">
          <div>
            <div class="claim-title">{{ t('promotion.claimableTitle') }}</div>
            <div class="claim-amount mono-num gold-text">
              ¥ {{ formatMoney(overview?.pendingRebate) }}
            </div>
          </div>
          <van-button
            round
            type="primary"
            :loading="claiming"
            :disabled="claiming || loadingOverview"
            :loading-text="t('common.claiming')"
            @click="handleClaimRebate"
          >
            {{ t('promotion.claimBtn') }}
          </van-button>
        </div>
        <div class="claim-note">
          {{ t('promotion.claimNote') }}
        </div>
      </section>

      <!-- 推广海报卡片 -->
      <section class="posters-section">
        <div class="section-head">
          <span class="section-title">{{ t('promotion.postersTitle') }}</span>
          <span class="section-sub">{{ t('promotion.postersSub') }}</span>
        </div>

        <van-swipe class="poster-swipe" :autoplay="0" indicator-color="#d4af37">
          <van-swipe-item v-for="poster in displayPosters" :key="String(poster.id)">
            <div class="poster-card gold-card">
              <div class="poster-visual">
                <img
                  v-if="poster.imageUrl && !failedPosterImages[String(poster.id)]"
                  :src="poster.imageUrl"
                  :alt="poster.title"
                  class="poster-img"
                  @error="onPosterImgError(poster.id)"
                />
                <div v-else class="poster-fallback">
                  <div class="poster-fallback__brand">♛ {{ siteName }}</div>
                  <div class="poster-fallback__title gold-text">{{ poster.title }}</div>
                  <div class="poster-fallback__sub">
                    {{ poster.subtitle || poster.shareDesc || t('promotion.defaultPosterSubtitle') }}
                  </div>
                </div>
              </div>

              <div class="poster-footer">
                <div class="poster-link-box">
                  <div class="poster-link-code">
                    <span>{{ t('promotion.inviteCodeTitle') }}: </span>
                    <strong class="mono-num gold-text">{{ overview?.inviteCode || '--' }}</strong>
                  </div>
                  <div class="poster-link-url mono-num">{{ inviteLink }}</div>
                </div>
                <van-button
                  size="small"
                  round
                  type="primary"
                  :disabled="!overview?.inviteCode"
                  @click="copyInviteLink"
                >
                  {{ t('promotion.copyLink') }}
                </van-button>
              </div>
            </div>
          </van-swipe-item>
        </van-swipe>
      </section>

      <!-- 返佣比例 -->
      <section class="rates-card gold-card">
        <div class="section-head">
          <span class="section-title">{{ t('promotion.ratesTitle') }}</span>
          <span class="section-sub">{{ t('promotion.ratesSub') }}</span>
        </div>
        <div class="rates-grid">
          <div v-for="rate in levelRates" :key="rate.level" class="rate-item">
            <span class="rate-level">{{ rate.level }}</span>
            <span class="rate-val mono-num">{{ rate.rate }}</span>
          </div>
        </div>
      </section>

      <!-- 代理自建礼包码 -->
      <section class="agent-gift-section gold-card">
        <div class="section-head">
          <span class="section-title">{{ t('promotion.giftCodeTitle') }}</span>
          <span class="section-sub">{{ t('promotion.giftCodeSub') }}</span>
        </div>

        <van-form class="gift-code-form" @submit="handleCreateGiftCode">
          <van-cell-group inset class="gift-form-group">
            <van-field
              v-model.trim="giftCodeForm.totalAmount"
              :label="t('promotion.giftCodeAmountLabel')"
              type="number"
              :placeholder="t('promotion.giftCodeAmountPlaceholder')"
            />
            <van-field
              v-model.trim="giftCodeForm.maxCount"
              :label="t('promotion.giftCodeCountLabel')"
              type="digit"
              :placeholder="t('promotion.giftCodeCountPlaceholder')"
            />
          </van-cell-group>
          <van-button
            round
            block
            size="small"
            type="primary"
            native-type="submit"
            :loading="creatingGiftCode"
            :disabled="creatingGiftCode"
            class="gift-create-btn"
          >
            {{ t('promotion.giftCodeCreateBtn') }}
          </van-button>
        </van-form>

        <div v-if="loadingGiftCodes && agentGiftCodes.length === 0" class="loading-box">
          <van-loading size="20px" color="#d4af37">{{ t('common.loading') }}</van-loading>
        </div>

        <div v-else-if="agentGiftCodes.length === 0" class="gift-empty-tip">
          {{ t('promotion.giftCodeListEmpty') }}
        </div>

        <div v-else class="gift-code-list">
          <div
            v-for="gc in agentGiftCodes"
            :key="String(gc.id || gc.code)"
            class="gift-code-item"
          >
            <div class="gift-code-item__top">
              <span class="gift-code-text mono-num gold-text">{{ gc.code }}</span>
              <div class="gift-code-item__right">
                <van-tag :type="isGiftCodeDone(gc) ? 'default' : 'success'" plain round>
                  {{ isGiftCodeDone(gc) ? t('promotion.giftCodeStatusDone') : t('promotion.giftCodeStatusActive') }}
                </van-tag>
                <van-button
                  size="mini"
                  round
                  plain
                  type="primary"
                  @click="copyGiftCode(gc.code)"
                >
                  {{ t('common.copy') }}
                </van-button>
              </div>
            </div>
            <div class="gift-code-item__meta mono-num">
              <span>¥ {{ formatMoney(getGiftCodeTotalAmount(gc)) }}</span>
              <span>
                {{
                  t('promotion.giftCodeUsedCount', {
                    used: getGiftCodeUsedCount(gc),
                    max: getGiftCodeMaxCount(gc),
                  })
                }}
              </span>
              <span v-if="gc.createTime || gc.createdAt">
                {{ formatDateTime(gc.createTime || gc.createdAt) }}
              </span>
            </div>
          </div>
        </div>
      </section>

      <!-- 下级团队明细 -->
      <section class="team-section">
        <div class="section-head">
          <span class="section-title">{{ t('promotion.teamSectionTitle') }}</span>
          <span class="section-sub">{{ t('promotion.teamTotalCount', { total: teamTotal }) }}</span>
        </div>

        <div class="filter-pills">
          <button
            type="button"
            class="filter-pill tap-press"
            :class="{ 'is-active': levelFilter === '' }"
            @click="switchLevelFilter('')"
          >
            {{ t('promotion.filterAll') }}
          </button>
          <button
            type="button"
            class="filter-pill tap-press"
            :class="{ 'is-active': levelFilter === 1 }"
            @click="switchLevelFilter(1)"
          >
            {{ t('promotion.filterDirect') }}
          </button>
        </div>

        <div v-if="loadingTeam && teamRecords.length === 0" class="loading-box">
          <van-loading size="22px" color="#d4af37">{{ t('promotion.loadingTeam') }}</van-loading>
        </div>

        <van-empty
          v-else-if="teamRecords.length === 0"
          :description="t('promotion.emptyTeam')"
          image-size="64"
        />

        <div v-else class="team-list">
          <div
            v-for="(member, idx) in teamRecords"
            :key="String(member.userId ?? `${member.usernameMasked}-${idx}`)"
            class="team-item gold-card"
          >
            <div class="team-item__top">
              <div class="team-member">
                <span class="member-name mono-num">{{ member.usernameMasked }}</span>
                <van-tag type="primary" plain round>VIP{{ member.vipLevel ?? 0 }}</van-tag>
              </div>
              <van-tag :type="member.level === 1 ? 'warning' : 'default'" plain round>
                L{{ member.level }} {{ member.level === 1 ? t('promotion.directTag') : t('promotion.teamTag') }}
              </van-tag>
            </div>

            <div class="team-metrics">
              <div class="metric-cell">
                <span class="metric-label">{{ t('promotion.depositLabel') }}</span>
                <span class="metric-val mono-num">¥ {{ formatMoney(member.totalDeposit) }}</span>
              </div>
              <div class="metric-cell">
                <span class="metric-label">{{ t('promotion.betLabel') }}</span>
                <span class="metric-val mono-num">¥ {{ formatMoney(member.totalBet) }}</span>
              </div>
            </div>

            <div class="team-item__time">
              {{ t('promotion.joinTimeLabel') }}{{ formatDateTime(member.createdAt) }}
            </div>
          </div>

          <div v-if="hasMoreTeam" class="load-more-wrap">
            <van-button
              size="small"
              plain
              type="primary"
              round
              :loading="loadingTeam"
              @click="loadMoreTeam"
            >
              {{ t('common.loadMore') }}
            </van-button>
          </div>
        </div>
      </section>

      <!-- 佣金结算明细 -->
      <section class="team-section">
        <div class="section-head">
          <span class="section-title">{{ t('promotion.rebateRecordsTitle') }}</span>
          <span class="section-sub">{{ t('promotion.rebateRecordsSub') }}</span>
        </div>

        <div v-if="loadingRebateRecords && rebateRecords.length === 0" class="loading-box">
          <van-loading size="22px" color="#d4af37">{{ t('promotion.rebateRecordsLoading') }}</van-loading>
        </div>

        <van-empty
          v-else-if="rebateRecords.length === 0"
          :description="t('promotion.rebateRecordsEmpty')"
          image-size="64"
        />

        <div v-else class="team-list">
          <div
            v-for="(rec, idx) in rebateRecords"
            :key="String(rec.id ?? rec.orderNo ?? idx)"
            class="team-item gold-card"
          >
            <div class="team-item__top">
              <div class="team-member">
                <span class="member-name mono-num">
                  {{ rec.fromAccount || rec.orderNo || `#${rec.id}` }}
                </span>
                <van-tag v-if="rec.distance !== undefined" type="warning" plain round>
                  L{{ rec.distance }}
                </van-tag>
                <van-tag v-if="rec.gameKind" type="primary" plain round>
                  {{ rec.gameKind }}
                </van-tag>
              </div>
              <span class="mono-num gold-text" style="font-weight: 700; font-size: 15px;">
                +¥ {{ formatMoney(rec.rebateAmount ?? rec.amount ?? 0) }}
              </span>
            </div>

            <div class="team-metrics">
              <div class="metric-cell">
                <span class="metric-label">{{ t('promotion.rebateBetLabel') }}</span>
                <span class="metric-val mono-num">¥ {{ formatMoney(rec.betAmount) }}</span>
              </div>
              <div class="metric-cell">
                <span class="metric-label">{{ t('promotion.rebateRateLabel') }}</span>
                <span class="metric-val mono-num">{{ formatRebateRate(rec.rebateRate) }}</span>
              </div>
            </div>

            <div class="team-item__time">
              {{ formatDateTime(rec.createTime || rec.createdAt) }}
            </div>
          </div>

          <div v-if="hasMoreRebateRecords" class="load-more-wrap">
            <van-button
              size="small"
              plain
              type="primary"
              round
              :loading="loadingRebateRecords"
              @click="loadMoreRebateRecords"
            >
              {{ t('common.loadMore') }}
            </van-button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { growthApi } from '@/api/growth';
import type {
  AgentGiftCodeItem,
  PromotionOverview,
  RebateRecordItem,
  SharePosterItem,
  TeamSubordinateItem,
} from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';
import { formatMoney, toDecimal } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const router = useRouter();
const authStore = useAuthStore();
const { siteName } = usePublicConfig();
const { t } = useI18n();

const overview = ref<PromotionOverview | null>(null);
const loadingOverview = ref(false);
const claiming = ref(false);

const todayTeamDeposit = ref<string | number>('0');
const todayTeamBet = ref<string | number>('0');
const teamRecords = ref<TeamSubordinateItem[]>([]);
const teamPage = ref(1);
const teamPageSize = 10;
const teamTotal = ref(0);
const levelFilter = ref<'' | 1>('');
const loadingTeam = ref(false);

const posters = ref<SharePosterItem[]>([]);
const failedPosterImages = ref<Record<string, boolean>>({});

const agentGiftCodes = ref<AgentGiftCodeItem[]>([]);
const loadingGiftCodes = ref(false);
const creatingGiftCode = ref(false);
const giftCodeForm = reactive({
  totalAmount: '',
  maxCount: '',
});

const hasMoreTeam = computed(() => teamRecords.value.length < teamTotal.value);

const rebateRecords = ref<RebateRecordItem[]>([]);
const rebatePage = ref(1);
const rebatePageSize = 10;
const rebateTotal = ref(0);
const loadingRebateRecords = ref(false);
const hasMoreRebateRecords = computed(() => rebateRecords.value.length < rebateTotal.value);

const inviteLink = computed(() => {
  const code = overview.value?.inviteCode;
  const origin = typeof window !== 'undefined' ? window.location.origin : '';
  if (!code) return origin ? `${origin}/login?tab=register` : '--';
  return `${origin}/login?tab=register&inviteCode=${encodeURIComponent(code)}`;
});

const displayPosters = computed<SharePosterItem[]>(() => {
  if (posters.value.length > 0) {
    return posters.value;
  }
  return [
    {
      id: 'default-poster',
      title: t('promotion.defaultPosterTitle'),
      subtitle: t('promotion.defaultPosterSubtitle'),
    },
  ];
});

const levelRates = [
  { level: 'L1', rate: '0.60%' },
  { level: 'L2', rate: '0.30%' },
  { level: 'L3', rate: '0.20%' },
  { level: 'L4', rate: '0.15%' },
  { level: 'L5', rate: '0.10%' },
  { level: 'L6', rate: '0.05%' },
];

function onPosterImgError(id: string | number): void {
  failedPosterImages.value = {
    ...failedPosterImages.value,
    [String(id)]: true,
  };
}

async function copyText(text: string): Promise<boolean> {
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
      return true;
    }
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

async function fetchOverview(): Promise<void> {
  if (loadingOverview.value) return;
  loadingOverview.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const data = await growthApi.getPromotionOverview();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    overview.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingOverview.value = false;
  }
}

async function fetchPosters(): Promise<void> {
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const list = await growthApi.getSharePosters();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    posters.value = Array.isArray(list) ? list : [];
  } catch {
    // 推广海报接口异常时静默使用默认黑金海报兜底
    posters.value = [];
  }
}

async function fetchSubordinates(targetPage: number, append: boolean): Promise<void> {
  if (loadingTeam.value) return;
  loadingTeam.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const res = await growthApi.getTeamSubordinates({
      level: levelFilter.value,
      page: targetPage,
      size: teamPageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;

    todayTeamDeposit.value = res.todayTeamDeposit ?? res.todayDeposit ?? '0';
    todayTeamBet.value = res.todayTeamBet ?? res.todayBet ?? '0';

    const list = Array.isArray(res.records)
      ? res.records
      : Array.isArray(res.list)
        ? res.list
        : [];
    teamPage.value = res.page ?? targetPage;
    teamTotal.value = typeof res.total === 'number' ? res.total : list.length;
    teamRecords.value = append ? [...teamRecords.value, ...list] : list;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingTeam.value = false;
  }
}

async function switchLevelFilter(nextLevel: '' | 1): Promise<void> {
  if (levelFilter.value === nextLevel) return;
  void hapticLight();
  levelFilter.value = nextLevel;
  await fetchSubordinates(1, false);
}

async function fetchAgentGiftCodes(): Promise<void> {
  if (loadingGiftCodes.value) return;
  loadingGiftCodes.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const res = await growthApi.getAgentGiftCodes();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    agentGiftCodes.value = Array.isArray(res) ? res : (res.list ?? res.records ?? []);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingGiftCodes.value = false;
  }
}

function getGiftCodeTotalAmount(gc: AgentGiftCodeItem): string {
  if (gc.totalAmount !== undefined && gc.totalAmount !== null) {
    return String(gc.totalAmount);
  }
  return (Number(gc.rewardAmount || 0) * Number(gc.totalCount || 0)).toFixed(2);
}

function getGiftCodeMaxCount(gc: AgentGiftCodeItem): number {
  return Number(gc.maxCount ?? gc.totalCount ?? 0);
}

function getGiftCodeUsedCount(gc: AgentGiftCodeItem): number {
  if (gc.usedCount !== undefined) return Number(gc.usedCount);
  if (gc.claimedCount !== undefined) return Number(gc.claimedCount);
  const total = Number(gc.totalCount || 0);
  const remaining = Number(gc.remainingCount ?? total);
  return Math.max(0, total - remaining);
}

function isGiftCodeDone(gc: AgentGiftCodeItem): boolean {
  if (gc.status === 0 || gc.remainingCount === 0) return true;
  const max = getGiftCodeMaxCount(gc);
  const used = getGiftCodeUsedCount(gc);
  return max > 0 && used >= max;
}

async function handleCreateGiftCode(): Promise<void> {
  if (creatingGiftCode.value) return;
  const amountNum = Number(giftCodeForm.totalAmount);
  const countNum = Number(giftCodeForm.maxCount);
  if (!Number.isFinite(amountNum) || amountNum <= 0) {
    showToast(t('promotion.giftCodeAmountRequired'));
    return;
  }
  if (!Number.isInteger(countNum) || countNum <= 0) {
    showToast(t('promotion.giftCodeCountRequired'));
    return;
  }

  creatingGiftCode.value = true;
  try {
    await growthApi.createAgentGiftCode({
      totalAmount: giftCodeForm.totalAmount,
      maxCount: countNum,
    });
    showSuccessToast(t('promotion.giftCodeCreateSuccess'));
    giftCodeForm.totalAmount = '';
    giftCodeForm.maxCount = '';
    await fetchAgentGiftCodes();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    creatingGiftCode.value = false;
  }
}

async function copyGiftCode(code: string): Promise<void> {
  if (!code) return;
  const ok = await copyText(code);
  if (ok) {
    showSuccessToast(t('promotion.giftCodeCopySuccess', { code }));
  } else {
    showToast(`${t('common.copyFail')}: ${code}`);
  }
}

async function refreshAll(): Promise<void> {
  await Promise.all([
    fetchOverview(),
    fetchPosters(),
    fetchAgentGiftCodes(),
    fetchSubordinates(1, false),
    fetchRebateRecords(1, false),
  ]);
}

function formatRebateRate(rate?: string | number): string {
  if (rate === undefined || rate === null || rate === '') return '0.00%';
  const raw = String(rate).trim();
  if (raw.endsWith('%')) return raw;
  const dec = toDecimal(raw);
  if (dec.gt(0) && dec.lt(0.05)) {
    return `${dec.mul(100).toFixed(2)}%`;
  }
  return `${dec.toFixed(2)}%`;
}

async function fetchRebateRecords(targetPage: number, append: boolean): Promise<void> {
  if (loadingRebateRecords.value) return;
  loadingRebateRecords.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const res = await growthApi.getRebateRecords({ page: targetPage, size: rebatePageSize });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    if (Array.isArray(res)) {
      rebateRecords.value = res;
      rebateTotal.value = res.length;
      rebatePage.value = 1;
    } else {
      const list = res.records ?? res.list ?? res.items ?? [];
      rebateRecords.value = append ? [...rebateRecords.value, ...list] : list;
      rebateTotal.value = typeof res.total === 'number' ? res.total : list.length;
      rebatePage.value = res.page ?? res.pageNo ?? targetPage;
    }
  } catch {
    // 佣金明细加载失败时保持页面主体可用
  } finally {
    loadingRebateRecords.value = false;
  }
}

async function loadMoreRebateRecords(): Promise<void> {
  if (!hasMoreRebateRecords.value || loadingRebateRecords.value) return;
  await fetchRebateRecords(rebatePage.value + 1, true);
}

async function loadMoreTeam(): Promise<void> {
  if (!hasMoreTeam.value || loadingTeam.value) return;
  await fetchSubordinates(teamPage.value + 1, true);
}

async function copyInviteCode(): Promise<void> {
  const code = overview.value?.inviteCode;
  if (!code) return;
  const ok = await copyText(code);
  if (ok) {
    showSuccessToast(t('promotion.copyCodeSuccess', { code }));
  } else {
    showToast(`${t('common.copyFail')}: ${code}`);
  }
}

async function copyInviteLink(): Promise<void> {
  if (!overview.value?.inviteCode) return;
  const ok = await copyText(inviteLink.value);
  if (ok) {
    showSuccessToast(t('promotion.copyLinkSuccess'));
  } else {
    showToast(t('common.copyFail'));
  }
}

async function handleClaimRebate(): Promise<void> {
  if (claiming.value) return;
  if (!toDecimal(overview.value?.pendingRebate).gt(0)) {
    showToast(t('promotion.noRebateTip'));
    return;
  }

  claiming.value = true;
  try {
    const res = await growthApi.claimRebate();
    showSuccessToast(t('promotion.claimSuccess', { amount: formatMoney(res.amount) }));
    await fetchOverview();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claiming.value = false;
  }
}

onMounted(() => {
  void refreshAll();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 32px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.invite-card {
  background: var(--gold-card-gradient);
}

.invite-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.invite-label {
  font-size: 13px;
  color: var(--text-secondary);
}

.invite-badge {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  background: rgba(212, 175, 55, 0.14);
  border: 1px solid var(--border-gold);
  color: var(--gold-light);
}

.invite-code-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}

.invite-code {
  font-size: 24px;
  font-weight: 800;
  letter-spacing: 2px;
}

.invite-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.invite-tip {
  font-size: 12px;
  color: var(--text-muted);
  line-height: 1.5;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.stat-card {
  padding: 12px 14px;
}

.stat-label {
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 6px;
}

.stat-value {
  font-size: 17px;
  font-weight: 700;
  color: var(--text-primary);
}

.stat-value.is-highlight {
  color: var(--gold-light);
}

.claim-card__info {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.claim-title {
  font-size: 12px;
  color: var(--text-secondary);
}

.claim-amount {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 800;
}

.claim-note {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--border-subtle);
  font-size: 11px;
  color: var(--text-muted);
}

.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--gold-light);
}

.section-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.poster-swipe {
  border-radius: 14px;
}

.poster-card {
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.poster-visual {
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-gold);
  background: linear-gradient(135deg, #1b1812 0%, #0e1017 100%);
  min-height: 128px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.poster-img {
  width: 100%;
  max-height: 180px;
  object-fit: cover;
  display: block;
}

.poster-fallback {
  padding: 18px 14px;
  text-align: center;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.poster-fallback__brand {
  font-size: 12px;
  color: var(--gold-light);
  letter-spacing: 1px;
}

.poster-fallback__title {
  font-size: 18px;
  font-weight: 800;
}

.poster-fallback__sub {
  font-size: 12px;
  color: var(--text-secondary);
}

.poster-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.poster-link-box {
  flex: 1;
  min-width: 0;
}

.poster-link-code {
  font-size: 12px;
  color: var(--text-secondary);
}

.poster-link-url {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.rates-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.rate-item {
  padding: 8px 6px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.rate-level {
  font-size: 11px;
  color: var(--text-secondary);
}

.rate-val {
  font-size: 13px;
  font-weight: 700;
  color: var(--gold-light);
}

.filter-pills {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.filter-pill {
  padding: 6px 14px;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-card);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.filter-pill.is-active {
  border-color: var(--border-gold);
  background: rgba(212, 175, 55, 0.14);
  color: var(--gold-light);
  font-weight: 600;
}

.loading-box {
  display: flex;
  justify-content: center;
  padding: 28px 0;
}

.team-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.team-item {
  padding: 12px 14px;
}

.team-item__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.team-member {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.member-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.team-metrics {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.025);
}

.metric-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.metric-label {
  font-size: 11px;
  color: var(--text-muted);
}

.metric-val {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.team-item__time {
  margin-top: 8px;
  font-size: 11px;
  color: var(--text-muted);
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding: 8px 0;
}

.gift-code-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.gift-form-group {
  margin: 0 !important;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
}

.gift-create-btn {
  margin-top: 2px;
}

.gift-empty-tip {
  margin-top: 12px;
  text-align: center;
  font-size: 12px;
  color: var(--text-muted);
  padding: 8px 0;
}

.gift-code-list {
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.gift-code-item {
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid var(--border-subtle);
}

.gift-code-item__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.gift-code-text {
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 1px;
}

.gift-code-item__right {
  display: flex;
  align-items: center;
  gap: 6px;
}

.gift-code-item__meta {
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 11px;
  color: var(--text-secondary);
}
</style>
