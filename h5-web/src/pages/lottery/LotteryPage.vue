<template>
  <div class="lottery-page">
    <van-nav-bar
      title="自研极速彩票"
      left-text="大厅"
      left-arrow
      fixed
      placeholder
      @click-left="router.push('/home')"
    >
      <template #right>
        <button type="button" class="nav-balance mono-num" @click="refreshWallet">
          {{ currencySymbol }}{{ formatMoney(wallet?.balance) }}
        </button>
      </template>
    </van-nav-bar>

    <!-- 吸顶头部：彩种切换 + 周期房间 + 期号倒计时（置于 pull-refresh 外部，避免 __track 的 transform 破坏 sticky） -->
    <div v-if="!initialLoading" class="lottery-sticky-header">
      <!-- 彩种切换 -->
      <div class="kind-tabs no-scrollbar">
        <button
          v-for="item in LOTTERY_GAMES"
          :key="item.gameKind"
          type="button"
          class="kind-tab tap-press"
          :class="{ 'is-active': activeGameKind === item.gameKind }"
          @click="switchGameKind(item.gameKind)"
        >
          {{ item.gameKind === 'DRAGON_TIGER' ? t('lottery.dragonTigerLabel') : item.label }}
        </button>
      </div>

      <!-- 周期房间切换（全宽无遮挡） -->
      <div class="room-bar no-scrollbar">
        <button
          v-for="room in currentGameMeta.rooms"
          :key="room.roomCode"
          type="button"
          class="room-pill tap-press"
          :class="{ 'is-active': activeRoomCode === room.roomCode }"
          @click="switchRoom(room.roomCode)"
        >
          {{ room.label }}
        </button>
      </div>

      <!-- 期号与倒计时卡片 -->
      <section class="issue-card">
        <div class="issue-card__left">
          <div class="issue-label">
            <span>{{ currentGameMeta.label }} · {{ currentRoomLabel }}</span>
            <van-tag v-if="isClosed" type="danger" round>已封盘</van-tag>
            <van-tag v-else type="success" round>开盘中</van-tag>
          </div>
          <div class="issue-no mono-num">{{ currentIssue?.issueNo || '加载期号中...' }}</div>
          <div class="issue-sub">{{ currentGameMeta.subtitle }}</div>
          <div class="issue-tools">
            <button type="button" class="tool-pill tap-press" @click="openRulePopup">
              <van-icon name="question-o" />
              <span>玩法规则</span>
            </button>
            <button type="button" class="tool-pill is-gold tap-press" @click="openLongDragonPopup">
              <van-icon name="fire-o" />
              <span>{{ t('lottery.longDragonBtn') }}</span>
            </button>
          </div>
        </div>

        <div class="issue-card__right">
          <div class="countdown-title">{{ isClosed ? '等待开奖' : '距离封盘/开奖' }}</div>
          <div class="countdown-clock mono-num" :class="{ 'is-danger': isClosed }">
            {{ formatCountdown(countdownSeconds) }}
          </div>
        </div>
      </section>
    </div>

    <van-pull-refresh v-model="refreshing" @refresh="onPullRefresh">
      <div v-if="initialLoading" class="lottery-skeleton-wrap">
        <app-skeleton variant="lottery" />
      </div>

      <template v-else>

    <!-- 选号面板：WinGo / TrxWinGo -->
    <section v-if="activeGameKind === 'WINGO' || activeGameKind === 'TRX_WINGO'" class="panel-card">
      <div class="panel-title">颜色猜号</div>
      <div class="color-row">
        <button
          v-for="opt in wingoColorOptions"
          :key="opt.betContent"
          type="button"
          class="color-btn"
          :class="[
            `is-${opt.betContent.toLowerCase()}`,
            { 'is-selected': isSelected(opt.playCode, opt.betContent) },
          ]"
          @click="selectBet(opt)"
        >
          <span>{{ opt.displayLabel }}</span>
          <span class="odds-sub mono-num">{{ opt.odds }}x</span>
        </button>
      </div>

      <div class="panel-title mt-12">数字猜号（0 ~ 9 · {{ wingoNumberMeta.odds }}x）</div>
      <div class="ball-grid">
        <button
          v-for="num in WINGO_NUMBERS"
          :key="num"
          type="button"
          class="num-ball mono-num"
          :class="[
            getWingoBallColorClass(num),
            { 'is-selected': isSelected('NUMBER', String(num)) },
          ]"
          @click="selectWingoNumber(num)"
        >
          {{ num }}
        </button>
      </div>

      <div class="panel-title mt-12">大小猜号</div>
      <div class="bs-row">
        <button
          v-for="opt in wingoBigSmallOptions"
          :key="opt.betContent"
          type="button"
          class="bs-btn"
          :class="[
            opt.betContent === 'BIG' ? 'is-big' : 'is-small',
            { 'is-selected': isSelected(opt.playCode, opt.betContent) },
          ]"
          @click="selectBet(opt)"
        >
          <span>{{ opt.displayLabel }}</span>
          <span class="odds-sub mono-num">{{ opt.odds }}x</span>
        </button>
      </div>
    </section>

    <!-- 选号面板：FIVE_D -->
    <section v-else-if="activeGameKind === 'FIVE_D'" class="panel-card">
      <div class="pos-tabs">
        <button
          v-for="pos in FIVE_D_POSITIONS"
          :key="pos.key"
          type="button"
          class="pos-tab"
          :class="{ 'is-active': fiveDPos === pos.key }"
          @click="fiveDPos = pos.key"
        >
          {{ pos.label }}
        </button>
      </div>

      <div class="panel-title mt-12">
        {{ fiveDPos === 'SUM' ? '总和大小单双' : `${fiveDPos} 位大小单双` }}
      </div>
      <div class="prop-grid">
        <button
          v-for="prop in fiveDPropOptions"
          :key="prop.code"
          type="button"
          class="prop-btn"
          :class="{ 'is-selected': isSelected(fiveDPropPlayCode, prop.code) }"
          @click="
            selectBet({
              playCode: fiveDPropPlayCode,
              betContent: prop.code,
              displayLabel: `${fiveDPos === 'SUM' ? '总和' : fiveDPos + '位'} · ${prop.label}`,
              odds: prop.odds,
              minBet: prop.minBet,
              maxBet: prop.maxBet,
              periodMaxBet: prop.periodMaxBet,
              enabled: prop.enabled,
            })
          "
        >
          <span>{{ prop.label }}</span>
          <span class="odds-sub mono-num">{{ prop.odds }}x</span>
        </button>
      </div>

      <template v-if="fiveDPos !== 'SUM'">
        <div class="panel-title mt-12">{{ fiveDPos }} 位定位胆（0 ~ 9 · {{ fiveDNumberMeta.odds }}x）</div>
        <div class="ball-grid">
          <button
            v-for="num in WINGO_NUMBERS"
            :key="num"
            type="button"
            class="num-ball ball-gold mono-num"
            :class="{ 'is-selected': isSelected(`POS_${fiveDPos}`, String(num)) }"
            @click="selectFiveDNumber(num)"
          >
            {{ num }}
          </button>
        </div>
      </template>
    </section>

    <!-- 选号面板：DRAGON_TIGER -->
    <section v-else-if="activeGameKind === 'DRAGON_TIGER'" class="panel-card">
      <div class="panel-title">{{ t('lottery.dragonTigerPanelTitle') }}</div>
      <div class="dt-grid">
        <button
          v-for="opt in dragonTigerOptions"
          :key="opt.betContent"
          type="button"
          class="dt-btn tap-press"
          :class="[
            `is-${opt.betContent.toLowerCase()}`,
            { 'is-selected': isSelected(opt.playCode, opt.betContent) },
          ]"
          @click="selectBet(opt)"
        >
          <span class="dt-btn__name">{{ formatDragonTigerOptionLabel(opt.betContent) }}</span>
          <span class="dt-btn__code">{{ opt.betContent }}</span>
          <span class="odds-sub mono-num">{{ opt.odds }}x</span>
        </button>
      </div>
    </section>

    <!-- 选号面板：K3 -->
    <section v-else class="panel-card">
      <div class="panel-title">大小单双</div>
      <div class="prop-grid">
        <button
          v-for="opt in k3PropOptions"
          :key="opt.betContent"
          type="button"
          class="prop-btn"
          :class="{ 'is-selected': isSelected(opt.playCode, opt.betContent) }"
          @click="selectBet(opt)"
        >
          <span>{{ opt.displayLabel }}</span>
          <span class="odds-sub mono-num">{{ opt.odds }}x</span>
        </button>
      </div>

      <div class="panel-title mt-12">和值猜号（3 ~ 18）</div>
      <div class="k3-sum-grid">
        <button
          v-for="item in k3SumOptions"
          :key="item.value"
          type="button"
          class="k3-sum-btn"
          :class="{ 'is-selected': isSelected('SUM', item.value) }"
          @click="
            selectBet({
              playCode: 'SUM',
              betContent: item.value,
              displayLabel: `和值 ${item.value}`,
              odds: item.odds,
              minBet: item.minBet,
              maxBet: item.maxBet,
              periodMaxBet: item.periodMaxBet,
              enabled: item.enabled,
            })
          "
        >
          <span class="k3-sum-num mono-num">{{ item.value }}</span>
          <span class="k3-sum-odds mono-num">{{ item.odds }}x</span>
        </button>
      </div>

      <div class="panel-title mt-12">特殊形态</div>
      <div class="pattern-grid">
        <button
          v-for="opt in k3PatternOptions"
          :key="opt.betContent"
          type="button"
          class="prop-btn"
          :class="{ 'is-selected': isSelected(opt.playCode, opt.betContent) }"
          @click="selectBet(opt)"
        >
          <span>{{ opt.displayLabel }}</span>
          <span class="odds-sub mono-num">{{ opt.odds }}x</span>
        </button>
      </div>
    </section>

    <!-- 下注金额确认 -->
    <section class="bet-card">
      <div class="bet-summary">
        <div class="bet-summary__picked">
          <span class="label">已选：</span>
          <span v-if="currentSelectedBet" class="val gold-text">
            {{ currentSelectedBet.displayLabel }}（{{ currentSelectedBet.odds }}x）
          </span>
          <span v-else class="placeholder">请在上方选择投注内容</span>
        </div>
        <div
          v-if="
            currentSelectedBet &&
            (currentSelectedBet.minBet ||
              currentSelectedBet.maxBet ||
              currentSelectedBet.periodMaxBet)
          "
          class="bet-summary__limit mono-num"
        >
          <span v-if="currentSelectedBet.minBet || currentSelectedBet.maxBet">
            单注限红：{{
              currentSelectedBet.minBet ? `${currencySymbol}${formatMoney(currentSelectedBet.minBet)}` : '不限'
            }}
            ~
            {{ currentSelectedBet.maxBet ? `${currencySymbol}${formatMoney(currentSelectedBet.maxBet)}` : '不限' }}
          </span>
          <span v-if="currentSelectedBet.periodMaxBet">
            单期限红：{{ currencySymbol }}{{ formatMoney(currentSelectedBet.periodMaxBet) }}
          </span>
        </div>
        <div class="bet-summary__fee mono-num">
          有效投注 {{ currencySymbol }}{{ realBetPreview }}（已扣 {{ lotteryFeePercentText }}% 平台服务费）
        </div>
      </div>

      <div class="chip-row">
        <button
          v-for="chip in quickChips"
          :key="chip"
          type="button"
          class="chip-btn mono-num tap-press"
          :class="{ 'is-active': betAmount === String(chip) }"
          @click="pickChip(chip)"
        >
          {{ currencySymbol }}{{ chip }}
        </button>
      </div>

      <div class="bet-action-row">
        <van-field
          v-model="betAmount"
          type="number"
          placeholder="输入金额"
          class="bet-input"
        />
        <van-button
          type="primary"
          round
          :loading="submittingBet"
          :disabled="isClosed || !selectedBet || !currentIssue?.issueNo"
          class="bet-submit-btn"
          @click="handlePlaceBet"
        >
          {{
            isClosed
              ? '已封盘'
              : wallet && compareMoney(betAmount || '0', wallet.balance) > 0
                ? '余额不足 · 去充值'
                : '确认下注'
          }}
        </van-button>
      </div>
    </section>

    <!-- 底部走势与注单 Tab -->
    <section class="records-card">
      <van-tabs v-model:active="activeBottomTab" animated>
        <van-tab title="开奖走势" name="history">
          <div class="tab-toolbar">
            <span class="toolbar-tip">近期开奖记录</span>
            <button type="button" class="mini-refresh" :disabled="loadingHistory" @click="loadHistory(true)">
              {{ loadingHistory ? '刷新中' : '刷新' }}
            </button>
          </div>

          <div v-if="!loadingHistory && recentHotColdStats.total > 0" class="hot-cold-bar">
            <div class="hot-cold-bar__head">
              <span class="hot-cold-title">近 {{ recentHotColdStats.total }} 期冷热统计</span>
              <span v-if="recentHotColdStats.colorSummary" class="hot-cold-colors mono-num">
                {{ recentHotColdStats.colorSummary }}
              </span>
            </div>
            <div v-if="recentHotColdStats.hasBigSmall" class="stat-ratio-row">
              <span class="stat-label is-big">大 {{ recentHotColdStats.bigPct }}%</span>
              <div class="stat-track">
                <div class="stat-fill is-big" :style="{ width: `${recentHotColdStats.bigPct}%` }" />
                <div class="stat-fill is-small" :style="{ width: `${recentHotColdStats.smallPct}%` }" />
              </div>
              <span class="stat-label is-small">小 {{ recentHotColdStats.smallPct }}%</span>
            </div>
            <div v-if="recentHotColdStats.hasOddEven" class="stat-ratio-row">
              <span class="stat-label is-odd">单 {{ recentHotColdStats.oddPct }}%</span>
              <div class="stat-track">
                <div class="stat-fill is-odd" :style="{ width: `${recentHotColdStats.oddPct}%` }" />
                <div class="stat-fill is-even" :style="{ width: `${recentHotColdStats.evenPct}%` }" />
              </div>
              <span class="stat-label is-even">双 {{ recentHotColdStats.evenPct }}%</span>
            </div>
            <div v-if="recentHotColdStats.dtSummary" class="hot-cold-dt mono-num">
              {{ recentHotColdStats.dtSummary }}
            </div>
          </div>

          <van-empty v-if="!loadingHistory && historyList.length === 0" description="暂无开奖记录" image-size="60" />

          <div v-else class="record-list">
            <div v-for="item in historyList" :key="item.id || item.issueNo" class="history-row">
              <div class="history-row__main">
                <div class="history-row__left">
                  <div class="history-issue mono-num">{{ item.issueNo }}</div>
                  <div class="history-time">{{ formatDateTime(item.drawTime || item.closeTime) }}</div>
                </div>
                <div class="history-row__right">
                  <template v-if="item.drawResult">
                    <template v-if="activeGameKind === 'DRAGON_TIGER'">
                      <span
                        v-if="parseDragonTigerResult(item.drawResult).scoreText"
                        class="dt-score mono-num"
                      >
                        {{ parseDragonTigerResult(item.drawResult).scoreText }}
                      </span>
                      <span
                        class="dt-badge"
                        :class="`is-${parseDragonTigerResult(item.drawResult).outcome.toLowerCase()}`"
                      >
                        {{ parseDragonTigerResult(item.drawResult).outcomeLabel }}
                      </span>
                    </template>
                    <template v-else>
                      <span
                        v-for="(digit, idx) in parseDrawDigits(item.drawResult)"
                        :key="idx"
                        class="mini-ball mono-num"
                        :class="getHistoryBallClass(digit)"
                      >
                        {{ digit }}
                      </span>
                      <div class="history-badges">
                        <span
                          v-for="(badge, bIdx) in getHistoryBadges(item.drawResult)"
                          :key="bIdx"
                          class="trend-badge"
                          :class="badge.className"
                        >
                          {{ badge.label }}
                        </span>
                      </div>
                    </template>
                  </template>
                  <van-tag v-else plain type="warning">待开奖</van-tag>
                </div>
              </div>

              <div
                v-if="
                  activeGameKind === 'TRX_WINGO' &&
                  ((item.blockHeight !== undefined &&
                    item.blockHeight !== null &&
                    item.blockHeight !== '') ||
                    item.blockHash)
                "
                class="history-block-trace"
              >
                <span
                  v-if="
                    item.blockHeight !== undefined &&
                    item.blockHeight !== null &&
                    item.blockHeight !== ''
                  "
                  class="block-height mono-num"
                >
                  Block #{{ item.blockHeight }}
                </span>
                <button
                  v-if="item.blockHash"
                  type="button"
                  class="block-hash-btn mono-num tap-press"
                  title="点击复制完整区块哈希"
                  @click="copyBlockHash(String(item.blockHash))"
                >
                  <span>{{ formatBlockHashShort(String(item.blockHash)) }}</span>
                  <van-icon name="orders-o" />
                </button>
              </div>
            </div>
          </div>

          <div v-if="historyHasMore" class="load-more-wrap">
            <van-button size="small" plain type="primary" :loading="loadingHistory" @click="loadHistory(false)">
              加载更多
            </van-button>
          </div>
        </van-tab>

        <van-tab title="我的注单" name="myBets">
          <div class="tab-toolbar">
            <span class="toolbar-tip">{{ currentGameMeta.label }} 投注记录</span>
            <button type="button" class="mini-refresh" :disabled="loadingMyBets" @click="loadMyBets(true)">
              {{ loadingMyBets ? '刷新中' : '刷新' }}
            </button>
          </div>

          <van-empty v-if="!loadingMyBets && myBetList.length === 0" description="暂无投注记录" image-size="60" />

          <div v-else class="record-list">
            <div v-for="bet in myBetList" :key="bet.id || bet.orderNo" class="bet-row">
              <div class="bet-row__top">
                <span class="mono-num bet-issue">{{ bet.issueNo }}</span>
                <van-tag :type="formatBetStatus(bet.status).type" round>
                  {{ formatBetStatus(bet.status).text }}
                </van-tag>
              </div>
              <div class="bet-row__mid">
                <span>玩法：{{ bet.playCode }} / {{ bet.betContent }}</span>
                <span class="mono-num">赔率 {{ bet.odds }}x</span>
              </div>
              <div class="bet-row__bot mono-num">
                <span>下注 {{ currencySymbol }}{{ formatMoney(bet.betAmount) }}</span>
                <span :class="bet.status === 1 ? 'win-text' : 'muted-text'">
                  {{ bet.status === 1 ? `派奖 +${currencySymbol}${formatMoney(bet.winAmount)}` : `扣费 ${currencySymbol}${formatMoney(bet.feeAmount)}` }}
                </span>
              </div>
            </div>
          </div>

          <div v-if="myBetsHasMore" class="load-more-wrap">
            <van-button size="small" plain type="primary" :loading="loadingMyBets" @click="loadMyBets(false)">
              加载更多
            </van-button>
          </div>
        </van-tab>
      </van-tabs>
    </section>
      </template>
    </van-pull-refresh>

    <!-- 长龙助手弹窗 -->
    <van-popup
      v-model:show="showLongDragonPopup"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '75vh' }"
    >
      <div class="ld-popup">
        <div class="ld-popup__header">
          <div>
            <div class="ld-popup__title gold-text">{{ t('lottery.longDragonTitle') }}</div>
            <div class="ld-popup__sub">{{ t('lottery.longDragonTip') }}</div>
          </div>
          <button
            type="button"
            class="mini-refresh"
            :disabled="loadingLongDragon"
            @click="loadLongDragon"
          >
            {{ loadingLongDragon ? t('common.loading') : t('common.refresh') }}
          </button>
        </div>

        <div v-if="loadingLongDragon && longDragonList.length === 0" class="ld-loading">
          <van-loading size="24px" color="#d4af37">{{ t('common.loading') }}</van-loading>
        </div>
        <van-empty
          v-else-if="longDragonList.length === 0"
          :description="t('lottery.longDragonEmpty')"
          image-size="60"
        />
        <div v-else class="ld-list">
          <div
            v-for="(item, index) in longDragonList"
            :key="`${item.gameCode}-${item.roomCode}-${item.playType}-${item.betOption}-${index}`"
            class="ld-item"
          >
            <div class="ld-item__left">
              <div class="ld-item__top">
                <span class="ld-game-name">{{ item.gameName || formatGameKindLabel(item.gameCode) }}</span>
                <span class="ld-room-name mono-num">{{ item.roomCode }}</span>
                <van-tag type="danger" round>
                  {{ t('lottery.longDragonStreak', { count: item.streakCount }) }}
                </van-tag>
              </div>
              <div class="ld-item__bot">
                <span class="ld-option gold-text">
                  {{ formatLongDragonOption(item) }}
                </span>
                <span v-if="item.odds" class="ld-odds mono-num">{{ formatOddsDisplay(item.odds, '2.00') }}x</span>
              </div>
            </div>
            <van-button
              size="small"
              type="primary"
              round
              class="ld-follow-btn"
              @click="handleFollowLongDragon(item)"
            >
              {{ t('lottery.longDragonFollowBtn') }}
            </van-button>
          </div>
        </div>
      </div>
    </van-popup>

    <!-- 余额不足引导弹窗 -->
    <van-popup
      v-model:show="showInsufficientBalancePopup"
      round
      closeable
      :style="{ width: '86%', maxWidth: '340px' }"
    >
      <div class="balance-guide-popup">
        <div class="balance-guide-popup__icon">
          <van-icon name="gold-coin-o" size="34" color="#f4dc8f" />
        </div>
        <div class="balance-guide-popup__title gold-text">当前余额不足</div>
        <div class="balance-guide-popup__desc">
          可用余额 <span class="mono-num">{{ currencySymbol }}{{ formatMoney(wallet?.balance) }}</span>，立即充值享首充福利
        </div>
        <div class="balance-guide-popup__actions">
          <van-button
            type="primary"
            round
            block
            class="balance-guide-btn"
            @click="goRechargeFromGuide"
          >
            去充值
          </van-button>
          <van-button
            plain
            round
            block
            class="balance-guide-cancel"
            @click="showInsufficientBalancePopup = false"
          >
            暂不充值
          </van-button>
        </div>
      </div>
    </van-popup>

    <!-- 玩法规则弹窗 -->
    <van-popup
      v-model:show="showRulePopup"
      position="bottom"
      round
      closeable
      :close-on-click-overlay="true"
      close-on-popstate
      :style="{ maxHeight: '72vh' }"
    >
      <div class="rule-popup">
        <div class="rule-popup__title gold-text">{{ currentRuleInfo.title }} · 玩法规则</div>
        <div class="rule-popup__sub">{{ currentRuleInfo.summary }}</div>
        <div class="rule-popup__list">
          <div v-for="(item, idx) in currentRuleInfo.items" :key="idx" class="rule-item">
            <div class="rule-item__name">{{ item.name }}</div>
            <div class="rule-item__desc">{{ item.desc }}</div>
          </div>
        </div>
        <van-button
          type="primary"
          round
          block
          style="margin-top: 14px"
          @click="showRulePopup = false"
        >
          我知道了
        </van-button>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol, quickBetAmounts } from '@/shared/utils/currency';
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { financeApi } from '@/api/finance';
import { fetchLotteryMeta, gameApi } from '@/api/game';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { hapticLight, hapticSuccess } from '@/shared/native/capacitorBridge';
import AppSkeleton from '@/shared/ui/AppSkeleton.vue';
import type {
  LongDragonItem,
  LotteryBetItem,
  LotteryCurrentResp,
  LotteryGameKind,
  LotteryIssueItem,
  LotteryPlayMeta,
  LotteryRoomMeta,
  WalletInfo,
} from '@/api/types';
import {
  compareMoney,
  formatMoney,
  isPositiveMoney,
  normalizeSubmitAmount,
  toDecimal,
} from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { ApiError } from '@/utils/http';
import {
  DRAGON_TIGER_OPTIONS,
  FIVE_D_POSITIONS,
  FIVE_D_PROP_OPTIONS,
  formatBetStatus,
  formatCountdown,
  getWingoBallColorClass,
  K3_PATTERN_OPTIONS,
  K3_PROP_OPTIONS,
  K3_SUM_OPTIONS,
  LOTTERY_GAMES,
  WINGO_BIG_SMALL_OPTIONS,
  WINGO_COLOR_OPTIONS,
  WINGO_NUMBERS,
  type BetSelection,
} from './lottery-config';

