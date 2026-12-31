<template>
  <div class="vip-page">
    <van-nav-bar
      :title="t('vip.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="fetchOverview"
    />

    <div class="page-body">
      <div v-if="loading && !overview" class="loading-box">
        <van-loading size="24px" color="var(--gold-primary)">{{ t('vip.loading') }}</van-loading>
      </div>

      <template v-else>
        <section class="vip-hero gold-card">
          <div class="hero-top">
            <div class="vip-badge-box">
              <span class="vip-crown">♛</span>
              <div>
                <div class="vip-current gold-text">
                  {{ currentLevelConfig?.levelName || overview?.vipName || `VIP ${currentLevel}` }}
                </div>
                <div class="vip-wash-tag">
                  {{ t('vip.currentWashRate') }}<span class="mono-num">{{ formatRate(currentLevelConfig?.washRate) }}</span>
                </div>
              </div>
            </div>
            <van-tag type="warning" plain round>{{ t('vip.neverDropTag') }}</van-tag>
          </div>

          <div class="exp-row">
            <span class="exp-label">{{ t('vip.currentExpLabel') }}</span>
            <span class="exp-value mono-num">
              {{ overview?.vipExp ?? 0 }}
              <template v-if="nextLevelConfig"> / {{ nextLevelConfig.requiredExp }}</template>
              <template v-else>（已满级）</template>
            </span>
          </div>

          <div class="progress-track">
            <div class="progress-fill" :style="{ width: `${expProgressPercent}%` }" />
          </div>

          <div class="exp-hint">
            <template v-if="nextLevelConfig">
              距离 {{ nextLevelConfig.levelName || `VIP ${nextLevelConfig.levelId}` }} 还需
              <span class="mono-num gold-highlight">{{ remainingExp }}</span> 经验（投注 1 元 = 1 经验，充值 1 元 = 10 经验）
            </template>
            <template v-else>
              您已达到最高尊贵等级，尽享全平台顶级洗码与俸禄权益
            </template>
          </div>
        </section>

        <!-- VIP0 首屏升级 VIP1 激励对比卡片 -->
        <section v-if="currentLevel === 0 && vip1Config" class="vip1-boost-card gold-card">
          <div class="vip1-boost-head">
            <div>
              <div class="vip1-boost-title gold-text">升级 VIP1 即可解锁</div>
              <div class="vip1-boost-sub">晋级礼金 + 周俸禄 + 月俸禄 · 充值 1 元 = 10 经验</div>
            </div>
            <van-tag type="danger" round>VIP0 → VIP1</van-tag>
          </div>

          <div class="vip1-compare-grid">
            <div class="compare-cell">
              <div class="compare-label">晋级礼金</div>
              <div class="compare-vip1 mono-num gold-text">{{ currencySymbol }}{{ formatMoney(vip1Config.upgradeBonus, 0) }}</div>
              <div class="compare-vip0 mono-num">VIP0: {{ currencySymbol }}0</div>
            </div>
            <div class="compare-cell">
              <div class="compare-label">周俸禄</div>
              <div class="compare-vip1 mono-num gold-text">{{ currencySymbol }}{{ formatMoney(vip1Config.weeklyBonus, 0) }}</div>
              <div class="compare-vip0 mono-num">VIP0: {{ currencySymbol }}0</div>
            </div>
            <div class="compare-cell">
              <div class="compare-label">月俸禄</div>
              <div class="compare-vip1 mono-num gold-text">{{ currencySymbol }}{{ formatMoney(vip1Config.monthlyBonus, 0) }}</div>
              <div class="compare-vip0 mono-num">VIP0: {{ currencySymbol }}0</div>
            </div>
          </div>

          <van-button
            type="primary"
            round
            block
            class="vip1-sprint-btn"
            @click="router.push('/recharge')"
          >
            去充值冲刺 VIP1
          </van-button>
        </section>

        <section class="level-switch-wrap">
          <div class="section-head">
            <span class="section-title">VIP 0 ~ VIP 10 等级权益</span>
            <span class="section-sub">点击切换查看与领取礼金</span>
          </div>

          <div class="level-tabs">
            <button
              v-for="item in displayLevels"
              :key="item.levelId"
              type="button"
              class="level-pill"
              :class="{
                'is-active': selectedLevelId === item.levelId,
                'is-reached': currentLevel >= item.levelId,
              }"
              @click="selectedLevelId = item.levelId"
            >
              <span>VIP{{ item.levelId }}</span>
            </button>
          </div>
        </section>

        <section v-if="selectedConfig" class="benefit-card gold-card">
          <div class="benefit-head">
            <div>
              <div class="benefit-title gold-text">
                {{ selectedConfig.levelName || `VIP ${selectedConfig.levelId}` }} 专属礼遇
              </div>
              <div class="benefit-req">
                晋级门槛：<span class="mono-num">{{ selectedConfig.requiredExp }}</span> 经验 · 洗码率
                <span class="mono-num">{{ formatRate(selectedConfig.washRate) }}</span>
              </div>
            </div>
            <van-tag :type="currentLevel >= selectedConfig.levelId ? 'success' : 'default'" plain round>
              {{ currentLevel >= selectedConfig.levelId ? '已达成' : '未达成' }}
            </van-tag>
          </div>

          <div class="reward-list">
            <div class="reward-row">
              <div class="reward-info">
                <div class="reward-name">升级礼金</div>
                <div class="reward-amount mono-num">{{ currencySymbol }} {{ formatMoney(selectedConfig.upgradeBonus) }}</div>
                <div class="reward-desc">首次晋级至该等级可领一次</div>
              </div>
              <van-button
                size="small"
                round
                :type="isRewardClaimable('UPGRADE', selectedConfig) ? 'primary' : 'default'"
                :plain="!isRewardClaimable('UPGRADE', selectedConfig)"
                :loading="claimingKey === `UPGRADE-${selectedConfig.levelId}`"
                :disabled="selectedConfig.upgradeClaimed || claimingKey !== ''"
                @click="handleClaimReward('UPGRADE', selectedConfig)"
              >
                {{ getRewardButtonText('UPGRADE', selectedConfig) }}
              </van-button>
            </div>

            <div class="reward-row">
              <div class="reward-info">
                <div class="reward-name">周俸禄</div>
                <div class="reward-amount mono-num">{{ currencySymbol }} {{ formatMoney(selectedConfig.weeklyBonus) }}</div>
                <div class="reward-desc">每周可领取一次对应等级周俸</div>
              </div>
              <van-button
                size="small"
                round
                :type="isRewardClaimable('WEEKLY', selectedConfig) ? 'primary' : 'default'"
                :plain="!isRewardClaimable('WEEKLY', selectedConfig)"
                :loading="claimingKey === `WEEKLY-${selectedConfig.levelId}`"
                :disabled="selectedConfig.weeklyClaimed || claimingKey !== ''"
                @click="handleClaimReward('WEEKLY', selectedConfig)"
              >
                {{ getRewardButtonText('WEEKLY', selectedConfig) }}
              </van-button>
            </div>

            <div class="reward-row">
              <div class="reward-info">
                <div class="reward-name">月俸禄</div>
                <div class="reward-amount mono-num">{{ currencySymbol }} {{ formatMoney(selectedConfig.monthlyBonus) }}</div>
                <div class="reward-desc">每月可领取一次对应等级月俸</div>
              </div>
              <van-button
                size="small"
                round
                :type="isRewardClaimable('MONTHLY', selectedConfig) ? 'primary' : 'default'"
                :plain="!isRewardClaimable('MONTHLY', selectedConfig)"
                :loading="claimingKey === `MONTHLY-${selectedConfig.levelId}`"
                :disabled="selectedConfig.monthlyClaimed || claimingKey !== ''"
                @click="handleClaimReward('MONTHLY', selectedConfig)"
              >
                {{ getRewardButtonText('MONTHLY', selectedConfig) }}
              </van-button>
            </div>
          </div>

          <div class="reward-footer">
            所有 VIP 礼金领取后实时入账主钱包，并同步增加 1x 有效打码量
          </div>
        </section>

        <!-- VIP 领奖记录 -->
        <section class="records-card gold-card">
          <div class="section-head">
            <span class="section-title">{{ t('vip.recordsTitle') }}</span>
            <span class="section-sub">{{ t('vip.recordsSub') }}</span>
          </div>

          <div v-if="loadingRecords && vipRecords.length === 0" class="records-loading">
            <van-loading size="20px" color="#d4af37">{{ t('vip.recordsLoading') }}</van-loading>
          </div>

          <van-empty
            v-else-if="vipRecords.length === 0"
            :description="t('vip.recordsEmpty')"
            image-size="56"
          />

          <div v-else class="record-list">
            <div
              v-for="(rec, idx) in vipRecords"
              :key="String(rec.id ?? rec.orderNo ?? idx)"
              class="record-item"
            >
              <div class="record-item__top">
                <div class="record-title">
                  <span>{{ formatVipRecordType(rec) }}</span>
                  <van-tag
                    v-if="(rec.levelId ?? rec.vipLevel ?? rec.levelAfter) !== undefined"
                    type="warning"
                    plain
                    round
                  >
                    VIP{{ rec.levelId ?? rec.vipLevel ?? rec.levelAfter }}
                  </van-tag>
                </div>
                <span class="record-amount mono-num gold-text">
                  +{{ currencySymbol }} {{ formatMoney(rec.rewardAmount ?? rec.amount ?? 0) }}
                </span>
              </div>
              <div class="record-item__meta mono-num">
                <span v-if="rec.orderNo || rec.sourceOrderNo">{{ rec.orderNo || rec.sourceOrderNo }}</span>
                <span>{{ formatDateTime(rec.createTime || rec.createdAt) }}</span>
              </div>
            </div>

            <div v-if="hasMoreRecords" class="load-more-wrap">
              <van-button
                size="small"
                plain
                type="primary"
                round
                :loading="loadingRecords"
                @click="loadMoreRecords"
              >
                {{ t('common.loadMore') }}
              </van-button>
            </div>
          </div>
        </section>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { growthApi } from '@/api/growth';
