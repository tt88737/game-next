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
          <div class="stat-value mono-num is-highlight">{{ currencySymbol }} {{ formatMoney(todayTeamDeposit) }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.todayTeamBet') }}</div>
          <div class="stat-value mono-num is-highlight">{{ currencySymbol }} {{ formatMoney(todayTeamBet) }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.pendingRebate') }}</div>
          <div class="stat-value mono-num is-highlight">{{ currencySymbol }} {{ formatMoney(overview?.pendingRebate) }}</div>
        </div>
        <div class="stat-card gold-card">
          <div class="stat-label">{{ t('promotion.totalClaimedRebate') }}</div>
          <div class="stat-value mono-num">{{ currencySymbol }} {{ formatMoney(overview?.totalClaimedRebate) }}</div>
        </div>
      </section>

      <!-- 领取返佣 -->
      <section class="claim-card gold-card">
        <div class="claim-card__info">
          <div>
            <div class="claim-title">{{ t('promotion.claimableTitle') }}</div>
            <div class="claim-amount mono-num gold-text">
              {{ currencySymbol }} {{ formatMoney(overview?.pendingRebate) }}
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

      <!-- 专属导师/客服入口（受 agentMentor 配置控制） -->
      <section v-if="showAgentMentorEntry" class="mentor-banner gold-card">
        <div class="mentor-banner__info">
          <span class="mentor-badge">{{ t('promotion.agentMentorBadge') }}</span>
          <span class="mentor-title">{{ agentMentorLabel }}</span>
        </div>
        <van-button
          size="small"
          round
          type="primary"
          @click="handleOpenAgentMentor"
        >
          {{ t('promotion.agentMentorAction') }}
        </van-button>
      </section>

      <!-- Spec 45：团队合伙人阶梯进度 -->
      <section class="partner-card gold-card">
        <div class="partner-head">
          <div>
            <div class="section-title">{{ t('promotion.partnerTitle') }}</div>
            <div class="partner-sub">
              {{ currentPartnerTierText }}
            </div>
          </div>
          <van-button
            size="small"
            round
            :type="agentAppStatus === 'PENDING' ? 'warning' : agentAppStatus === 'APPROVED' ? 'success' : 'primary'"
            :plain="agentAppStatus === 'PENDING' || agentAppStatus === 'APPROVED'"
            @click="openAgentApplyPopup"
          >
            {{ agentApplyBtnText }}
          </van-button>
        </div>

        <div v-if="agentAppStatus" class="agent-app-banner" :class="`is-${agentAppStatus.toLowerCase()}`">
          <div class="agent-app-banner__row">
            <span class="agent-app-banner__label">{{ t('promotion.agentAppStatusLabel') }}</span>
            <van-tag :type="agentAppTagType" round plain>{{ agentAppStatusLabel }}</van-tag>
          </div>
          <div v-if="latestAgentApp?.auditRemark" class="agent-app-banner__remark">
            {{ t('selfService.auditRemarkPrefix') }}{{ latestAgentApp.auditRemark }}
          </div>
        </div>

        <div class="partner-summary">
          <div class="partner-summary__item">
            <span class="partner-summary__label">{{ t('promotion.activeDirectMembers') }}</span>
            <span class="partner-summary__val mono-num gold-text">{{ partnerActiveMembers }}</span>
          </div>
          <div class="partner-summary__divider" />
          <div class="partner-summary__item">
            <span class="partner-summary__label">{{ t('promotion.teamValidBet') }}</span>
            <span class="partner-summary__val mono-num gold-text">{{ currencySymbol }} {{ formatMoney(partnerTeamBet) }}</span>
          </div>
        </div>

        <div v-if="loadingPartner && partnerTiers.length === 0" class="loading-box">
          <van-loading size="20px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
        </div>

        <div v-else class="partner-tiers">
          <div
            v-for="(tier, idx) in displayPartnerTiers"
            :key="String(tier.id ?? tier.tierName ?? idx)"
            class="partner-tier-item"
            :class="[
              `tier-style-${idx % 3}`,
              { 'is-achieved': isTierAchieved(tier) },
            ]"
          >
            <div class="partner-tier__top">
              <div class="partner-tier__title-wrap">
                <span class="tier-medal">{{ getTierMedal(idx) }}</span>
                <span class="partner-tier__name">{{ tier.tierName }}</span>
                <van-tag v-if="isTierAchieved(tier)" type="success" round>{{ t('promotion.achievedTag') }}</van-tag>
                <van-tag v-else type="default" plain round>{{ t('promotion.inProgressTag') }}</van-tag>
              </div>
              <span class="partner-tier__bonus mono-num">
                {{ t('promotion.tierBonusPrefix', { symbol: currencySymbol, amount: formatMoney(tier.bonusAmount) }) }}
              </span>
            </div>

            <div class="partner-progress-row">
              <div class="partner-progress-meta">
                <span>{{ t('promotion.activeDirectMembers') }}</span>
                <span class="mono-num">
                  {{ partnerActiveMembers }} / {{ tier.minActiveMembers }}
                </span>
              </div>
              <div class="partner-bar-track">
                <div
                  class="partner-bar-fill is-gold"
                  :style="{ width: `${calcProgressPct(partnerActiveMembers, tier.minActiveMembers)}%` }"
                />
              </div>
            </div>

            <div class="partner-progress-row">
              <div class="partner-progress-meta">
                <span>{{ t('promotion.teamValidBet') }}</span>
                <span class="mono-num">
                  {{ currencySymbol }}{{ formatMoney(partnerTeamBet) }} / {{ currencySymbol }}{{ formatMoney(tier.minTeamBet) }}
                </span>
              </div>
              <div class="partner-bar-track">
                <div
                  class="partner-bar-fill is-emerald"
                  :style="{ width: `${calcProgressPct(partnerTeamBet, tier.minTeamBet)}%` }"
                />
              </div>
            </div>
          </div>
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
                <div class="poster-btn-group">
                  <van-button
                    size="small"
                    round
                    plain
                    type="warning"
                    :disabled="!overview?.inviteCode"
                    @click="openCanvasPosterPopup"
                  >
                    {{ t('promotion.qrPosterBtn') }}
                  </van-button>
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

        <div class="gift-rule-notice">
          <div>• {{ t('promotion.giftRuleLine1') }}</div>
          <div>• {{ t('promotion.giftRuleLine2') }}</div>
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
              <span>{{ currencySymbol }} {{ formatMoney(getGiftCodeTotalAmount(gc)) }}</span>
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
            :class="{ 'is-active': filterMode === 'all' }"
            @click="switchTeamFilter('all')"
          >
            {{ t('promotion.filterAll') }}
          </button>
          <button
            type="button"
            class="filter-pill tap-press"
            :class="{ 'is-active': filterMode === 'direct' }"
            @click="switchTeamFilter('direct')"
          >
            {{ t('promotion.filterDirect') }}
          </button>
          <button
            type="button"
            class="filter-pill tap-press"
            :class="{ 'is-active': filterMode === 'unrecharged' }"
            @click="switchTeamFilter('unrecharged')"
          >
            {{ t('promotion.filterUnrecharged') }}
          </button>
          <button
            type="button"
            class="filter-pill tap-press"
            :class="{ 'is-active': filterMode === 'first_recharged' }"
            @click="switchTeamFilter('first_recharged')"
          >
            {{ t('promotion.filterFirstRecharged') }}
          </button>
          <button
            type="button"
            class="filter-pill tap-press"
            :class="{ 'is-active': filterMode === 'inactive_7d' }"
            @click="switchTeamFilter('inactive_7d')"
          >
            {{ t('promotion.filterInactive7d') }}
          </button>
        </div>

        <div v-if="loadingTeam && teamRecords.length === 0" class="loading-box">
          <van-loading size="22px" color="var(--gold-primary)">{{ t('promotion.loadingTeam') }}</van-loading>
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
                <van-tag v-if="member.firstRecharged" type="success" plain round>
                  {{ t('promotion.firstRechargedTag') }}
                </van-tag>
              </div>
              <van-tag :type="member.level === 1 ? 'warning' : 'default'" plain round>
                L{{ member.level }} {{ member.level === 1 ? t('promotion.directTag') : t('promotion.teamTag') }}
              </van-tag>
            </div>

            <div class="team-metrics">
              <div class="metric-cell">
                <span class="metric-label">{{ t('promotion.depositLabel') }}</span>
                <span class="metric-val mono-num">{{ currencySymbol }} {{ formatMoney(member.totalDeposit) }}</span>
              </div>
              <div class="metric-cell">
                <span class="metric-label">{{ t('promotion.betLabel') }}</span>
                <span class="metric-val mono-num">{{ currencySymbol }} {{ formatMoney(member.totalBet) }}</span>
              </div>
            </div>

            <div class="team-item__time">
              <span>{{ t('promotion.joinTimeLabel') }}{{ formatDateTime(member.createdAt) }}</span>
              <span v-if="member.lastLoginTime" class="team-item__last-login">
                {{ t('promotion.lastLoginLabel') }}{{ formatDateTime(member.lastLoginTime) }}
              </span>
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
                +{{ currencySymbol }} {{ formatMoney(rec.rebateAmount ?? rec.amount ?? 0) }}
              </span>
            </div>

            <div class="team-metrics">
              <div class="metric-cell">
                <span class="metric-label">{{ t('promotion.rebateBetLabel') }}</span>
                <span class="metric-val mono-num">{{ currencySymbol }} {{ formatMoney(rec.betAmount) }}</span>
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

    <!-- Canvas 专属二维码裂变海报弹窗 -->
    <van-popup
      v-model:show="canvasPosterVisible"
      round
      closeable
      class="canvas-poster-popup"
    >
      <div class="canvas-poster-sheet">
        <div class="canvas-poster-title gold-text">{{ t('promotion.canvasPosterTitle') }}</div>
        <div class="canvas-poster-sub">{{ t('promotion.canvasPosterSub') }}</div>

        <div class="canvas-preview-wrap">
          <canvas ref="posterCanvasRef" class="poster-canvas" width="600" height="880" />
          <img v-if="posterDataUrl" :src="posterDataUrl" :alt="t('promotion.canvasPosterTitle')" class="poster-preview-img" />
        </div>

        <div class="canvas-poster-actions">
          <van-button round block plain type="warning" @click="copyInviteLink">
            {{ t('promotion.copyLink') }}
          </van-button>
          <van-button round block type="primary" @click="saveCanvasPoster">
            {{ t('promotion.savePosterBtn') }}
          </van-button>
        </div>
      </div>
    </van-popup>

    <!-- Spec 45：申请成为高级代理弹窗 -->
    <van-popup
      v-model:show="agentApplyVisible"
      round
      closeable
      position="bottom"
      class="agent-apply-popup"
    >
      <div class="agent-apply-sheet">
        <div class="agent-apply-title gold-text">{{ t('promotion.agentApplyTitle') }}</div>
        <div class="agent-apply-sub">
          {{ t('promotion.agentApplySub') }}
        </div>

        <div class="agent-apply-benefits">
          <div class="benefit-chip">{{ t('promotion.agentBenefit1') }}</div>
          <div class="benefit-chip">{{ t('promotion.agentBenefit2') }}</div>
          <div class="benefit-chip">{{ t('promotion.agentBenefit3') }}</div>
        </div>

        <van-form class="agent-apply-form" @submit="handleSubmitAgentApply">
          <van-cell-group inset class="agent-apply-group">
            <van-field
              v-model.trim="agentApplyForm.contactInfo"
              name="contactInfo"
              :label="t('promotion.contactLabel')"
              maxlength="128"
              clearable
              :placeholder="t('promotion.contactPlaceholder')"
              :rules="[{ required: true, message: t('promotion.contactPlaceholder') }]"
            />
            <van-field
              v-model.trim="agentApplyForm.promoPlan"
              name="promoPlan"
              :label="t('promotion.promoPlanLabel')"
              type="textarea"
              rows="4"
              autosize
              maxlength="500"
              show-word-limit
              :placeholder="t('promotion.promoPlanPlaceholder')"
              :rules="[{ required: true, message: t('promotion.promoPlanPlaceholder') }]"
            />
          </van-cell-group>

          <div class="agent-apply-actions">
            <van-button
              round
              block
              type="primary"
              native-type="submit"
              :loading="submittingAgentApply"
              :disabled="submittingAgentApply || agentAppStatus === 'PENDING' || agentAppStatus === 'APPROVED'"
              :loading-text="t('promotion.submittingAudit')"
            >
              {{
                agentAppStatus === 'PENDING'
                  ? t('promotion.agentStatusPendingBtn')
                  : agentAppStatus === 'APPROVED'
                    ? t('promotion.agentStatusApprovedBtn')
                    : t('promotion.agentSubmitBtn')
              }}
            </van-button>
          </div>
        </van-form>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, nextTick, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { growthApi } from '@/api/growth';
import type {
  AgentApplicationInfo,
  AgentGiftCodeItem,
  PartnerProgressResp,
  PartnerTierItem,
  PromotionOverview,
  RebateRecordItem,
  SharePosterItem,
  TeamSubordinateFilter,
  TeamSubordinateItem,
} from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';
import { formatMoney, toDecimal } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { openExternalUrl } from '@/utils/externalUrl';
import { ApiError } from '@/utils/http';
import { generateQrMatrix } from '@/utils/qrcode';

const router = useRouter();
const authStore = useAuthStore();
const { siteName, agentMentor, refreshPublicConfig } = usePublicConfig();
const { t } = useI18n();

const showAgentMentorEntry = computed(
  () => Boolean(agentMentor.value.enabled && agentMentor.value.url),
);
const agentMentorLabel = computed(
  () => agentMentor.value.label || t('promotion.agentMentorDefaultLabel'),
);

async function handleOpenAgentMentor(): Promise<void> {
  const url = agentMentor.value.url;
  if (!url) return;
  void hapticLight();
  const opened = await openExternalUrl(url);
  if (!opened) {
    showToast(t('promotion.agentMentorOpenFail'));
  }
}

const overview = ref<PromotionOverview | null>(null);
const loadingOverview = ref(false);
const claiming = ref(false);

const todayTeamDeposit = ref<string | number>('0');
const todayTeamBet = ref<string | number>('0');
const teamRecords = ref<TeamSubordinateItem[]>([]);
const teamPage = ref(1);
const teamPageSize = 10;
const teamTotal = ref(0);
type TeamFilterMode = 'all' | 'direct' | 'unrecharged' | 'first_recharged' | 'inactive_7d';

const TEAM_FILTER_MAP: Record<TeamFilterMode, TeamSubordinateFilter> = {
  all: 'ALL',
  direct: 'DIRECT',
  unrecharged: 'PENDING_FIRST_RECHARGE',
  first_recharged: 'FIRST_RECHARGED',
  inactive_7d: 'INACTIVE_7D',
};

const filterMode = ref<TeamFilterMode>('all');
const loadingTeam = ref(false);

const canvasPosterVisible = ref(false);
const posterCanvasRef = ref<HTMLCanvasElement | null>(null);
const posterDataUrl = ref('');

const posters = ref<SharePosterItem[]>([]);
const failedPosterImages = ref<Record<string, boolean>>({});

const agentGiftCodes = ref<AgentGiftCodeItem[]>([]);
const loadingGiftCodes = ref(false);
const creatingGiftCode = ref(false);
const giftCodeForm = reactive({
  totalAmount: '',
  maxCount: '',
});

// Spec 45：团队合伙人阶梯进度 & 申请高级代理
const DEFAULT_PARTNER_TIERS: PartnerTierItem[] = [
  { id: 1, tierName: '青铜合伙人', minActiveMembers: 3, minTeamBet: 5000, bonusAmount: 88, sortOrder: 1 },
  { id: 2, tierName: '白银合伙人', minActiveMembers: 10, minTeamBet: 30000, bonusAmount: 388, sortOrder: 2 },
  { id: 3, tierName: '黄金合伙人', minActiveMembers: 30, minTeamBet: 100000, bonusAmount: 1288, sortOrder: 3 },
];
const partnerProgress = ref<PartnerProgressResp | null>(null);
const loadingPartner = ref(false);
const agentApplyVisible = ref(false);
const submittingAgentApply = ref(false);
const agentApplyForm = reactive({
  contactInfo: '',
  promoPlan: '',
});

const partnerActiveMembers = computed(() =>
  Number(partnerProgress.value?.activeMembers ?? partnerProgress.value?.directActiveCount ?? 0),
);
const partnerTeamBet = computed(() =>
  String(partnerProgress.value?.teamBet ?? partnerProgress.value?.teamValidBet ?? '0'),
);
const partnerTiers = computed<PartnerTierItem[]>(() => {
  const raw = partnerProgress.value?.tiers ?? partnerProgress.value?.list;
  return Array.isArray(raw) ? raw : [];
});
const displayPartnerTiers = computed<PartnerTierItem[]>(() =>
  partnerTiers.value.length > 0 ? partnerTiers.value : DEFAULT_PARTNER_TIERS,
);
const latestAgentApp = computed<AgentApplicationInfo | null>(
  () => partnerProgress.value?.latestApplication ?? partnerProgress.value?.application ?? null,
);
const agentAppStatus = computed<string>(() => {
  const raw = latestAgentApp.value?.status ?? partnerProgress.value?.applicationStatus ?? '';
  return String(raw || '').toUpperCase();
});
const agentAppStatusLabel = computed(() => {
  if (agentAppStatus.value === 'PENDING') return '审核中';
  if (agentAppStatus.value === 'APPROVED') return '已通过';
  if (agentAppStatus.value === 'REJECTED') return '已驳回';
  return agentAppStatus.value;
});
const agentAppTagType = computed(() => {
  if (agentAppStatus.value === 'APPROVED') return 'success';
  if (agentAppStatus.value === 'REJECTED') return 'danger';
  return 'warning';
});
const agentApplyBtnText = computed(() => {
  if (agentAppStatus.value === 'PENDING') return '代理审核中';
  if (agentAppStatus.value === 'APPROVED') return '已是高级代理';
  if (agentAppStatus.value === 'REJECTED') return '重新申请代理';
  return '申请成为高级代理';
});
const currentPartnerTierText = computed(() => {
  if (partnerProgress.value?.currentTierName) {
    return `当前等级：${partnerProgress.value.currentTierName}`;
  }
  const achieved = displayPartnerTiers.value.filter((tier) => isTierAchieved(tier));
  if (achieved.length > 0) {
    return `当前已达成：${achieved[achieved.length - 1].tierName}`;
  }
  return '发展直属活跃会员达标即可领阶梯奖金';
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
    const levelParam = filterMode.value === 'direct' ? 1 : '';
    const onlyUnrecharged = filterMode.value === 'unrecharged';
    const filterParam = TEAM_FILTER_MAP[filterMode.value];
    const res = await growthApi.getTeamSubordinates({
      level: levelParam,
      onlyUnrecharged,
      filter: filterParam,
      page: targetPage,
      size: teamPageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;

    todayTeamDeposit.value = res.todayTeamDeposit ?? res.todayDeposit ?? '0';
    todayTeamBet.value = res.todayTeamBet ?? res.todayBet ?? '0';

    const rawList = Array.isArray(res.records)
      ? res.records
      : Array.isArray(res.list)
        ? res.list
        : [];
    let list = rawList;
    if (onlyUnrecharged) {
      list = rawList.filter((m) =>
        m.firstRecharged !== undefined ? !m.firstRecharged : Number(m.totalDeposit ?? 0) <= 0,
      );
    } else if (filterMode.value === 'first_recharged') {
      list = rawList.filter((m) =>
        m.firstRecharged !== undefined ? Boolean(m.firstRecharged) : Number(m.totalDeposit ?? 0) > 0,
      );
    }
    teamPage.value = res.page ?? targetPage;
    teamTotal.value =
      list.length !== rawList.length
        ? list.length
        : typeof res.total === 'number'
          ? res.total
          : list.length;
    teamRecords.value = append ? [...teamRecords.value, ...list] : list;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingTeam.value = false;
  }
}

async function switchTeamFilter(nextMode: TeamFilterMode): Promise<void> {
  if (filterMode.value === nextMode) return;
  void hapticLight();
  filterMode.value = nextMode;
  await fetchSubordinates(1, false);
}

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
): void {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.lineTo(x + w - r, y);
  ctx.quadraticCurveTo(x + w, y, x + w, y + r);
  ctx.lineTo(x + w, y + h - r);
  ctx.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  ctx.lineTo(x + r, y + h);
  ctx.quadraticCurveTo(x, y + h, x, y + h - r);
  ctx.lineTo(x, y + r);
  ctx.quadraticCurveTo(x, y, x + r, y);
  ctx.closePath();
}

function renderCanvasPoster(): void {
  const canvas = posterCanvasRef.value;
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;

  const W = canvas.width;
  const H = canvas.height;

  // 背景黑金渐变
  const bgGrad = ctx.createLinearGradient(0, 0, W, H);
  bgGrad.addColorStop(0, '#1e1911');
  bgGrad.addColorStop(0.5, '#12151f');
  bgGrad.addColorStop(1, '#090b10');
  ctx.fillStyle = bgGrad;
  ctx.fillRect(0, 0, W, H);

  // 金色外框
  ctx.strokeStyle = 'rgba(212, 175, 55, 0.55)';
  ctx.lineWidth = 4;
  drawRoundedRect(ctx, 22, 22, W - 44, H - 44, 24);
  ctx.stroke();

  // 品牌标题
  ctx.fillStyle = '#f4dc8f';
  ctx.font = 'bold 34px "PingFang SC", Arial, sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText(`♛ ${siteName.value || '皇冠黑金'}`, W / 2, 92);

  ctx.fillStyle = '#ffffff';
  ctx.font = 'bold 30px "PingFang SC", Arial, sans-serif';
  ctx.fillText('诚邀合伙人 · 尊享六级返佣', W / 2, 148);

  ctx.fillStyle = '#b9c0d4';
  ctx.font = '20px "PingFang SC", Arial, sans-serif';
  ctx.fillText('首充即送 100% 专属福利金 · 实时结算', W / 2, 188);

  // 白色二维码容器
  const qrCardSize = 360;
  const qrCardX = (W - qrCardSize) / 2;
  const qrCardY = 232;
  ctx.fillStyle = '#ffffff';
  drawRoundedRect(ctx, qrCardX, qrCardY, qrCardSize, qrCardSize, 20);
  ctx.fill();

  try {
    const matrix = generateQrMatrix(inviteLink.value);
    const modCount = matrix.length;
    const quietZone = 24;
    const drawArea = qrCardSize - quietZone * 2;
    const cellSize = drawArea / modCount;
    ctx.fillStyle = '#0d0f14';
    for (let r = 0; r < modCount; r++) {
      for (let c = 0; c < modCount; c++) {
        if (matrix[r][c]) {
          ctx.fillRect(
            qrCardX + quietZone + c * cellSize,
            qrCardY + quietZone + r * cellSize,
            Math.ceil(cellSize),
            Math.ceil(cellSize),
          );
        }
      }
    }
  } catch {
    ctx.fillStyle = '#333333';
    ctx.font = '18px Arial, sans-serif';
    ctx.fillText('二维码生成失败', W / 2, qrCardY + qrCardSize / 2);
  }

  // 邀请码卡片
  ctx.fillStyle = 'rgba(212, 175, 55, 0.14)';
  drawRoundedRect(ctx, 72, 632, W - 144, 118, 16);
  ctx.fill();
  ctx.strokeStyle = 'rgba(212, 175, 55, 0.45)';
  ctx.lineWidth = 2;
  ctx.stroke();

  ctx.fillStyle = '#b9c0d4';
  ctx.font = '20px "PingFang SC", Arial, sans-serif';
  ctx.fillText('专属邀请码', W / 2, 672);

  ctx.fillStyle = '#f4dc8f';
  ctx.font = 'bold 42px monospace';
  ctx.fillText(overview.value?.inviteCode || '--', W / 2, 724);

  ctx.fillStyle = '#8b93a7';
  ctx.font = '18px "PingFang SC", Arial, sans-serif';
  ctx.fillText('长按或扫码注册 · 自动锁定团队返佣关系', W / 2, 804);

  posterDataUrl.value = canvas.toDataURL('image/png');
}

async function openCanvasPosterPopup(): Promise<void> {
  void hapticLight();
  canvasPosterVisible.value = true;
  await nextTick();
  renderCanvasPoster();
}

function saveCanvasPoster(): void {
  if (!posterDataUrl.value) {
    renderCanvasPoster();
  }
  if (!posterDataUrl.value) {
    showToast('海报生成失败，请重试');
    return;
  }
  const link = document.createElement('a');
  link.href = posterDataUrl.value;
  link.download = `invite-poster-${overview.value?.inviteCode || 'vip'}.png`;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  showSuccessToast('海报已生成并开始下载，如未自动保存请长按海报图片');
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

function getTierMedal(idx: number): string {
  if (idx === 0) return '🥉';
  if (idx === 1) return '🥈';
  if (idx === 2) return '🥇';
  return '👑';
}

function calcProgressPct(current: string | number, target: string | number): number {
  const targetDec = toDecimal(target);
  if (!targetDec.gt(0)) return 100;
  const pct = toDecimal(current).div(targetDec).mul(100).toNumber();
  return Math.max(0, Math.min(100, Math.round(pct)));
}

function isTierAchieved(tier: PartnerTierItem): boolean {
  if (tier.achieved === true) return true;
  return (
    partnerActiveMembers.value >= Number(tier.minActiveMembers ?? 0) &&
    toDecimal(partnerTeamBet.value).gte(toDecimal(tier.minTeamBet ?? 0))
  );
}

async function fetchPartnerProgress(): Promise<void> {
  if (loadingPartner.value) return;
  loadingPartner.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const res = await growthApi.getPartnerProgress();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    partnerProgress.value = res ?? null;
  } catch {
    // 合伙人进度接口暂不可用时保持默认 3 档阶梯展示，不影响推广页主流程
    partnerProgress.value = partnerProgress.value ?? null;
  } finally {
    loadingPartner.value = false;
  }
}

function openAgentApplyPopup(): void {
  void hapticLight();
  if (latestAgentApp.value?.contactInfo && !agentApplyForm.contactInfo) {
    agentApplyForm.contactInfo = latestAgentApp.value.contactInfo;
  }
  if (latestAgentApp.value?.promoPlan && !agentApplyForm.promoPlan) {
    agentApplyForm.promoPlan = latestAgentApp.value.promoPlan;
  }
  agentApplyVisible.value = true;
}

async function handleSubmitAgentApply(): Promise<void> {
  if (submittingAgentApply.value) return;
  if (!agentApplyForm.contactInfo) {
    showToast('请填写联系方式');
    return;
  }
  if (!agentApplyForm.promoPlan) {
    showToast('请填写推广渠道与计划说明');
    return;
  }
  submittingAgentApply.value = true;
  try {
    await growthApi.applyAgent({
      contactInfo: agentApplyForm.contactInfo,
      promoPlan: agentApplyForm.promoPlan,
    });
    showSuccessToast('高级代理申请已提交，请耐心等待运营审核');
    agentApplyVisible.value = false;
    await fetchPartnerProgress();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    submittingAgentApply.value = false;
  }
}

async function refreshAll(): Promise<void> {
  await Promise.all([
    refreshPublicConfig(),
    fetchOverview(),
    fetchPartnerProgress(),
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
  background: var(--gold-card-gradient);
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
  flex-wrap: wrap;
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
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px;
}

.team-item__last-login {
  color: var(--text-secondary);
}

.mentor-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 14px;
  background: var(--gold-card-gradient);
  border-color: var(--border-gold);
}

.mentor-banner__info {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.mentor-badge {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  flex-shrink: 0;
}

.mentor-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.35;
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

.poster-btn-group {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.gift-rule-notice {
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(212, 175, 55, 0.08);
  border: 1px solid rgba(212, 175, 55, 0.24);
  font-size: 12px;
  line-height: 1.55;
  color: var(--text-secondary);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.canvas-poster-popup {
  width: min(92vw, 380px);
  background: var(--bg-card);
  border: 1px solid rgba(212, 175, 55, 0.35);
}

.canvas-poster-sheet {
  padding: 18px 16px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.canvas-poster-title {
  font-size: 16px;
  font-weight: 800;
}

.canvas-poster-sub {
  font-size: 12px;
  color: var(--text-secondary);
}

.canvas-preview-wrap {
  width: 100%;
  max-width: 260px;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid rgba(212, 175, 55, 0.3);
}

.poster-canvas {
  display: none;
}

.poster-preview-img {
  display: block;
  width: 100%;
  height: auto;
}

.canvas-poster-actions {
  width: 100%;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 4px;
}

/* Spec 45：团队合伙人阶梯进度与高级代理申请 */
.partner-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.partner-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.partner-sub {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.agent-app-banner {
  padding: 8px 12px;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: rgba(255, 255, 255, 0.03);
  font-size: 12px;
}

.agent-app-banner.is-pending {
  border-color: rgba(234, 179, 8, 0.35);
  background: rgba(234, 179, 8, 0.08);
}

.agent-app-banner.is-approved {
  border-color: rgba(46, 189, 133, 0.35);
  background: rgba(46, 189, 133, 0.08);
}

.agent-app-banner.is-rejected {
  border-color: rgba(229, 83, 83, 0.35);
  background: rgba(229, 83, 83, 0.08);
}

.agent-app-banner__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.agent-app-banner__label {
  color: var(--text-secondary);
}

.agent-app-banner__remark {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.partner-summary {
  display: flex;
  align-items: center;
  justify-content: space-around;
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(212, 175, 55, 0.07);
  border: 1px solid rgba(212, 175, 55, 0.22);
}

.partner-summary__item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}

.partner-summary__label {
  font-size: 11px;
  color: var(--text-secondary);
}

.partner-summary__val {
  font-size: 15px;
  font-weight: 700;
}

.partner-summary__divider {
  width: 1px;
  height: 28px;
  background: rgba(212, 175, 55, 0.2);
}

.partner-tiers {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.partner-tier-item {
  padding: 11px 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.025);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.partner-tier-item.tier-style-0 {
  border-color: rgba(205, 127, 50, 0.3);
}

.partner-tier-item.tier-style-1 {
  border-color: rgba(192, 192, 192, 0.3);
}

.partner-tier-item.tier-style-2 {
  border-color: rgba(212, 175, 55, 0.38);
  background: var(--gold-card-gradient);
}

.partner-tier-item.is-achieved {
  box-shadow: 0 0 0 1px rgba(46, 189, 133, 0.35);
}

.partner-tier__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.partner-tier__title-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
}

.tier-medal {
  font-size: 16px;
  line-height: 1;
}

.partner-tier__name {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.partner-tier__bonus {
  font-size: 13px;
  font-weight: 700;
  color: var(--gold-light);
}

.partner-progress-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.partner-progress-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  color: var(--text-secondary);
}

.partner-bar-track {
  width: 100%;
  height: 6px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.08);
  overflow: hidden;
}

.partner-bar-fill {
  height: 100%;
  border-radius: 999px;
  transition: width 0.35s ease;
}

.partner-bar-fill.is-gold {
  background: linear-gradient(90deg, #f4dc8f 0%, #d4af37 100%);
}

.partner-bar-fill.is-emerald {
  background: linear-gradient(90deg, #5be0a8 0%, #2ebd85 100%);
}

.agent-apply-popup {
  background: var(--bg-card);
  border-top: 1px solid rgba(212, 175, 55, 0.35);
}

.agent-apply-sheet {
  padding: 20px 16px calc(24px + var(--safe-bottom));
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.agent-apply-title {
  font-size: 18px;
  font-weight: 800;
}

.agent-apply-sub {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.agent-apply-benefits {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.benefit-chip {
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.12);
  border: 1px solid rgba(212, 175, 55, 0.28);
}

.agent-apply-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.agent-apply-group {
  margin: 0 !important;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
}

.agent-apply-actions {
  margin-top: 2px;
}
</style>