const route = useRoute();
const router = useRouter();
const { t } = useI18n();

const wallet = ref<WalletInfo | null>(null);
const initialLoading = ref(true);
const refreshing = ref(false);
const activeGameKind = ref<LotteryGameKind>('WINGO');
const activeRoomCode = ref('100');
const currentIssue = ref<LotteryCurrentResp | null>(null);
const countdownSeconds = ref(0);
const lotteryRoomsMeta = ref<LotteryRoomMeta[]>([]);
const lotteryPlaysMeta = ref<LotteryPlayMeta[]>([]);

const fiveDPos = ref<'A' | 'B' | 'C' | 'D' | 'E' | 'SUM'>('A');
const selectedBet = ref<BetSelection | null>(null);
const betAmount = ref('10');
const quickChips = computed(() => quickBetAmounts.value);
const submittingBet = ref(false);

const activeBottomTab = ref<'history' | 'myBets'>('history');
const historyList = ref<LotteryIssueItem[]>([]);
const historyPage = ref(1);
const historyTotal = ref(0);
const loadingHistory = ref(false);

const myBetList = ref<LotteryBetItem[]>([]);
const myBetsPage = ref(1);
const myBetsTotal = ref(0);
const loadingMyBets = ref(false);

const showLongDragonPopup = ref(false);
const longDragonList = ref<LongDragonItem[]>([]);
const loadingLongDragon = ref(false);