import type { VipLevelConfigItem, VipOverview, VipRecordItem, VipRewardType } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatMoney, toDecimal } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const router = useRouter();
const authStore = useAuthStore();
const { t } = useI18n();

const overview = ref<VipOverview | null>(null);
const loading = ref(false);
const selectedLevelId = ref<number>(0);
const claimingKey = ref('');

const vipRecords = ref<VipRecordItem[]>([]);
const recordPage = ref(1);
const recordPageSize = 10;
const recordTotal = ref(0);
const loadingRecords = ref(false);
const hasMoreRecords = computed(() => vipRecords.value.length < recordTotal.value);

const currentLevel = computed(() => overview.value?.vipLevel ?? 0);

const displayLevels = computed<VipLevelConfigItem[]>(() => {
  return [...(overview.value?.levels ?? [])].sort((a, b) => a.levelId - b.levelId);
});

const currentLevelConfig = computed(() => {
  return displayLevels.value.find((item) => item.levelId === currentLevel.value) ?? null;
});

const nextLevelConfig = computed(() => {
  return displayLevels.value.find((item) => item.levelId === currentLevel.value + 1) ?? null;
});

const vip1Config = computed(() => {
  return displayLevels.value.find((item) => item.levelId === 1) ?? nextLevelConfig.value;
});