const showInsufficientBalancePopup = ref(false);
const showRulePopup = ref(false);

const LOTTERY_RULE_MAP: Record<
  LotteryGameKind,
  { title: string; summary: string; items: Array<{ name: string; desc: string }> }
> = {
  WINGO: {
    title: 'WinGo',
    summary: '每期开出 1 个 0~9 的幸运数字，支持猜颜色、猜大小、猜数字三种玩法。',
    items: [
      { name: '颜色猜号', desc: '1/3/7/9 为绿色，2/4/6/8 为红色，0 为红+紫，5 为绿+紫；买中对应颜色即派奖。' },
      { name: '大小猜号', desc: '开出 5~9 为「大」，0~4 为「小」，命中即按赔率派奖。' },
      { name: '数字猜号', desc: '直接猜中 0~9 的开奖数字，享受更高赔率回报。' },
    ],
  },
  TRX_WINGO: {
    title: 'TrxWinGo',
    summary: '基于波场（TRON）链上真实区块哈希末位数字开奖，公开透明可追溯。',
    items: [
      { name: '链上开奖规则', desc: '取对应期号区块哈希的最后一位数字（0~9）作为开奖结果，走势列表支持复制哈希核验。' },
      { name: '颜色与大小', desc: '颜色与大小规则同 WinGo：5~9 为大、0~4 为小；1/3/7/9 绿、2/4/6/8 红、0 红紫、5 绿紫。' },
      { name: '数字猜号', desc: '猜中区块哈希末位数字即可获得高倍派奖。' },
    ],
  },
  FIVE_D: {
    title: '5D',
    summary: '每期开出 A/B/C/D/E 五位数字（各 0~9），可玩单位置定位胆或大小单双。',
    items: [
      { name: '定位胆', desc: '选择 A~E 任意一位并猜中 0~9 中的开奖数字即中奖。' },
      { name: '位置大小单双', desc: '单位置 5~9 为大、0~4 为小；奇数为单、偶数为双。' },
      { name: '总和大小单双', desc: '五位数字相加总和 ≥23 为大、≤22 为小；总和奇数为单、偶数为双。' },
    ],
  },
  K3: {
    title: 'K3',
    summary: '每期投掷 3 颗骰子（1~6 点），围绕点数总和与骰面形态进行竞猜。',
    items: [
      { name: '和值大小单双', desc: '三骰点数总和 11~18 为大、3~10 为小；总和奇数为单、偶数为双。' },
      { name: '和值猜号', desc: '精准预测三颗骰子点数总和（3~18），赔率随出现概率浮动。' },
      { name: '特殊形态', desc: '支持三同号（豹子）、三连号（顺子）、二同号等特色组合玩法。' },
    ],
  },
  DRAGON_TIGER: {
    title: '龙虎斗',
    summary: '每期开出「龙」与「虎」两组点数比大小，节奏极快、规则直观。',
    items: [
      { name: '猜龙赢', desc: '龙方点数大于虎方点数即为「龙赢」。' },
      { name: '猜虎赢', desc: '虎方点数大于龙方点数即为「虎赢」。' },
      { name: '猜和局', desc: '龙虎双方点数相等即为「和」，命中可获高倍赔率。' },
    ],
  },
};

const currentRuleInfo = computed(() => LOTTERY_RULE_MAP[activeGameKind.value] ?? LOTTERY_RULE_MAP.WINGO);

function openRulePopup(): void {
  void hapticLight();
  showRulePopup.value = true;
}

function goRechargeFromGuide(): void {
  showInsufficientBalancePopup.value = false;
  void router.push('/recharge');
}

let timerId: number | null = null;
let rolloverTimerId: number | null = null;
let requestSeq = 0;

const currentGameMeta = computed(() => {
  const base = LOTTERY_GAMES.find((g) => g.gameKind === activeGameKind.value) ?? LOTTERY_GAMES[0];
  const remoteRooms = lotteryRoomsMeta.value.filter(
    (r) =>
      String(r.gameKind || '').toUpperCase() === activeGameKind.value &&
      (r.status === undefined || r.status === 1),
  );
  if (remoteRooms.length === 0) {
    return base;
  }
  const rooms = remoteRooms
    .slice()
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
    .map((r) => {
      const defaultRoom = base.rooms.find((d) => d.roomCode === r.roomCode);
      const cycleSeconds = Number(r.intervalSeconds ?? defaultRoom?.cycleSeconds ?? 60);
      return {
        roomCode: r.roomCode,
        label: r.roomName || defaultRoom?.label || `${cycleSeconds}s`,
        cycleSeconds,
      };
    });
  return {
    ...base,
    rooms,
  };
});

interface ResolvedPlayConfig {
  odds: string;
  minBet?: string;
  maxBet?: string;
  periodMaxBet?: string;
  enabled: boolean;
}

function formatOddsDisplay(rawOdds: string | number | undefined, fallbackOdds: string): string {
  if (rawOdds === undefined || rawOdds === null || rawOdds === '') return fallbackOdds;
  const num = Number(rawOdds);
  if (!Number.isFinite(num) || num <= 0) return fallbackOdds;
  return num.toFixed(2);
}

function mapBetOption(gameKind: string, playCode: string, betContent: string): string | null {
  switch (gameKind) {
    case 'WINGO':
    case 'TRX_WINGO':
      switch (playCode) {
        case 'COLOR':
          return betContent === 'GREEN' || betContent === 'RED' ? 'GREEN_RED' : betContent;
        case 'BIG_SMALL':
          return 'BIG_SMALL';
        case 'NUMBER':
          return '0-9';
        default:
          return null;
      }
    case 'FIVE_D':
      if (playCode === 'SUM') {
        return 'BIG_SMALL_ODD_EVEN';
      }
      if (['POS_A', 'POS_B', 'POS_C', 'POS_D', 'POS_E'].includes(playCode)) {
        return ['BIG', 'SMALL', 'ODD', 'EVEN'].includes(betContent) ? 'BIG_SMALL_ODD_EVEN' : '0-9';
      }
      return null;
    case 'K3':
      switch (playCode) {
        case 'SUM':
          if (['BIG', 'SMALL', 'ODD', 'EVEN'].includes(betContent)) {
            return 'BIG_SMALL_ODD_EVEN';
          }
          if (betContent === '3' || betContent === '18') {
            return '3_18';
          }
          return null;
        case 'TWO_DIFF':
          return 'TWO_DIFF';
        case 'TWO_SAME': {
          const tokenCount = betContent.includes(',') ? betContent.split(',').length : betContent.length;
          return tokenCount === 3 ? 'TWO_SAME_SINGLE' : 'TWO_SAME_MULTI';
        }
        case 'THREE_SAME':
          return betContent === 'ANY' ? 'ANY' : 'THREE_SAME_SINGLE';
        case 'THREE_DIFF':
          return 'THREE_DIFF';
        case 'THREE_CONSEC':
          return 'ANY';
        default:
          return null;
      }
    case 'DRAGON_TIGER':
      return betContent;
    default:
      return null;
  }
}

function resolvePlayConfig(
  gameKind: string,
  playCode: string,
  betContent: string,
  fallbackOdds: string,
): ResolvedPlayConfig {
  const gk = gameKind.toUpperCase();
  const pc = playCode.toUpperCase();
  const bc = betContent.toUpperCase();
  const mappedOption = mapBetOption(gk, pc, bc);

  const matched =
    (mappedOption !== null
      ? lotteryPlaysMeta.value.find(
          (item) =>
            String(item.gameKind || '').toUpperCase() === gk &&
            String(item.playCode || '').toUpperCase() === pc &&
            String(item.betOption || '').toUpperCase() === mappedOption,
        )
      : undefined) ??
    lotteryPlaysMeta.value.find(
      (item) =>
        String(item.gameKind || '').toUpperCase() === gk &&
        String(item.playCode || '').toUpperCase() === pc &&
        String(item.betOption || '').toUpperCase() === bc,
    ) ??
    lotteryPlaysMeta.value.find((item) => {
      const itemOpt = String(item.betOption || '').trim().toUpperCase();
      return (
        String(item.gameKind || '').toUpperCase() === gk &&
        String(item.playCode || '').toUpperCase() === pc &&
        (itemOpt === '' || itemOpt === '*' || itemOpt === 'ALL')
      );
    });

  if (!matched) {
    return { odds: fallbackOdds, enabled: true };
  }

  return {
    odds: formatOddsDisplay(matched.odds, fallbackOdds),
    minBet:
      matched.minBet !== undefined && matched.minBet !== null && isPositiveMoney(String(matched.minBet))
        ? String(matched.minBet)
        : undefined,
    maxBet:
      matched.maxBet !== undefined && matched.maxBet !== null && isPositiveMoney(String(matched.maxBet))
        ? String(matched.maxBet)
        : undefined,
    periodMaxBet:
      matched.periodMaxBet !== undefined &&
      matched.periodMaxBet !== null &&
      isPositiveMoney(String(matched.periodMaxBet))
        ? String(matched.periodMaxBet)
        : undefined,
    enabled: matched.status === undefined ? true : matched.status === 1,
  };
}