const selectedConfig = computed(() => {
  return (
    displayLevels.value.find((item) => item.levelId === selectedLevelId.value) ??
    displayLevels.value[0] ??
    null
  );
});

const remainingExp = computed(() => {
  if (!nextLevelConfig.value) return 0;
  const diff = nextLevelConfig.value.requiredExp - (overview.value?.vipExp ?? 0);
  return diff > 0 ? diff : 0;
});

const expProgressPercent = computed(() => {
  if (!nextLevelConfig.value) return 100;
  const curExp = overview.value?.vipExp ?? 0;
  const baseExp = currentLevelConfig.value?.requiredExp ?? 0;
  const targetExp = nextLevelConfig.value.requiredExp;
  if (targetExp <= baseExp) return 100;
  const pct = ((curExp - baseExp) / (targetExp - baseExp)) * 100;
  return Math.max(0, Math.min(100, Math.round(pct)));
});

function formatRate(rate?: string | number): string {
  if (rate === undefined || rate === null || rate === '') return '0.00%';
  const raw = String(rate).trim();
  if (raw.endsWith('%')) return raw;
  const dec = toDecimal(raw);
  if (dec.gt(0) && dec.lt(0.05)) {
    return `${dec.mul(100).toFixed(2)}%`;
  }
  return `${dec.toFixed(2)}%`;
}