const wingoColorOptions = computed<BetSelection[]>(() =>
  WINGO_COLOR_OPTIONS.map((opt) => ({
    ...opt,
    ...resolvePlayConfig(activeGameKind.value, opt.playCode, opt.betContent, opt.odds),
  })),
);

const wingoNumberMeta = computed(() =>
  resolvePlayConfig(activeGameKind.value, 'NUMBER', '0', '9.00'),
);

const wingoBigSmallOptions = computed<BetSelection[]>(() =>
  WINGO_BIG_SMALL_OPTIONS.map((opt) => ({
    ...opt,
    ...resolvePlayConfig(activeGameKind.value, opt.playCode, opt.betContent, opt.odds),
  })),
);

const fiveDPropOptions = computed(() =>
  FIVE_D_PROP_OPTIONS.map((prop) => ({
    ...prop,
    ...resolvePlayConfig('FIVE_D', fiveDPropPlayCode.value, prop.code, prop.odds),
  })),
);

const fiveDNumberMeta = computed(() =>
  resolvePlayConfig('FIVE_D', `POS_${fiveDPos.value}`, '0', '9.00'),
);

const k3PropOptions = computed<BetSelection[]>(() =>
  K3_PROP_OPTIONS.map((opt) => ({
    ...opt,
    ...resolvePlayConfig('K3', opt.playCode, opt.betContent, opt.odds),
  })),
);

const k3SumOptions = computed(() =>
  K3_SUM_OPTIONS.map((item) => ({
    ...item,
    ...resolvePlayConfig('K3', 'SUM', item.value, item.odds),
  })),
);

const k3PatternOptions = computed<BetSelection[]>(() =>
  K3_PATTERN_OPTIONS.map((opt) => ({
    ...opt,
    ...resolvePlayConfig('K3', opt.playCode, opt.betContent, opt.odds),
  })),
);

const dragonTigerOptions = computed<BetSelection[]>(() =>
  DRAGON_TIGER_OPTIONS.map((opt) => {
    const resolved = resolvePlayConfig('DRAGON_TIGER', opt.playCode, opt.betContent, opt.odds);
    return {
      ...opt,
      displayLabel: `${formatDragonTigerOptionLabel(opt.betContent)} (${opt.betContent})`,
      ...resolved,
    };
  }),
);

const currentSelectedBet = computed<BetSelection | null>(() => {
  if (!selectedBet.value) return null;
  const resolved = resolvePlayConfig(
    activeGameKind.value,
    selectedBet.value.playCode,
    selectedBet.value.betContent,
    selectedBet.value.odds,
  );
  return {
    ...selectedBet.value,
    ...resolved,
  };
});

function selectWingoNumber(num: number): void {
  const cfg = resolvePlayConfig(activeGameKind.value, 'NUMBER', String(num), wingoNumberMeta.value.odds);
  selectBet({
    playCode: 'NUMBER',
    betContent: String(num),
    displayLabel: `号码 ${num}`,
    ...cfg,
  });
}

function selectFiveDNumber(num: number): void {
  const playCode = `POS_${fiveDPos.value}`;
  const cfg = resolvePlayConfig('FIVE_D', playCode, String(num), fiveDNumberMeta.value.odds);
  selectBet({
    playCode,
    betContent: String(num),
    displayLabel: `${fiveDPos.value}位定位 ${num}`,
    ...cfg,
  });
}

const currentRoomLabel = computed(() => {
  return currentGameMeta.value.rooms.find((r) => r.roomCode === activeRoomCode.value)?.label ?? '';
});

const currentCloseBeforeSeconds = computed(() => {
  const room = lotteryRoomsMeta.value.find(
    (r) => r.roomCode === activeRoomCode.value && (r.status === undefined || r.status === 1),
  );
  const sec = Number(room?.closeBeforeSeconds);
  return Number.isFinite(sec) && sec > 0 ? sec : 5;
});

const isClosed = computed(() => {
  if (!currentIssue.value) return false;
  return (
    Boolean(currentIssue.value.closed) ||
    currentIssue.value.status === 1 ||
    countdownSeconds.value <= currentCloseBeforeSeconds.value
  );
});

const fiveDPropPlayCode = computed(() => {
  return fiveDPos.value === 'SUM' ? 'SUM' : `POS_${fiveDPos.value}`;
});

const { lotteryFeeRate, refreshPublicConfig } = usePublicConfig();

const normalizedLotteryFeeRate = computed(() => {
  const parsed = Number(lotteryFeeRate.value);
  return Number.isFinite(parsed) && parsed >= 0 && parsed < 0.5 ? parsed : 0.02;
});

const lotteryFeePercentText = computed(() => {
  return (normalizedLotteryFeeRate.value * 100).toFixed(2).replace(/\.?0+$/, '');
});

const realBetPreview = computed(() => {
  if (!isPositiveMoney(betAmount.value)) return '0.00';
  const real = toDecimal(betAmount.value).mul(String(1 - normalizedLotteryFeeRate.value));
  return formatMoney(real);
});

const historyHasMore = computed(() => historyList.value.length < historyTotal.value);
const myBetsHasMore = computed(() => myBetList.value.length < myBetsTotal.value);

function isSelected(playCode: string, betContent: string): boolean {
  return selectedBet.value?.playCode === playCode && selectedBet.value?.betContent === betContent;
}

function selectBet(selection: BetSelection): void {
  void hapticLight();
  selectedBet.value = selection;
}

function pickChip(chip: number): void {
  void hapticLight();
  betAmount.value = String(chip);
}

function stopTimers(): void {
  if (timerId !== null) {
    window.clearInterval(timerId);
    timerId = null;
  }
  if (rolloverTimerId !== null) {
    window.clearTimeout(rolloverTimerId);
    rolloverTimerId = null;
  }
}

function startCountdownTimer(): void {
  stopTimers();
  timerId = window.setInterval(() => {
    if (countdownSeconds.value > 0) {
      countdownSeconds.value -= 1;
      if (countdownSeconds.value === 0) {
        stopTimers();
        rolloverTimerId = window.setTimeout(() => {
          void handleDrawRollover();
        }, 1000);
      }
    }
  }, 1000);
}

async function handleDrawRollover(): Promise<void> {
  await Promise.all([loadCurrentIssue(), loadHistory(true), loadMyBets(true), refreshWallet()]);
}

async function refreshWallet(): Promise<void> {
  try {
    wallet.value = await financeApi.getWallet();
  } catch {
    // 静默忽略钱包刷新错误，避免倒计时刷屏
  }
}

async function loadLotteryMeta(): Promise<void> {
  try {
    const meta = await fetchLotteryMeta();
    lotteryRoomsMeta.value = Array.isArray(meta?.rooms) ? meta.rooms : [];
    lotteryPlaysMeta.value = Array.isArray(meta?.plays) ? meta.plays : [];

    const rooms = currentGameMeta.value.rooms;
    if (rooms.length > 0 && !rooms.some((r) => r.roomCode === activeRoomCode.value)) {
      activeRoomCode.value = rooms[0].roomCode;
    }
  } catch {
    // 元数据加载失败时保留默认配置与兜底赔率
  }
}

async function loadCurrentIssue(): Promise<void> {
  const seq = ++requestSeq;
  try {
    const data = await gameApi.getLotteryCurrent(activeRoomCode.value);
    if (seq !== requestSeq) return;
    currentIssue.value = data;
    countdownSeconds.value = Math.max(0, Number(data.countdownSeconds ?? 0));
    if (data.history && data.history.length > 0 && historyPage.value === 1 && historyList.value.length === 0) {
      historyList.value = data.history;
    }
    startCountdownTimer();
  } catch (error) {
    if (seq !== requestSeq) return;
    showToast(error instanceof ApiError ? error.message : '获取当前期号失败');
  }
}

async function loadHistory(reset: boolean): Promise<void> {
  if (loadingHistory.value) return;
  const targetPage = reset ? 1 : historyPage.value + 1;
  loadingHistory.value = true;
  try {
    const res = await gameApi.getLotteryHistory({
      roomCode: activeRoomCode.value,
      pageNo: targetPage,
      pageSize: 10,
    });
    historyList.value = reset ? res.records : [...historyList.value, ...res.records];
    historyTotal.value = res.total;
    historyPage.value = res.pageNo;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '获取开奖走势失败');
  } finally {
    loadingHistory.value = false;
  }
}

async function loadMyBets(reset: boolean): Promise<void> {
  if (loadingMyBets.value) return;
  const targetPage = reset ? 1 : myBetsPage.value + 1;
  loadingMyBets.value = true;
  try {
    const res = await gameApi.getMyBets({
      gameKind: activeGameKind.value,
      pageNo: targetPage,
      pageSize: 10,
    });
    myBetList.value = reset ? res.records : [...myBetList.value, ...res.records];
    myBetsTotal.value = res.total;
    myBetsPage.value = res.pageNo;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '获取我的注单失败');
  } finally {
    loadingMyBets.value = false;
  }
}

function switchGameKind(kind: LotteryGameKind): void {
  if (activeGameKind.value === kind) return;
  void hapticLight();
  activeGameKind.value = kind;
  const rooms = currentGameMeta.value.rooms;
  if (rooms.length > 0) {
    activeRoomCode.value = rooms[0].roomCode;
  }
  selectedBet.value = null;
  historyList.value = [];
  myBetList.value = [];
  void Promise.all([loadCurrentIssue(), loadHistory(true), loadMyBets(true)]);
}

function switchRoom(roomCode: string): void {
  if (activeRoomCode.value === roomCode) return;
  void hapticLight();
  activeRoomCode.value = roomCode;
  historyList.value = [];
  void Promise.all([loadCurrentIssue(), loadHistory(true)]);
}

async function handlePlaceBet(): Promise<void> {
  const activeSelection = currentSelectedBet.value;
  if (!activeSelection) {
    showToast('请先选择投注内容');
    return;
  }
  if (activeSelection.enabled === false) {
    showToast('当前玩法暂未开放');
    return;
  }
  if (!currentIssue.value?.issueNo) {
    showToast('当前期号尚未就绪');
    return;
  }
  if (isClosed.value) {
    showToast('当前期号已封盘，请等待下一期');
    return;
  }
  if (!isPositiveMoney(betAmount.value)) {
    showToast('请输入大于 0 的投注金额');
    return;
  }
  if (activeSelection.minBet && compareMoney(betAmount.value, activeSelection.minBet) < 0) {
    showToast(`当前玩法单注最低 ${currencySymbol.value}${formatMoney(activeSelection.minBet)}`);
    return;
  }
  if (activeSelection.maxBet && compareMoney(betAmount.value, activeSelection.maxBet) > 0) {
    showToast(`当前玩法单注最高 ${currencySymbol.value}${formatMoney(activeSelection.maxBet)}`);
    return;
  }
  if (wallet.value && compareMoney(betAmount.value, wallet.value.balance) > 0) {
    showInsufficientBalancePopup.value = true;
    return;
  }

  submittingBet.value = true;
  try {
    await gameApi.placeBet({
      roomCode: activeRoomCode.value,
      issueNo: currentIssue.value.issueNo,
      playCode: activeSelection.playCode,
      betContent: activeSelection.betContent,
      betAmount: normalizeSubmitAmount(betAmount.value),
    });
    showToast('下注成功');
    void hapticSuccess();
    selectedBet.value = null;
    void Promise.all([refreshWallet(), loadMyBets(true)]);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '下注失败');
  } finally {
    submittingBet.value = false;
  }
}

function parseDrawDigits(drawResult: string): string[] {
  if (drawResult.includes(',')) {
    return drawResult.split(',').map((s) => s.trim()).filter(Boolean);
  }
  return drawResult.split('').filter((s) => s.trim().length > 0);
}

function getHistoryBallClass(digit: string): string {
  const num = Number(digit);
  if (Number.isNaN(num)) return 'ball-gold';
  if (activeGameKind.value === 'WINGO' || activeGameKind.value === 'TRX_WINGO') {
    return getWingoBallColorClass(num);
  }
  return 'ball-gold';
}

interface TrendBadge {
  label: string;
  className: string;
}

function getWingoColorBadges(num: number): TrendBadge[] {
  if (num === 0) {
    return [
      { label: '红', className: 'is-red' },
      { label: '紫', className: 'is-violet' },
    ];
  }
  if (num === 5) {
    return [
      { label: '绿', className: 'is-green' },
      { label: '紫', className: 'is-violet' },
    ];
  }
  if (num % 2 === 1) {
    return [{ label: '绿', className: 'is-green' }];
  }
  return [{ label: '红', className: 'is-red' }];
}

function getHistoryBadges(drawResult: string): TrendBadge[] {
  const digits = parseDrawDigits(drawResult)
    .map((d) => Number(d))
    .filter((n) => !Number.isNaN(n));
  if (digits.length === 0) return [];

  if (activeGameKind.value === 'WINGO' || activeGameKind.value === 'TRX_WINGO') {
    const num = digits[0];
    const isBig = num >= 5;
    const isOdd = num % 2 === 1;
    return [
      { label: isBig ? '大' : '小', className: isBig ? 'is-big' : 'is-small' },
      { label: isOdd ? '单' : '双', className: isOdd ? 'is-odd' : 'is-even' },
      ...getWingoColorBadges(num),
    ];
  }

  const sum = digits.reduce((acc, n) => acc + n, 0);
  const bigThreshold = activeGameKind.value === 'K3' ? 11 : 23;
  const isBig = sum >= bigThreshold;
  const isOdd = sum % 2 === 1;
  return [
    { label: isBig ? '大' : '小', className: isBig ? 'is-big' : 'is-small' },
    { label: isOdd ? '单' : '双', className: isOdd ? 'is-odd' : 'is-even' },
  ];
}

const recentHotColdStats = computed(() => {
  const sample = historyList.value.filter((item) => Boolean(item.drawResult)).slice(0, 20);
  const total = sample.length;
  if (total === 0) {
    return {
      total: 0,
      hasBigSmall: false,
      hasOddEven: false,
      bigPct: 50,
      smallPct: 50,
      oddPct: 50,
      evenPct: 50,
      colorSummary: '',
      dtSummary: '',
    };
  }

  if (activeGameKind.value === 'DRAGON_TIGER') {
    let dragon = 0;
    let tiger = 0;
    let tie = 0;
    sample.forEach((item) => {
      const outcome = parseDragonTigerResult(item.drawResult || '').outcome;
      if (outcome === 'DRAGON') dragon += 1;
      else if (outcome === 'TIGER') tiger += 1;
      else tie += 1;
    });
    return {
      total,
      hasBigSmall: false,
      hasOddEven: false,
      bigPct: 0,
      smallPct: 0,
      oddPct: 0,
      evenPct: 0,
      colorSummary: '',
      dtSummary: `龙 ${dragon} 期 · 虎 ${tiger} 期 · 和 ${tie} 期`,
    };
  }

  let big = 0;
  let odd = 0;
  let red = 0;
  let green = 0;
  let violet = 0;

  sample.forEach((item) => {
    const digits = parseDrawDigits(item.drawResult || '')
      .map((d) => Number(d))
      .filter((n) => !Number.isNaN(n));
    if (digits.length === 0) return;

    if (activeGameKind.value === 'WINGO' || activeGameKind.value === 'TRX_WINGO') {
      const num = digits[0];
      if (num >= 5) big += 1;
      if (num % 2 === 1) odd += 1;
      if (num === 0) {
        red += 1;
        violet += 1;
      } else if (num === 5) {
        green += 1;
        violet += 1;
      } else if (num % 2 === 1) {
        green += 1;
      } else {
        red += 1;
      }
    } else {
      const sum = digits.reduce((acc, n) => acc + n, 0);
      const bigThreshold = activeGameKind.value === 'K3' ? 11 : 23;
      if (sum >= bigThreshold) big += 1;
      if (sum % 2 === 1) odd += 1;
    }
  });

  const bigPct = Math.round((big / total) * 100);
  const oddPct = Math.round((odd / total) * 100);
  const colorSummary =
    activeGameKind.value === 'WINGO' || activeGameKind.value === 'TRX_WINGO'
      ? `红 ${red} · 绿 ${green} · 紫 ${violet}`
      : '';

  return {
    total,
    hasBigSmall: true,
    hasOddEven: true,
    bigPct,
    smallPct: 100 - bigPct,
    oddPct,
    evenPct: 100 - oddPct,
    colorSummary,
    dtSummary: '',
  };
});

function formatBlockHashShort(hash: string): string {
  const trimmed = hash.trim();
  if (trimmed.length <= 16) return trimmed;
  return `${trimmed.slice(0, 8)}...${trimmed.slice(-6)}`;
}

async function copyBlockHash(hash: string): Promise<void> {
  const fullHash = hash.trim();
  if (!fullHash) return;
  void hapticLight();
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(fullHash);
    } else {
      const textarea = document.createElement('textarea');
      textarea.value = fullHash;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand('copy');
      document.body.removeChild(textarea);
    }
    showSuccessToast('已复制完整区块哈希');
  } catch {
    showToast('复制失败，请手动长按复制');
  }
}