function getRewardAmount(type: VipRewardType, config: VipLevelConfigItem): string {
  if (type === 'UPGRADE') return config.upgradeBonus;
  if (type === 'WEEKLY') return config.weeklyBonus;
  return config.monthlyBonus;
}

function isRewardClaimed(type: VipRewardType, config: VipLevelConfigItem): boolean {
  if (type === 'UPGRADE') return Boolean(config.upgradeClaimed);
  if (type === 'WEEKLY') return Boolean(config.weeklyClaimed);
  return Boolean(config.monthlyClaimed);
}

function isRewardClaimable(type: VipRewardType, config: VipLevelConfigItem): boolean {
  if (isRewardClaimed(type, config)) return false;
  if (!toDecimal(getRewardAmount(type, config)).gt(0)) return false;
  const unlocked = config.unlocked ?? currentLevel.value >= config.levelId;
  if (type === 'UPGRADE') return unlocked;
  return unlocked && config.levelId > 0;
}

function getRewardButtonText(type: VipRewardType, config: VipLevelConfigItem): string {
  if (isRewardClaimed(type, config)) return '已领取';
  if (!toDecimal(getRewardAmount(type, config)).gt(0)) return '无礼金';
  if (currentLevel.value < config.levelId) return '未达等级';
  if (type === 'UPGRADE') return '领取升级礼金';
  if (type === 'WEEKLY') return '领取周俸禄';
  return '领取月俸禄';
}

async function fetchOverview(): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const data = await growthApi.getVipOverview();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    overview.value = data;
    if (!data.levels.some((l) => l.levelId === selectedLevelId.value)) {
      selectedLevelId.value = data.vipLevel ?? 0;
    } else if (selectedLevelId.value === 0 && data.vipLevel > 0) {
      selectedLevelId.value = data.vipLevel;
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载 VIP 成长数据失败');
  } finally {
    loading.value = false;
  }
}

async function handleClaimReward(type: VipRewardType, config: VipLevelConfigItem): Promise<void> {
  if (claimingKey.value) return;
  if (isRewardClaimed(type, config)) {
    showToast('该礼金已领取，请勿重复操作');
    return;
  }
  if (!toDecimal(getRewardAmount(type, config)).gt(0)) {
    showToast('该等级暂无此项礼金');
    return;
  }
  if (currentLevel.value < config.levelId) {
    showToast(`需达到 VIP${config.levelId} 才可领取该礼金`);
    return;
  }

  const key = `${type}-${config.levelId}`;
  claimingKey.value = key;
  try {
    const res = await growthApi.claimVipReward({
      rewardType: type,
      levelId: config.levelId,
    });
    showSuccessToast(`成功领取礼金 ${currencySymbol.value} ${formatMoney(res.amount)}`);
    await Promise.all([fetchOverview(), fetchVipRecords(1, false)]);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '领取 VIP 礼金失败');
  } finally {
    claimingKey.value = '';
  }
}

function formatVipRecordType(rec: VipRecordItem): string {
  const type = String(rec.rewardType || rec.sourceType || '').toUpperCase();
  if (type === 'UPGRADE') return t('vip.rewardUpgrade');
  if (type === 'WEEKLY') return t('vip.rewardWeekly');
  if (type === 'MONTHLY') return t('vip.rewardMonthly');
  return t('vip.rewardDefault');
}