function formatDragonTigerOptionLabel(code: string): string {
  const upper = code.toUpperCase();
  if (upper === 'DRAGON') return t('lottery.dragonLabel');
  if (upper === 'TIGER') return t('lottery.tigerLabel');
  if (upper === 'TIE') return t('lottery.tieLabel');
  return code;
}

function parseDragonTigerResult(drawResult: string): {
  outcome: 'DRAGON' | 'TIGER' | 'TIE';
  outcomeLabel: string;
  scoreText: string;
} {
  const raw = drawResult.trim();
  const upper = raw.toUpperCase();
  const nums = raw.match(/\d+/g);
  const scoreText = nums && nums.length >= 2 ? `${nums[0]} : ${nums[1]}` : '';

  if (upper.includes('DRAGON')) {
    return { outcome: 'DRAGON', outcomeLabel: t('lottery.dragonLabel'), scoreText };
  }
  if (upper.includes('TIGER')) {
    return { outcome: 'TIGER', outcomeLabel: t('lottery.tigerLabel'), scoreText };
  }
  if (upper.includes('TIE')) {
    return { outcome: 'TIE', outcomeLabel: t('lottery.tieLabel'), scoreText };
  }
  if (nums && nums.length >= 2) {
    const d = Number(nums[0]);
    const tg = Number(nums[1]);
    if (d > tg) return { outcome: 'DRAGON', outcomeLabel: t('lottery.dragonLabel'), scoreText };
    if (tg > d) return { outcome: 'TIGER', outcomeLabel: t('lottery.tigerLabel'), scoreText };
    return { outcome: 'TIE', outcomeLabel: t('lottery.tieLabel'), scoreText };
  }
  return { outcome: 'TIE', outcomeLabel: raw, scoreText: '' };
}

function formatGameKindLabel(gameKind: string): string {
  const upper = gameKind.toUpperCase();
  if (upper === 'DRAGON_TIGER') return t('lottery.dragonTigerLabel');
  return LOTTERY_GAMES.find((g) => g.gameKind === upper)?.label ?? gameKind;
}

function formatLongDragonOption(item: LongDragonItem): string {
  const playType = String(item.playType || '').trim();
  const content = String(item.betOption || '').trim().toUpperCase();
  if (content === 'DRAGON' || content === 'TIGER' || content === 'TIE') {
    return formatDragonTigerOptionLabel(content);
  }
  return playType ? `${playType} · ${item.betOption || ''}` : String(item.betOption || '');
}

async function loadLongDragon(): Promise<void> {
  if (loadingLongDragon.value) return;
  loadingLongDragon.value = true;
  try {
    const res = await gameApi.getLongDragon();
    longDragonList.value = Array.isArray(res) ? res : [];
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('lottery.longDragonFetchError'));
  } finally {
    loadingLongDragon.value = false;
  }
}

function openLongDragonPopup(): void {
  void hapticLight();
  showLongDragonPopup.value = true;
  void loadLongDragon();
}

function handleFollowLongDragon(item: LongDragonItem): void {
  void hapticLight();
  const rawKind = String(item.gameCode || '').toUpperCase();
  const matchedKind = LOTTERY_GAMES.find((g) => g.gameKind === rawKind)?.gameKind ?? 'WINGO';
  const targetRoom = String(item.roomCode || '');
  const playCode = String(item.playType || '');
  const betContent = String(item.betOption || '');
  showLongDragonPopup.value = false;

  const needReload =
    activeGameKind.value !== matchedKind || activeRoomCode.value !== targetRoom;

  activeGameKind.value = matchedKind;
  if (targetRoom) {
    activeRoomCode.value = targetRoom;
  } else {
    const rooms = currentGameMeta.value.rooms;
    if (rooms.length > 0) {
      activeRoomCode.value = rooms[0].roomCode;
    }
  }

  const resolved = resolvePlayConfig(
    matchedKind,
    playCode,
    betContent,
    item.odds ? String(item.odds) : '2.00',
  );

  selectedBet.value = {
    playCode,
    betContent,
    displayLabel: formatLongDragonOption(item),
    ...resolved,
  };

  if (needReload) {
    historyList.value = [];
    myBetList.value = [];
    void Promise.all([loadCurrentIssue(), loadHistory(true), loadMyBets(true)]);
  }
  showToast(t('lottery.longDragonFollowToast'));
}

async function onPullRefresh(): Promise<void> {
  void hapticLight();
  try {
    await Promise.all([
      loadLotteryMeta(),
      refreshWallet(),
      loadCurrentIssue(),
      loadHistory(true),
      loadMyBets(true),
    ]);
  } finally {
    refreshing.value = false;
  }
}

onMounted(async () => {
  const queryKind = String(route.query.gameKind || '').toUpperCase() as LotteryGameKind;
  const matched = LOTTERY_GAMES.find((g) => g.gameKind === queryKind);
  if (matched) {
    activeGameKind.value = matched.gameKind;
    activeRoomCode.value = matched.rooms[0].roomCode;
  }
  try {
    await Promise.all([
      refreshPublicConfig(true),
      loadLotteryMeta(),
      refreshWallet(),
      loadCurrentIssue(),
      loadHistory(true),
      loadMyBets(true),
    ]);
  } finally {
    initialLoading.value = false;
  }
});

onUnmounted(() => {
  stopTimers();
});
</script>

<style scoped>
.lottery-page {
  padding: 10px 14px 28px;
}

.lottery-page :deep(.van-pull-refresh) {
  overflow: visible;
}

.lottery-sticky-header {
  position: sticky;
  top: var(--van-nav-bar-height, 46px);
  z-index: 20;
  background: var(--bg-page, #0b0d13);
  margin: 0 -14px 12px;
  padding: 6px 14px 2px;
  box-shadow: 0 6px 14px rgba(0, 0, 0, 0.28);
}

.lottery-skeleton-wrap {
  padding: 4px 0;
}

.nav-balance {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.12);
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.kind-tabs {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  margin-bottom: 10px;
}

.kind-tab {
  flex: 1 0 auto;
  min-width: 64px;
  padding: 9px 10px;
  border-radius: 10px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
}

.kind-tab.is-active {
  background: var(--gold-gradient);
  border-color: var(--gold-primary);
  color: #151006;
  font-weight: 700;
}

.room-bar {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  margin-bottom: 10px;
}

.issue-tools {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.tool-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
}

.tool-pill.is-gold {
  background: rgba(212, 175, 55, 0.14);
  border-color: var(--border-gold);
  color: var(--gold-light);
}

.room-pill {
  flex-shrink: 0;
  padding: 5px 14px;
  border-radius: 999px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.room-pill.is-active {
  border-color: var(--gold-primary);
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.15);
  font-weight: 600;
}

.issue-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px;
  border-radius: 14px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
  margin-bottom: 12px;
}

.issue-label {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--text-secondary);
}

.issue-no {
  margin-top: 6px;
  font-size: 17px;
  font-weight: 700;
  color: var(--gold-light);
}

.issue-sub {
  margin-top: 3px;
  font-size: 11px;
  color: var(--text-muted);
}

.issue-card__right {
  text-align: right;
}

.countdown-title {
  font-size: 11px;
  color: var(--text-muted);
}

.countdown-clock {
  margin-top: 4px;
  font-size: 26px;
  font-weight: 800;
  color: var(--gold-light);
  letter-spacing: 1px;
}

.countdown-clock.is-danger {
  color: var(--status-danger);
}

.panel-card,
.bet-card,
.records-card {
  padding: 14px;
  border-radius: 14px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  margin-bottom: 12px;
}

.panel-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.mt-12 {
  margin-top: 12px;
}

.color-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.color-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 10px 6px;
  border-radius: 10px;
  border: 2px solid transparent;
  color: #fff;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.color-btn.is-green {
  background: #1f8b5d;
}

.color-btn.is-violet {
  background: #7c3aed;
}

.color-btn.is-red {
  background: #c53b3b;
}

.color-btn.is-selected {
  border-color: var(--gold-light);
  box-shadow: 0 0 0 2px rgba(244, 220, 143, 0.3);
}

.odds-sub {
  font-size: 11px;
  font-weight: 500;
  opacity: 0.9;
}

.ball-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 10px;
}

.num-ball {
  width: 100%;
  max-width: 48px;
  aspect-ratio: 1 / 1;
  margin: 0 auto;
  border-radius: 999px;
  border: 2px solid transparent;
  color: #fff;
  font-size: 16px;
  font-weight: 700;
  cursor: pointer;
}

.num-ball.is-selected {
  border-color: var(--gold-light);
  transform: scale(1.06);
  box-shadow: 0 0 12px rgba(212, 175, 55, 0.45);
}