async function fetchVipRecords(targetPage: number, append: boolean): Promise<void> {
  if (loadingRecords.value) return;
  loadingRecords.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const res = await growthApi.getVipRecords({ page: targetPage, size: recordPageSize });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    if (Array.isArray(res)) {
      vipRecords.value = res;
      recordTotal.value = res.length;
      recordPage.value = 1;
    } else {
      const list = res.records ?? res.list ?? res.items ?? [];
      vipRecords.value = append ? [...vipRecords.value, ...list] : list;
      recordTotal.value = typeof res.total === 'number' ? res.total : list.length;
      recordPage.value = res.page ?? res.pageNo ?? targetPage;
    }
  } catch {
    // 领奖记录加载失败时保持页面主体可用
  } finally {
    loadingRecords.value = false;
  }
}

async function loadMoreRecords(): Promise<void> {
  if (!hasMoreRecords.value || loadingRecords.value) return;
  await fetchVipRecords(recordPage.value + 1, true);
}

onMounted(() => {
  void fetchOverview();
  void fetchVipRecords(1, false);
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 32px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.loading-box {
  display: flex;
  justify-content: center;
  padding: 48px 0;
}

.vip-hero {
  background: var(--gold-card-gradient);
}

.vip1-boost-card {
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
}

.vip1-boost-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 12px;
}

.vip1-boost-title {
  font-size: 16px;
  font-weight: 800;
}

.vip1-boost-sub {
  margin-top: 3px;
  font-size: 11px;
  color: var(--text-secondary);
}

.vip1-compare-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 12px;
}

.compare-cell {
  padding: 10px 6px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  text-align: center;
}

.compare-label {
  font-size: 11px;
  color: var(--text-secondary);
}

.compare-vip1 {
  margin-top: 4px;
  font-size: 16px;
  font-weight: 800;
}

.compare-vip0 {
  margin-top: 2px;
  font-size: 10px;
  color: var(--text-muted);
  text-decoration: line-through;
}

.vip1-sprint-btn {
  font-weight: 700;
}

.hero-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}

.vip-badge-box {
  display: flex;
  align-items: center;
  gap: 10px;
}

.vip-crown {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: var(--gold-gradient);
  color: #151006;
  font-size: 22px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.vip-current {
  font-size: 20px;
  font-weight: 800;
}

.vip-wash-tag {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-secondary);
}

.exp-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  font-size: 12px;
  margin-bottom: 8px;
}

.exp-label {
  color: var(--text-secondary);
}

.exp-value {
  font-weight: 700;
  color: var(--gold-light);
}

.progress-track {
  height: 8px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.08);
  overflow: hidden;
  margin-bottom: 10px;
}

.progress-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--gold-gradient);
  transition: width 0.3s ease;
}

.exp-hint {
  font-size: 11px;
  color: var(--text-muted);
  line-height: 1.5;
}

.gold-highlight {
  color: var(--gold-light);
  font-weight: 600;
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

.level-tabs {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.level-pill {
  flex-shrink: 0;
  padding: 6px 14px;
  border-radius: 999px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.level-pill.is-reached {
  border-color: rgba(212, 175, 55, 0.35);
  color: var(--text-primary);
}

.level-pill.is-active {
  background: var(--gold-gradient);
  border-color: var(--gold-primary);
  color: #161106;
}

.benefit-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border-subtle);
}

.benefit-title {
  font-size: 16px;
  font-weight: 700;
}

.benefit-req {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}

.reward-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 12px;
}

.reward-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.reward-info {
  min-width: 0;
}

.reward-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.reward-amount {
  margin-top: 2px;
  font-size: 18px;
  font-weight: 800;
  color: var(--gold-light);
}

.reward-desc {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.reward-footer {
  margin-top: 12px;
  font-size: 11px;
  color: var(--text-muted);
  text-align: center;
}

.records-loading {
  display: flex;
  justify-content: center;
  padding: 24px 0;
}

.record-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.record-item {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.record-item__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.record-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.record-amount {
  font-size: 15px;
  font-weight: 700;
}

.record-item__meta {
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
  color: var(--text-muted);
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding-top: 6px;
}
</style>