.ball-green {
  background: radial-gradient(circle at 30% 30%, #34d399, #15803d);
}

.ball-red {
  background: radial-gradient(circle at 30% 30%, #f87171, #b91c1c);
}

.ball-red-violet {
  background: linear-gradient(135deg, #b91c1c 50%, #7c3aed 50%);
}

.ball-green-violet {
  background: linear-gradient(135deg, #15803d 50%, #7c3aed 50%);
}

.ball-gold {
  background: linear-gradient(135deg, #f4dc8f 0%, #b88a1e 100%);
  color: #171206;
}

.bs-row {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.bs-btn {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-radius: 10px;
  border: 2px solid transparent;
  font-size: 14px;
  font-weight: 700;
  color: #fff;
  cursor: pointer;
}

.bs-btn.is-big {
  background: #b45309;
}

.bs-btn.is-small {
  background: #1d4ed8;
}

.bs-btn.is-selected {
  border-color: var(--gold-light);
}

.pos-tabs {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 6px;
}

.pos-tab {
  padding: 7px 2px;
  border-radius: 8px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.pos-tab.is-active {
  border-color: var(--gold-primary);
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.16);
  font-weight: 700;
}

.prop-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}

.pattern-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.prop-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 9px 4px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.prop-btn.is-selected {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.18);
  color: var(--gold-light);
}

.k3-sum-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}

.k3-sum-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 8px 4px;
  border-radius: 8px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  cursor: pointer;
}

.k3-sum-btn.is-selected {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.18);
}

.k3-sum-num {
  font-size: 15px;
  font-weight: 700;
}

.k3-sum-odds {
  font-size: 10px;
  color: var(--text-muted);
}

.bet-summary {
  margin-bottom: 10px;
}

.bet-summary__picked {
  font-size: 13px;
  font-weight: 600;
}

.bet-summary__picked .placeholder {
  color: var(--text-muted);
  font-weight: 400;
}

.bet-summary__limit {
  margin-top: 4px;
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 11px;
  color: var(--gold-light);
}

.bet-summary__fee {
  margin-top: 3px;
  font-size: 11px;
  color: var(--text-muted);
}

.chip-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-bottom: 10px;
}

.chip-btn {
  padding: 7px 0;
  border-radius: 8px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.chip-btn.is-active {
  border-color: var(--gold-primary);
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.16);
}

.bet-action-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.bet-input {
  flex: 1;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  padding: 6px 12px;
  background: var(--bg-elevated);
}

.bet-submit-btn {
  min-width: 116px;
  font-weight: 700;
}

.tab-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
}

.toolbar-tip {
  font-size: 12px;
  color: var(--text-muted);
}

.mini-refresh {
  background: transparent;
  border: none;
  color: var(--gold-primary);
  font-size: 12px;
  cursor: pointer;
}

.record-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.history-row,
.bet-row {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.history-row {
  display: flex;
  flex-direction: column;
}

.history-row__main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.history-block-trace {
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
}

.block-height {
  color: var(--gold-light);
  font-weight: 600;
}

.block-hash-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid rgba(212, 175, 55, 0.28);
  background: rgba(212, 175, 55, 0.08);
  color: var(--text-secondary);
  font-size: 11px;
  cursor: pointer;
}

.history-issue {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.history-time {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.history-row__right {
  display: flex;
  align-items: center;
  gap: 5px;
}

.mini-ball {
  width: 24px;
  height: 24px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
}

.bet-row__top,
.bet-row__mid,
.bet-row__bot {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.bet-issue {
  font-size: 13px;
  font-weight: 600;
  color: var(--gold-light);
}

.bet-row__mid {
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

.bet-row__bot {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-primary);
}

.win-text {
  color: var(--status-success);
  font-weight: 700;
}

.muted-text {
  color: var(--text-muted);
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  margin-top: 12px;
}

.dt-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.dt-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 16px 8px;
  border-radius: 12px;
  border: 2px solid transparent;
  color: #fff;
  cursor: pointer;
}

.dt-btn.is-dragon {
  background: linear-gradient(145deg, #b91c1c, #7f1d1d);
}

.dt-btn.is-tiger {
  background: linear-gradient(145deg, #1d4ed8, #1e3a8a);
}

.dt-btn.is-tie {
  background: linear-gradient(145deg, #15803d, #14532d);
}

.dt-btn.is-selected {
  border-color: var(--gold-light);
  box-shadow: 0 0 12px rgba(244, 220, 143, 0.35);
}

.dt-btn__name {
  font-size: 18px;
  font-weight: 800;
}

.dt-btn__code {
  font-size: 10px;
  letter-spacing: 0.8px;
  opacity: 0.8;
}

.dt-score {
  font-size: 12px;
  color: var(--text-secondary);
  margin-right: 4px;
}

.dt-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 30px;
  height: 24px;
  padding: 0 8px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
}

.dt-badge.is-dragon {
  background: #b91c1c;
}

.dt-badge.is-tiger {
  background: #1d4ed8;
}

.dt-badge.is-tie {
  background: #15803d;
}

.ld-popup {
  padding: 18px 16px 24px;
}

.ld-popup__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-right: 28px;
  margin-bottom: 14px;
}

.ld-popup__title {
  font-size: 17px;
  font-weight: 700;
}

.ld-popup__sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-muted);
}

.ld-loading {
  display: flex;
  justify-content: center;
  padding: 28px 0;
}

.ld-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 52vh;
  overflow-y: auto;
}

.ld-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.ld-item__left {
  flex: 1;
  min-width: 0;
}

.ld-item__top {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.ld-game-name {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.ld-room-name {
  font-size: 11px;
  color: var(--text-muted);
}

.ld-item__bot {
  margin-top: 6px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.ld-option {
  font-size: 14px;
  font-weight: 700;
}

.ld-odds {
  font-size: 12px;
  color: var(--text-secondary);
}

.ld-follow-btn {
  flex-shrink: 0;
  min-width: 66px;
  font-weight: 700;
}

.hot-cold-bar {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  margin-bottom: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.hot-cold-bar__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.hot-cold-title {
  font-size: 12px;
  font-weight: 700;
  color: var(--gold-light);
}

.hot-cold-colors,
.hot-cold-dt {
  font-size: 11px;
  color: var(--text-secondary);
}

.stat-ratio-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 11px;
}

.stat-label {
  min-width: 52px;
  font-weight: 600;
}

.stat-label.is-big {
  color: #f59e0b;
}

.stat-label.is-small {
  text-align: right;
  color: #60a5fa;
}

.stat-label.is-odd {
  color: #34d399;
}

.stat-label.is-even {
  text-align: right;
  color: #c084fc;
}

.stat-track {
  flex: 1;
  height: 6px;
  border-radius: 999px;
  overflow: hidden;
  display: flex;
  background: rgba(255, 255, 255, 0.08);
}

.stat-fill {
  height: 100%;
  transition: width 0.25s ease;
}

.stat-fill.is-big {
  background: #d97706;
}

.stat-fill.is-small {
  background: #2563eb;
}

.stat-fill.is-odd {
  background: #10b981;
}

.stat-fill.is-even {
  background: #9333ea;
}

.history-badges {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.trend-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 5px;
  border-radius: 6px;
  font-size: 11px;
  font-weight: 700;
  color: #fff;
}

.trend-badge.is-big {
  background: rgba(217, 119, 6, 0.85);
}

.trend-badge.is-small {
  background: rgba(37, 99, 235, 0.85);
}

.trend-badge.is-odd {
  background: rgba(16, 185, 129, 0.85);
}

.trend-badge.is-even {
  background: rgba(147, 51, 234, 0.85);
}

.trend-badge.is-red {
  background: #c53b3b;
}

.trend-badge.is-green {
  background: #1f8b5d;
}

.trend-badge.is-violet {
  background: #7c3aed;
}

.balance-guide-popup {
  padding: 22px 18px 18px;
  text-align: center;
}

.balance-guide-popup__icon {
  width: 56px;
  height: 56px;
  margin: 0 auto 10px;
  border-radius: 999px;
  background: rgba(212, 175, 55, 0.14);
  border: 1px solid var(--border-gold);
  display: flex;
  align-items: center;
  justify-content: center;
}

.balance-guide-popup__title {
  font-size: 17px;
  font-weight: 800;
}

.balance-guide-popup__desc {
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.balance-guide-popup__actions {
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.balance-guide-btn {
  font-weight: 700;
}

.balance-guide-cancel {
  border-color: var(--border-subtle);
  color: var(--text-secondary);
}

.rule-popup {
  padding: 18px 16px 24px;
}

.rule-popup__title {
  font-size: 17px;
  font-weight: 800;
  padding-right: 28px;
}

.rule-popup__sub {
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.rule-popup__list {
  margin-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 48vh;
  overflow-y: auto;
}

.rule-item {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.rule-item__name {
  font-size: 13px;
  font-weight: 700;
  color: var(--gold-light);
}

.rule-item__desc {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}
</style>
