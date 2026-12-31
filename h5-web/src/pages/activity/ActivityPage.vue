<template>
  <div class="activity-page">
    <van-nav-bar
      :title="t('activity.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshActiveTab"
    />

    <!-- 活动分类筛选与全部入口网格 -->
    <section class="activity-hub">
      <div class="category-pills no-scrollbar">
        <button
          v-for="cat in ACTIVITY_CATEGORIES"
          :key="cat.key"
          type="button"
          class="cat-pill tap-press"
          :class="{ 'is-active': activeCategory === cat.key }"
          @click="selectCategory(cat.key)"
        >
          <span>{{ cat.label }}</span>
          <span class="cat-count mono-num">{{ getCategoryCount(cat.key) }}</span>
        </button>
      </div>

      <div class="activity-entry-grid">
        <button
          v-for="item in filteredActivityEntries"
          :key="item.name"
          type="button"
          class="activity-entry-card tap-press"
          :class="{ 'is-active': activeTab === item.name }"
          @click="selectActivityEntry(item.name)"
        >
          <div class="entry-top">
            <span class="entry-badge">{{ item.badge }}</span>
            <span v-if="activeTab === item.name" class="entry-current">{{ t('activity.currentBadge') }}</span>
          </div>
          <div class="entry-title">{{ t(item.titleKey) }}</div>
          <div class="entry-desc">{{ item.desc }}</div>
        </button>
      </div>
    </section>

    <div ref="detailAnchorRef" class="detail-anchor" />

    <van-tabs
      v-model:active="activeTab"
      animated
      class="activity-tabs"
      @change="handleTabChange"
    >
      <!-- 1. 每日签到 -->
      <van-tab name="check-in" :title="t('activity.tabCheckIn')">
        <div class="tab-body">
          <div v-if="loadingCheckIn && !checkInInfo" class="loading-box">
            <van-loading size="22px" color="var(--gold-primary)">{{ t('activity.loadingCheckIn') }}</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">{{ t('activity.streakTitle') }}</div>
                  <div class="hero-value mono-num gold-text">
                    {{ t('activity.streakDayProgress', { days: checkInInfo?.streakDays ?? 0 }) }}
                  </div>
                </div>
                <van-tag :type="checkInInfo?.claimedToday ? 'success' : 'warning'" plain round>
                  {{ checkInInfo?.claimedToday ? t('activity.checkedToday') : t('activity.pendingToday') }}
                </van-tag>
              </div>

              <div class="threshold-row">
                <span>{{ t('activity.todayApprovedRecharge') }}</span>
                <span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(checkInInfo?.todayRecharge) }}</span>
                <span class="divider-dot">·</span>
                <span>{{ t('activity.minThresholdPrefix') }} <span class="mono-num">{{ currencySymbol }} {{ formatMoney(checkInMinRecharge) }}</span></span>
              </div>

              <div class="makeup-card-strip">
                <div class="makeup-card-strip__head">
                  <span class="makeup-card-badge">
                    <van-icon name="coupon-o" />
                    {{ t('activity.makeupCardBadge', { count: makeupCards }) }}
                  </span>
                </div>
                <div class="makeup-card-strip__rule">
                  {{
                    t('activity.makeupCardRule', {
                      symbol: currencySymbol,
                      amount: formatMoney(makeupCardMinRecharge, 0),
                      limit: makeupCardDailyLimit,
                      granted: makeupCardGrantedToday,
                    })
                  }}
                </div>
              </div>

              <div class="checkin-actions">
                <van-button
                  round
                  block
                  type="primary"
                  :loading="submittingCheckIn"
                  :disabled="submittingCheckIn || makingUpCheckIn || Boolean(checkInInfo?.claimedToday)"
                  :loading-text="t('activity.checkInSubmitting')"
                  @click="handleCheckInPrimaryAction"
                >
                  {{ checkInButtonText }}
                </van-button>

                <van-button
                  round
                  block
                  plain
                  type="primary"
                  :loading="makingUpCheckIn"
                  :disabled="makingUpCheckIn || submittingCheckIn"
                  :loading-text="t('activity.makeupSubmitting')"
                  @click="handleMakeupCheckIn"
                >
                  {{ makeupButtonText }}
                </van-button>
              </div>
            </section>

            <section class="gold-card">
              <div class="card-head">
                <span class="card-title">{{ t('activity.sevenDayTitle') }}</span>
                <span class="card-sub">{{ t('activity.sevenDaySub') }}</span>
              </div>
              <div class="checkin-grid">
                <div
                  v-for="item in checkInTiers"
                  :key="item.day"
                  class="checkin-cell"
                  :class="{
                    'is-claimed': isCheckInDayClaimed(item.day),
                    'is-current': isCheckInDayCurrent(item.day),
                    'is-day7': item.day === 7,
                  }"
                >
                  <div class="checkin-day">{{ t('activity.dayN', { day: item.day }) }}</div>
                  <div class="checkin-amount mono-num">{{ currencySymbol }}{{ formatMoney(item.rewardAmount, 0) }}</div>
                  <div class="checkin-state">
                    {{
                      isCheckInDayClaimed(item.day)
                        ? t('common.claimed')
                        : isCheckInDayCurrent(item.day)
                          ? isCheckInRechargeEnough
                            ? t('common.claimable')
                            : t('activity.rechargeToUnlock')
                          : t('activity.lockedState')
                    }}
                  </div>
                </div>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 2. 首充礼包 -->
      <van-tab name="first-recharge" :title="t('activity.tabFirstRecharge')">
        <div class="tab-body">
          <div v-if="loadingFirstRecharge && !firstRechargeInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载首充礼包...</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">历史首充金额</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(firstRechargeInfo?.firstRechargeAmount) }}
                  </div>
                </div>
                <van-tag :type="firstRechargeInfo?.claimed ? 'success' : 'warning'" plain round>
                  {{ firstRechargeInfo?.claimed ? '已领终身礼包' : '终身限领 1 次' }}
                </van-tag>
              </div>
              <div class="threshold-row">
                达到对应首充门槛即可按最高匹配档位领取礼金，终身仅限领取 1 次。
              </div>

              <van-button
                v-if="!firstRechargeInfo?.claimed"
                round
                block
                type="primary"
                :loading="claimingFirstRecharge"
                :disabled="claimingFirstRecharge || !firstRechargeInfo?.matchedGearNo"
                loading-text="领取中..."
                @click="handleClaimFirstRecharge()"
              >
                {{
                  firstRechargeInfo?.matchedGearNo
                    ? `立即领取第 ${firstRechargeInfo.matchedGearNo} 档（${currencySymbol} ${formatMoney(firstRechargeInfo.matchedReward)}）`
                    : '首充暂未达最低门槛'
                }}
              </van-button>
            </section>

            <section class="gear-list">
              <div
                v-for="tier in firstRechargeTiers"
                :key="tier.gearNo"
                class="gear-card gold-card"
                :class="{ 'is-claimed': firstRechargeInfo?.claimedGearNo === tier.gearNo }"
              >
                <div class="gear-info">
                  <div class="gear-title">
                    第 {{ tier.gearNo }} 档 · 首充满 <span class="mono-num">{{ currencySymbol }}{{ formatMoney(tier.minAmount, 0) }}</span>
                  </div>
                  <div class="gear-bonus mono-num gold-text">
                    赠 {{ currencySymbol }} {{ formatMoney(tier.rewardAmount) }}
                  </div>
                </div>
                <van-button
                  size="small"
                  round
                  type="primary"
                  :loading="claimingFirstRecharge"
                  :disabled="
                    Boolean(firstRechargeInfo?.claimed) ||
                    claimingFirstRecharge ||
                    !isTierQualified(tier) ||
                    firstRechargeInfo?.matchedGearNo !== tier.gearNo
                  "
                  @click="handleClaimFirstRecharge()"
                >
                  <template v-if="firstRechargeInfo?.claimedGearNo === tier.gearNo">
                    已领取
                  </template>
                  <template v-else-if="firstRechargeInfo?.claimed">
                    已领其他档
                  </template>
                  <template v-else-if="!isTierQualified(tier)">
                    未达门槛
                  </template>
                  <template v-else-if="firstRechargeInfo?.matchedGearNo === tier.gearNo">
                    立即领取
                  </template>
                  <template v-else>
                    已超越该档
                  </template>
                </van-button>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 3. 大转盘 -->
      <van-tab name="turntable" :title="t('activity.tabTurntable')">
        <div class="tab-body">
          <div v-if="loadingTurntable && !turntableInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载幸运大转盘...</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">今日剩余免费抽奖</div>
                  <div class="hero-value mono-num gold-text">
                    {{ turntableInfo?.remainingSpins ?? 0 }} / 1 次
                  </div>
                </div>
                <van-tag :type="turntableInfo?.spunToday ? 'success' : 'warning'" plain round>
                  {{ turntableInfo?.spunToday ? '今日已抽' : '每日免费 1 次' }}
                </van-tag>
              </div>
              <div class="threshold-row">
                8 格权重随机开奖，中奖奖金实时入账主钱包并计 1x 打码量。
              </div>
            </section>

            <section class="wheel-card gold-card">
              <div class="wheel-grid">
                <template v-for="(slotNo, pos) in wheelCellOrder" :key="pos">
                  <!-- 中央抽奖按钮 -->
                  <button
                    v-if="slotNo === -1"
                    type="button"
                    class="wheel-center-btn"
                    :disabled="spinning || (turntableInfo?.remainingSpins ?? 0) <= 0"
                    @click="handleSpin"
                  >
                    <span class="center-title">{{ spinning ? '抽奖中' : '一键抽奖' }}</span>
                    <span class="center-sub">
                      {{ (turntableInfo?.remainingSpins ?? 0) > 0 ? '点击开启' : '明日再来' }}
                    </span>
                  </button>

                  <!-- 8 格奖品格（slotNo 1..8） -->
                  <div
                    v-else
                    class="wheel-slot"
                    :class="{ 'is-active': activeSlotNo === slotNo }"
                  >
                    <div class="slot-label">{{ getSlotByNo(slotNo)?.label || `奖池 ${slotNo}` }}</div>
                    <div class="slot-amount mono-num">
                      {{ currencySymbol }}{{ formatMoney(getSlotByNo(slotNo)?.rewardAmount) }}
                    </div>
                  </div>
                </template>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 4. 新会员礼包 -->
      <van-tab name="new-user" :title="t('activity.tabNewUser')">
        <div class="tab-body">
          <div v-if="loadingNewUser && newUserList.length === 0" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载新会员礼包...</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">累计有效投注</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(newUserTotalBet) }}
                  </div>
                </div>
                <van-tag type="warning" plain round>申请 → 审核 → 领取</van-tag>
              </div>
              <div class="threshold-row">
                累计有效投注达到对应档位即可提交申请，经后台审核通过后一键领取礼金。
              </div>
            </section>

            <section class="gear-list">
              <div v-for="gift in newUserList" :key="gift.gearNo" class="gear-card gold-card">
                <div class="gear-info">
                  <div class="gear-title-row">
                    <span class="gear-title">
                      第 {{ gift.gearNo }} 档 · 有效投注满 {{ currencySymbol }}{{ formatMoney(gift.requiredBet, 0) }}
                    </span>
                    <van-tag :type="formatNewUserStatus(gift.status).tagType" plain round>
                      {{ formatNewUserStatus(gift.status).label }}
                    </van-tag>
                  </div>
                  <div class="gear-sub">
                    门槛：<span class="mono-num">{{ currencySymbol }} {{ formatMoney(gift.requiredBet) }}</span>
                    · 奖励：<span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(gift.rewardAmount) }}</span>
                  </div>
                  <div v-if="gift.remark" class="gear-remark">备注：{{ gift.remark }}</div>
                </div>

                <div class="gear-action">
                  <van-button
                    v-if="gift.status === 0 || gift.status === 4"
                    size="small"
                    round
                    type="primary"
                    :loading="actingGiftGearNo === gift.gearNo"
                    :disabled="actingGiftGearNo !== null"
                    @click="handleApplyNewUser(gift)"
                  >
                    {{ gift.status === 4 ? '重新申请' : '立即申请' }}
                  </van-button>

                  <van-button
                    v-else-if="gift.status === 3"
                    size="small"
                    round
                    type="primary"
                    :loading="actingGiftGearNo === gift.gearNo"
                    :disabled="actingGiftGearNo !== null"
                    @click="handleClaimNewUser(gift)"
                  >
                    领取奖励
                  </van-button>

                  <van-button v-else size="small" round plain disabled>
                    {{ formatNewUserStatus(gift.status).label }}
                  </van-button>
                </div>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 4.5 首充包赔兜底 -->
      <van-tab name="first-loss-back" :title="t('activity.tabFirstLossBack')">
        <div class="tab-body">
          <div v-if="loadingFirstLossBack && !firstLossBackInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载首充包赔活动...</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">首充当日净负盈利</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(firstLossNetLoss) }}
                  </div>
                </div>
                <van-tag :type="firstLossStatusMeta.tagType" plain round>
                  {{ firstLossStatusMeta.label }}
                </van-tag>
              </div>

              <div class="threshold-row">
                <template v-if="isPositiveMoney(firstLossBackInfo?.firstRechargeAmount ?? 0)">
                  首充金额：<span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(firstLossBackInfo?.firstRechargeAmount) }}</span>
                  <span class="divider-dot">·</span>
                </template>
                赔付比例：<span class="mono-num highlight-num">{{ firstLossRateText }}</span>
                <span class="divider-dot">·</span>
                封顶金额：<span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(firstLossCap) }}</span>
              </div>

              <div class="relief-reward-bar">
                <span>可领包赔体验金</span>
                <span class="mono-num gold-text relief-reward-val">
                  {{ currencySymbol }} {{ formatMoney(firstLossRewardAmount) }}
                </span>
              </div>

              <van-button
                round
                block
                type="primary"
                :loading="claimingFirstLossBack"
                :disabled="claimingFirstLossBack || Boolean(firstLossBackInfo?.claimed) || !canClaimFirstLossBack"
                loading-text="领取体验金中..."
                @click="handleClaimFirstLossBack"
              >
                {{
                  firstLossBackInfo?.claimed
                    ? '首充包赔体验金已领取'
                    : canClaimFirstLossBack
                      ? `一键领取体验金（${currencySymbol} ${formatMoney(firstLossRewardAmount)}）`
                      : '暂未达到领取条件'
                }}
              </van-button>

              <div v-if="!canClaimFirstLossBack && !firstLossBackInfo?.claimed" class="loss-back-hint">
                {{ firstLossIneligibleHint }}
              </div>
            </section>

            <section class="gold-card">
              <div class="card-head">
                <span class="card-title">兜底赔付说明</span>
                <span class="card-sub">首充专属 · 最高 {{ currencySymbol }} {{ formatMoney(firstLossCap, 0) }}</span>
              </div>
              <div class="threshold-row">
                会员完成首次充值当日，若当日有效投注产生净负盈利，系统将按首充净亏损的 {{ firstLossRateText }} 发放包赔体验金（封顶 {{ currencySymbol }} {{ formatMoney(firstLossCap) }}），每位新会员限享 1 次。
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 5. 锦标赛 -->
      <van-tab v-if="features.enableChampionship" name="championship" :title="t('activity.tabChampionship')">
        <div class="tab-body">
          <div v-if="loadingChamp && championships.length === 0" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载锦标赛列表...</van-loading>
          </div>

          <van-empty
            v-else-if="championships.length === 0"
            description="暂无进行中的锦标赛"
            image-size="64"
          />

          <div v-else class="champ-list">
            <div v-for="item in championships" :key="item.id" class="champ-card gold-card">
              <div class="champ-head">
                <div class="champ-title">{{ item.title }}</div>
                <van-tag :type="formatChampStatus(item.status).tagType" plain round>
                  {{ formatChampStatus(item.status).label }}
                </van-tag>
              </div>

              <div class="champ-meta">
                <div>时间：{{ formatDateTime(item.startTime) }} ~ {{ formatDateTime(item.endTime) }}</div>
                <div v-if="item.prizePool">
                  奖池总额：<span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(item.prizePool) }}</span>
                </div>
                <div v-if="item.joined" class="champ-my-stat">
                  我的流水：<span class="mono-num">{{ currencySymbol }} {{ formatMoney(item.myBetAmount) }}</span>
                  <template v-if="item.myRank">
                    <span class="divider-dot">·</span>
                    当前第 <span class="mono-num highlight-num">{{ item.myRank }}</span> 名
                  </template>
                </div>
              </div>

              <!-- 多档奖励比例 -->
              <div class="champ-tiers-row">
                <span
                  v-for="(tier, tIdx) in getChampRewardTiers(item.rewardTiers, item.rewardTiersJson)"
                  :key="tIdx"
                  class="champ-tier-pill"
                >
                  {{ tier.label }} <strong class="mono-num">{{ tier.rateText }}</strong>
                </span>
              </div>

              <!-- 我的排名差额进度条（若接口在列表项返回排名/差额） -->
              <div
                v-if="item.joined && (item.myRank || item.gapToPrev !== undefined && item.gapToPrev !== null)"
                class="champ-progress-box"
              >
                <div class="pdd-progress-track">
                  <div
                    class="pdd-progress-fill"
                    :style="{
                      width: `${getChampGapProgress(item.myBetAmount, item.gapToPrev, item.prevBetAmount, item.myRank).percent}%`,
                    }"
                  />
                </div>
                <div class="champ-progress-text">
                  {{ getChampGapProgress(item.myBetAmount, item.gapToPrev, item.prevBetAmount, item.myRank).gapText }}
                </div>
              </div>

              <div class="champ-actions">
                <van-button
                  v-if="!item.joined && item.status === 1"
                  size="small"
                  round
                  type="primary"
                  :loading="applyingChampId === item.id"
                  :disabled="applyingChampId !== null"
                  @click="handleApplyChamp(item)"
                >
                  立即报名
                </van-button>
                <van-tag v-else-if="item.joined" type="success" plain round>已报名参赛</van-tag>

                <van-button
                  size="small"
                  round
                  plain
                  type="primary"
                  @click="openRanksPopup(item)"
                >
                  查看实时排名
                </van-button>
              </div>
            </div>
          </div>
        </div>
      </van-tab>

      <!-- 6. 口令红包 -->
      <van-tab name="gift-code" :title="t('activity.tabGiftCode')">
        <div class="tab-body">
          <section class="hero-card gold-card">
            <div class="hero-top">
              <div>
                <div class="hero-label">口令红包 · 专属兑换码</div>
                <div class="hero-value gold-text">输入口令即刻领奖</div>
              </div>
              <van-tag type="warning" plain round>1x 打码</van-tag>
            </div>
            <div class="threshold-row">
              输入官方活动口令或兑换码，核销后彩金实时入账主钱包；每个口令每位会员限领 1 次。
            </div>

            <div class="gift-input-wrap">
              <van-field
                v-model="giftCodeInput"
                placeholder="请输入口令红包兑换码"
                clearable
                maxlength="32"
                class="gift-field"
              />
            </div>

            <div class="gift-hint-row">
              <span>示例口令参考：</span>
              <button
                type="button"
                class="gift-example-chip mono-num"
                @click="fillExampleGiftCode('GAMENEXT88')"
              >
                GAMENEXT88
              </button>
              <span class="gift-hint-note">（点击可快速填入，以官方实际发放为准）</span>
            </div>

            <van-button
              round
              block
              type="primary"
              :loading="redeemingGiftCode"
              :disabled="redeemingGiftCode || !giftCodeInput.trim()"
              loading-text="核销领奖中..."
              @click="handleRedeemGiftCode"
            >
              立即兑换领奖
            </van-button>
          </section>

          <section v-if="lastGiftCodeResult" class="gold-card gift-result-card">
            <div class="card-head">
              <span class="card-title">最近兑换记录</span>
              <van-tag type="success" plain round>已入账</van-tag>
            </div>
            <div class="gift-result-row">
              <span>兑换口令</span>
              <span class="mono-num highlight-num">{{ lastGiftCodeResult.code || '-' }}</span>
            </div>
            <div class="gift-result-row">
              <span>入账金额</span>
              <span class="mono-num gold-text">
                {{ currencySymbol }} {{ formatMoney(lastGiftCodeResult.rewardAmount ?? lastGiftCodeResult.amount) }}
              </span>
            </div>
            <div v-if="lastGiftCodeResult.orderNo" class="gift-result-row">
              <span>流水单号</span>
              <span class="mono-num">{{ lastGiftCodeResult.orderNo }}</span>
            </div>
          </section>
        </div>
      </van-tab>

      <!-- 7. 裂变转盘 -->
      <van-tab name="pdd-wheel" :title="t('activity.tabPddWheel')">
        <div class="tab-body">
          <div v-if="loadingPddWheel && !pddWheelInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载裂变转盘...</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">
                    第 {{ pddWheelInfo?.roundNo ?? 1 }} 轮集奖进度
                  </div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(pddWheelInfo?.currentAmount) }}
                    <span class="hero-target">/ {{ currencySymbol }} {{ formatMoney(pddWheelTarget) }}</span>
                  </div>
                </div>
                <van-tag :type="pddWheelStatusMeta.tagType" plain round>
                  {{ pddWheelStatusMeta.label }}
                </van-tag>
              </div>

              <div class="pdd-progress-wrap">
                <div class="pdd-progress-track">
                  <div
                    class="pdd-progress-fill"
                    :style="{ width: `${pddWheelPercent}%` }"
                  />
                </div>
                <div class="pdd-progress-meta">
                  <span>当前进度 <span class="mono-num highlight-num">{{ pddWheelPercent }}%</span></span>
                  <span>
                    剩余抽奖次数
                    <span class="mono-num highlight-num">{{ pddWheelInfo?.spinsLeft ?? 0 }}</span> 次
                  </span>
                </div>
              </div>

              <div v-if="pddWheelInfo?.inviteCount !== undefined" class="threshold-row">
                累计有效邀请：<span class="mono-num highlight-num">{{ pddWheelInfo.inviteCount }}</span> 人
                <span class="divider-dot">·</span>
                每邀请 1 位好友注册或首充即可增加抽奖次数
              </div>
              <div v-else class="threshold-row">
                每成功邀请 1 位有效下级注册或首充可增加抽奖次数，集满目标金额即可一键提现入账并开启下一轮。
              </div>

              <div class="pdd-actions">
                <van-button
                  round
                  block
                  type="primary"
                  :loading="spinningPdd"
                  :disabled="
                    spinningPdd ||
                    claimingPdd ||
                    (pddWheelInfo?.spinsLeft ?? 0) <= 0 ||
                    pddWheelInfo?.status === 1
                  "
                  loading-text="抽奖中..."
                  @click="handleSpinPddWheel"
                >
                  {{
                    pddWheelInfo?.status === 1
                      ? '本轮已满额，请先领奖'
                      : (pddWheelInfo?.spinsLeft ?? 0) > 0
                        ? `立即抽奖（剩余 ${pddWheelInfo?.spinsLeft ?? 0} 次）`
                        : '暂无抽奖次数，去邀请好友'
                  }}
                </van-button>

                <van-button
                  round
                  block
                  plain
                  type="primary"
                  :loading="claimingPdd"
                  :disabled="claimingPdd || spinningPdd || !canClaimPddWheel"
                  loading-text="领奖入账中..."
                  @click="handleClaimPddWheel"
                >
                  {{
                    pddWheelInfo?.status === 2
                      ? '本轮奖励已领取'
                      : canClaimPddWheel
                        ? `满额一键领奖（${currencySymbol} ${formatMoney(pddWheelTarget)}）`
                        : `还差 ${currencySymbol} ${formatMoney(pddWheelRemaining)} 可领奖`
                  }}
                </van-button>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 8. 任务中心 -->
      <van-tab name="tasks" :title="t('activity.tabTasks')">
        <div class="tab-body">
          <div v-if="loadingTasks && activityTasks.length === 0" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载任务中心...</van-loading>
          </div>

          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">任务中心 · 打码领彩金</div>
                  <div class="hero-value mono-num gold-text">
                    可领 {{ claimableTaskCount }} 项
                  </div>
                </div>
                <van-tag type="warning" plain round>日/周循环刷新</van-tag>
              </div>
              <div class="threshold-row">
                <template v-if="taskOverview?.dailyBet !== undefined || taskOverview?.weeklyBet !== undefined">
                  今日打码：<span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(taskOverview?.dailyBet) }}</span>
                  <span class="divider-dot">·</span>
                  本周打码：<span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(taskOverview?.weeklyBet) }}</span>
                </template>
                <template v-else>
                  完成每日或每周有效打码目标即可一键领取对应彩金，每个周期限领 1 次。
                </template>
              </div>
            </section>

            <van-empty
              v-if="activityTasks.length === 0"
              description="暂无开启中的活动任务"
              image-size="64"
            />

            <section v-else class="gear-list">
              <div
                v-for="task in activityTasks"
                :key="String(task.id)"
                class="task-card gold-card"
                :class="{ 'is-claimed': isTaskClaimed(task) }"
              >
                <div class="task-head">
                  <div class="gear-title-row">
                    <span class="gear-title">{{ task.title }}</span>
                    <van-tag
                      :type="task.taskType === 'WEEKLY' ? 'primary' : 'warning'"
                      plain
                      round
                    >
                      {{ task.taskType === 'WEEKLY' ? '每周任务' : '每日任务' }}
                    </van-tag>
                  </div>
                  <div class="task-reward mono-num gold-text">
                    +{{ currencySymbol }} {{ formatMoney(task.rewardAmount) }}
                  </div>
                </div>

                <div class="pdd-progress-wrap">
                  <div class="pdd-progress-track">
                    <div
                      class="pdd-progress-fill"
                      :style="{ width: `${getTaskPercent(task)}%` }"
                    />
                  </div>
                  <div class="pdd-progress-meta">
                    <span>
                      打码进度：
                      <span class="mono-num highlight-num">
                        {{ currencySymbol }} {{ formatMoney(getTaskCurrentBet(task)) }}
                      </span>
                      / {{ currencySymbol }} {{ formatMoney(task.targetBet) }}
                    </span>
                    <span class="mono-num">{{ getTaskPercent(task) }}%</span>
                  </div>
                </div>

                <div class="task-footer">
                  <span class="card-sub">
                    {{
                      isTaskClaimed(task)
                        ? '本周期已领取'
                        : isTaskClaimable(task)
                          ? '已达标，可立即领取'
                          : '继续游戏累计有效打码'
                    }}
                  </span>
                  <van-button
                    size="small"
                    round
                    :type="isTaskClaimable(task) ? 'primary' : 'default'"
                    :plain="!isTaskClaimable(task)"
                    :loading="claimingTaskId === String(task.id)"
                    :disabled="
                      claimingTaskId !== null ||
                      isTaskClaimed(task) ||
                      !isTaskClaimable(task)
                    "
                    @click="handleClaimTask(task)"
                  >
                    {{
                      isTaskClaimed(task)
                        ? '已领取'
                        : isTaskClaimable(task)
                          ? '立即领奖'
                          : '未达标'
                    }}
                  </van-button>
                </div>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 9. 救济金 -->
      <van-tab name="relief" :title="t('activity.tabRelief')">
        <div class="tab-body">
          <div v-if="loadingRelief && !reliefInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">加载亏损救济金...</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">昨日净亏损金额</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(reliefInfo?.yesterdayLoss) }}
                  </div>
                </div>
                <van-tag
                  :type="reliefInfo?.claimed ? 'success' : canClaimRelief ? 'primary' : 'default'"
                  plain
                  round
                >
                  {{
                    reliefInfo?.claimed
                      ? '今日已领取'
                      : canClaimRelief
                        ? '可领取救济金'
                        : '未达门槛'
                  }}
                </van-tag>
              </div>

              <div class="threshold-row">
                按昨日净亏损（总投注 - 总派奖）阶梯发放补贴，每日限领 1 次。
              </div>

              <div class="relief-reward-bar">
                <span>预计可领救济金</span>
                <span class="mono-num gold-text relief-reward-val">
                  {{ currencySymbol }} {{ formatMoney(reliefRewardAmount) }}
                </span>
              </div>

              <van-button
                round
                block
                type="primary"
                :loading="claimingRelief"
                :disabled="claimingRelief || Boolean(reliefInfo?.claimed) || !canClaimRelief"
                loading-text="领取救济金中..."
                @click="handleClaimRelief"
              >
                {{
                  reliefInfo?.claimed
                    ? '今日已领取救济金'
                    : canClaimRelief
                      ? `一键领取救济金（${currencySymbol} ${formatMoney(reliefRewardAmount)}）`
                      : '昨日净亏损暂未达门槛'
                }}
              </van-button>
            </section>

            <section class="gold-card">
              <div class="card-head">
                <span class="card-title">救济金阶梯档位表</span>
                <span class="card-sub">按最高达标档位发放</span>
              </div>

              <van-empty
                v-if="reliefTiers.length === 0"
                description="暂无救济金档位配置"
                image-size="48"
              />

              <div v-else class="relief-table">
                <div class="relief-row relief-head">
                  <span>昨日净亏损门槛</span>
                  <span class="relief-col-right">补贴金额</span>
                </div>
                <div
                  v-for="(tier, idx) in reliefTiers"
                  :key="String(tier.id ?? idx)"
                  class="relief-row"
                  :class="{ 'is-matched': isReliefTierMatched(tier) }"
                >
                  <span class="mono-num">≥ {{ currencySymbol }}{{ formatMoney(tier.minLossAmount, 0) }}</span>
                  <span class="mono-num highlight-num relief-col-right">
                    {{ currencySymbol }} {{ formatMoney(tier.rewardAmount) }}
                  </span>
                </div>
              </div>
            </section>
          </template>
        </div>
      </van-tab>
      <!-- 10. 专享福利（绑卡送礼与老会员回归） -->
      <van-tab name="special-bonus" :title="t('activity.tabSpecialBonus')">
        <div class="tab-body">
          <div v-if="loadingSpecial && !specialBonuses" class="loading-box">
            <van-loading size="22px" color="#d4af37">{{ t('activity.loadingSpecial') }}</van-loading>
          </div>
          <template v-else>
            <!-- 绑卡送礼卡片 -->
            <section class="hero-card gold-card special-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">{{ t('activity.bindCardBonusLabel') }}</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(bindCardAmount) }}
                  </div>
                </div>
                <van-tag
                  :type="bindCardClaimed ? 'success' : bindCardBound ? 'warning' : 'danger'"
                  plain
                  round
                >
                  {{
                    bindCardClaimed
                      ? t('common.claimed')
                      : bindCardBound
                        ? t('common.claimable')
                        : t('activity.bindCardNotBound')
                  }}
                </van-tag>
              </div>
              <div class="special-card__title">{{ t('activity.bindCardTitle') }}</div>
              <div class="threshold-row">
                {{ t('activity.bindCardDesc') }}
              </div>
              <van-button
                v-if="bindCardClaimed"
                round
                block
                type="primary"
                disabled
              >
                {{ t('activity.bindCardClaimedBtn') }}
              </van-button>
              <van-button
                v-else-if="!bindCardBound"
                round
                block
                plain
                type="primary"
                @click="goBindCardPage"
              >
                {{ t('activity.bindCardGoBind') }}
              </van-button>
              <van-button
                v-else
                round
                block
                type="primary"
                :loading="claimingBindCard"
                :disabled="claimingBindCard"
                :loading-text="t('common.claiming')"
                @click="handleClaimBindCard"
              >
                {{ t('activity.bindCardClaimBtn') }}
              </van-button>
            </section>

            <!-- 老会员回归礼卡片 -->
            <section class="hero-card gold-card special-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">{{ t('activity.returnBonusLabel') }}</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(returnBonusAmount) }}
                  </div>
                </div>
                <van-tag
                  :type="returnBonusClaimed ? 'success' : returnBonusEligible ? 'warning' : 'default'"
                  plain
                  round
                >
                  {{
                    returnBonusClaimed
                      ? t('common.claimed')
                      : returnBonusEligible
                        ? t('common.claimable')
                        : t('activity.returnBonusIneligible')
                  }}
                </van-tag>
              </div>
              <div class="special-card__title">{{ t('activity.returnBonusTitle') }}</div>
              <div class="threshold-row">
                {{ specialBonuses?.returnBonus?.reason || t('activity.returnBonusDesc') }}
              </div>
              <van-button
                round
                block
                type="primary"
                :loading="claimingReturnBonus"
                :disabled="claimingReturnBonus || returnBonusClaimed || !returnBonusEligible"
                :loading-text="t('common.claiming')"
                @click="handleClaimReturnBonus"
              >
                {{
                  returnBonusClaimed
                    ? t('activity.returnBonusClaimedBtn')
                    : returnBonusEligible
                      ? t('activity.returnBonusClaimBtn')
                      : t('activity.returnBonusIneligibleDesc')
                }}
              </van-button>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 11. 超级大奖 -->
      <van-tab name="super-jackpot" :title="t('activity.tabSuperJackpot')">
        <div class="tab-body">
          <div v-if="loadingJackpots && superJackpots.length === 0" class="loading-box">
            <van-loading size="22px" color="#d4af37">{{ t('activity.loadingSuperJackpot') }}</van-loading>
          </div>
          <van-empty
            v-else-if="superJackpots.length === 0"
            :description="t('activity.superJackpotEmpty')"
            image-size="64"
          />
          <template v-else>
            <section
              v-for="item in superJackpots"
              :key="String(item.id)"
              class="hero-card gold-card special-card"
            >
              <div class="hero-top">
                <div>
                  <div class="hero-label">
                    {{ item.gameName || item.gameCode || t('activity.tabSuperJackpot') }}
                  </div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(item.rewardAmount ?? item.bonusAmount ?? item.amount) }}
                  </div>
                </div>
                <van-tag
                  :type="isJackpotClaimed(item) ? 'success' : isJackpotClaimable(item) ? 'warning' : 'default'"
                  plain
                  round
                >
                  {{
                    isJackpotClaimed(item)
                      ? t('activity.superJackpotClaimed')
                      : isJackpotClaimable(item)
                        ? t('common.claimable')
                        : t('activity.superJackpotExpired')
                  }}
                </van-tag>
              </div>
              <div class="special-card__title">
                {{ item.title || item.name || t('activity.tabSuperJackpot') }}
              </div>
              <div class="threshold-row">
                <span v-if="item.winMultiplier ?? item.multiplier">
                  {{ t('activity.superJackpotMultiplier', { val: item.winMultiplier ?? item.multiplier }) }}
                </span>
                <span v-if="(item.winMultiplier ?? item.multiplier) && (item.minBet || item.betAmount)" class="divider-dot">·</span>
                <span v-if="item.minBet || item.betAmount">
                  {{ t('activity.superJackpotMinBet', { amount: formatMoney(item.minBet ?? item.betAmount) }) }}
                </span>
                <span v-if="item.createdAt || item.winTime || item.createTime" class="divider-dot">·</span>
                <span v-if="item.createdAt || item.winTime || item.createTime">
                  {{ formatDateTime(item.createdAt || item.winTime || item.createTime) }}
                </span>
              </div>
              <van-button
                round
                block
                type="primary"
                :loading="claimingJackpotId === item.id"
                :disabled="claimingJackpotId !== null || !isJackpotClaimable(item)"
                :loading-text="t('common.claiming')"
                @click="handleClaimSuperJackpot(item)"
              >
                {{
                  isJackpotClaimed(item)
                    ? t('activity.superJackpotClaimed')
                    : isJackpotClaimable(item)
                      ? t('activity.superJackpotClaimBtn')
                      : t('activity.superJackpotExpired')
                }}
              </van-button>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 12. 邀请阶梯奖 -->
      <van-tab name="invitation-bonus" :title="t('activity.tabInvitationBonus')">
        <div class="tab-body">
          <div v-if="loadingInvitation && !invitationInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">{{ t('activity.loadingInvitation') }}</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">{{ t('activity.invitationHeroLabel') }}</div>
                  <div class="hero-value mono-num gold-text">{{ validInviteCount }}</div>
                </div>
                <van-tag type="warning" plain round>{{ t('activity.tabInvitationBonus') }}</van-tag>
              </div>
              <div class="threshold-row">{{ t('activity.invitationHeroDesc') }}</div>
            </section>

            <van-empty
              v-if="invitationTiers.length === 0"
              :description="t('activity.invitationEmpty')"
              image-size="64"
            />

            <section v-else class="gear-list">
              <div
                v-for="tier in invitationTiers"
                :key="String(tier.id ?? tier.tierId)"
                class="gear-card gold-card"
                :class="{ 'is-claimed': isInvitationTierClaimed(tier) }"
              >
                <div class="gear-info">
                  <div class="gear-title-row">
                    <span class="gear-title">
                      {{
                        tier.tierName ||
                        tier.title ||
                        t('activity.invitationTierTitle', { count: getInvitationRequiredCount(tier) })
                      }}
                    </span>
                    <van-tag
                      :type="
                        isInvitationTierClaimed(tier)
                          ? 'success'
                          : isInvitationTierClaimable(tier)
                            ? 'warning'
                            : 'default'
                      "
                      plain
                      round
                    >
                      {{
                        isInvitationTierClaimed(tier)
                          ? t('common.claimed')
                          : isInvitationTierClaimable(tier)
                            ? t('common.claimable')
                            : t('activity.tierNotReached')
                      }}
                    </van-tag>
                  </div>
                  <div class="gear-sub">
                    {{ t('activity.invitationMinRecharge', { amount: formatMoney(getInvitationMinRecharge(tier), 0) }) }}
                    · <span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(getTierReward(tier)) }}</span>
                  </div>
                </div>

                <div class="gear-action">
                  <van-button
                    size="small"
                    round
                    type="primary"
                    :loading="claimingInvitationId === String(tier.id ?? tier.tierId)"
                    :disabled="claimingInvitationId !== null || !isInvitationTierClaimable(tier)"
                    @click="handleClaimInvitation(tier)"
                  >
                    {{
                      isInvitationTierClaimed(tier)
                        ? t('common.claimed')
                        : isInvitationTierClaimable(tier)
                          ? t('activity.invitationClaimBtn')
                          : t('activity.tierNotReached')
                    }}
                  </van-button>
                </div>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 13. 每日流水榜 -->
      <van-tab name="daily-rank" :title="t('activity.tabDailyRank')">
        <div class="tab-body">
          <div v-if="loadingDailyRank && !dailyRankInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">{{ t('activity.loadingDailyRank') }}</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">{{ t('activity.dailyRankMyTodayBet') }}</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(dailyRankMyBet) }}
                  </div>
                </div>
                <van-tag :type="dailyRankMyRank ? 'warning' : 'default'" plain round>
                  {{
                    dailyRankMyRank
                      ? t('activity.dailyRankTodayRank', { rank: dailyRankMyRank })
                      : t('activity.dailyRankUnranked')
                  }}
                </van-tag>
              </div>

              <div class="relief-reward-bar">
                <span>
                  {{ t('activity.dailyRankYesterdayLabel') }}
                  <template v-if="dailyRankYesterdayRank">
                    (#{{ dailyRankYesterdayRank }})
                  </template>
                </span>
                <span class="mono-num highlight-num relief-reward-val">
                  {{ currencySymbol }} {{ formatMoney(dailyRankYesterdayReward) }}
                </span>
              </div>

              <van-button
                round
                block
                type="primary"
                :loading="claimingDailyRank"
                :disabled="claimingDailyRank || isDailyRankYesterdayClaimed || !canClaimDailyRank"
                :loading-text="t('common.claiming')"
                @click="handleClaimDailyRank"
              >
                {{
                  isDailyRankYesterdayClaimed
                    ? t('activity.dailyRankClaimedBtn')
                    : canClaimDailyRank
                      ? t('activity.dailyRankClaimBtn')
                      : t('activity.dailyRankClaimEmpty')
                }}
              </van-button>
            </section>

            <section class="gold-card">
              <div class="card-head">
                <span class="card-title">{{ t('activity.dailyRankTopPoolTitle') }}</span>
              </div>
              <div class="rank-pool-grid">
                <div class="rank-pool-cell">
                  <div class="rank-pool-no">TOP 1</div>
                  <div class="rank-pool-val mono-num gold-text">{{ currencySymbol }} {{ formatMoney(dailyRankTopBonuses.top1) }}</div>
                </div>
                <div class="rank-pool-cell">
                  <div class="rank-pool-no">TOP 2</div>
                  <div class="rank-pool-val mono-num gold-text">{{ currencySymbol }} {{ formatMoney(dailyRankTopBonuses.top2) }}</div>
                </div>
                <div class="rank-pool-cell">
                  <div class="rank-pool-no">TOP 3</div>
                  <div class="rank-pool-val mono-num gold-text">{{ currencySymbol }} {{ formatMoney(dailyRankTopBonuses.top3) }}</div>
                </div>
              </div>
            </section>

            <section class="gold-card">
              <div class="card-head">
                <span class="card-title">{{ t('activity.dailyRankBoardTitle') }}</span>
              </div>
              <van-empty
                v-if="dailyRankList.length === 0"
                :description="t('activity.dailyRankEmpty')"
                image-size="56"
              />
              <div v-else class="rank-list">
                <div
                  v-for="row in dailyRankList"
                  :key="`${row.rank}-${row.userId ?? row.account ?? row.usernameMasked ?? row.memberAccount}`"
                  class="rank-row"
                >
                  <div class="rank-no mono-num" :class="{ 'is-top': row.rank <= 3 }">#{{ row.rank }}</div>
                  <div class="rank-user">
                    <div class="rank-name">
                      {{ row.account || row.usernameMasked || row.memberAccount || row.username || `User ${row.userId ?? ''}` }}
                    </div>
                    <div class="rank-bet mono-num">
                      {{ currencySymbol }} {{ formatMoney(row.betAmount ?? row.validBet ?? row.totalBet) }}
                    </div>
                  </div>
                  <div v-if="row.rewardAmount ?? row.bonusAmount" class="mono-num highlight-num">
                    {{ currencySymbol }} {{ formatMoney(row.rewardAmount ?? row.bonusAmount) }}
                  </div>
                </div>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 14. 存钱罐 -->
      <van-tab name="piggy-bank" :title="t('activity.tabPiggyBank')">
        <div class="tab-body">
          <div v-if="loadingPiggy && !piggyInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">{{ t('activity.loadingPiggyBank') }}</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">{{ t('activity.piggyBankSavedLabel') }}</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(piggySavedAmount) }}
                  </div>
                </div>
                <van-tag :type="canClaimPiggy ? 'success' : 'warning'" plain round>
                  {{ formatPiggyRate(piggySaveRate) }}
                </van-tag>
              </div>

              <div class="pdd-progress-wrap">
                <div class="pdd-progress-track">
                  <div class="pdd-progress-fill" :style="{ width: `${piggyProgressPercent}%` }" />
                </div>
                <div class="pdd-progress-meta mono-num">
                  <span>{{ t('activity.piggyBankMinClaimLabel') }}: {{ currencySymbol }} {{ formatMoney(piggyMinClaim) }}</span>
                  <span>{{ t('activity.piggyBankTotalClaimedLabel') }}: {{ currencySymbol }} {{ formatMoney(piggyInfo?.totalClaimed) }}</span>
                </div>
              </div>

              <div class="threshold-row">{{ t('activity.piggyBankRuleDesc') }}</div>

              <van-button
                round
                block
                type="primary"
                :loading="claimingPiggy"
                :disabled="claimingPiggy || !canClaimPiggy"
                :loading-text="t('common.claiming')"
                @click="handleClaimPiggyBank"
              >
                {{
                  canClaimPiggy
                    ? t('activity.piggyBankClaimBtn')
                    : t('activity.piggyBankBelowMin', { amount: formatMoney(piggyMinClaim) })
                }}
              </van-button>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 15. 日常复充 -->
      <van-tab name="redeposit-bonus" :title="t('activity.tabRedeposit')">
        <div class="tab-body">
          <div v-if="loadingRedeposit && !redepositInfo" class="loading-box">
            <van-loading size="22px" color="#d4af37">{{ t('activity.loadingRedeposit') }}</van-loading>
          </div>
          <template v-else>
            <section class="hero-card gold-card">
              <div class="hero-top">
                <div>
                  <div class="hero-label">{{ t('activity.redepositHeroLabel') }}</div>
                  <div class="hero-value mono-num gold-text">
                    {{ currencySymbol }} {{ formatMoney(redepositTodayAmount) }}
                  </div>
                </div>
                <van-tag type="warning" plain round>{{ t('activity.tabRedeposit') }}</van-tag>
              </div>
              <div class="threshold-row">{{ t('activity.redepositHeroDesc') }}</div>
            </section>

            <van-empty
              v-if="redepositTiers.length === 0"
              :description="t('activity.redepositEmpty')"
              image-size="64"
            />

            <section v-else class="gear-list">
              <div
                v-for="tier in redepositTiers"
                :key="String(tier.id ?? tier.tierId)"
                class="gear-card gold-card"
                :class="{ 'is-claimed': isRedepositTierClaimed(tier) }"
              >
                <div class="gear-info">
                  <div class="gear-title-row">
                    <span class="gear-title">
                      {{
                        tier.tierName ||
                        tier.title ||
                        t('activity.redepositTierTitle', { amount: formatMoney(getRedepositMinAmount(tier), 0) })
                      }}
                    </span>
                    <van-tag
                      :type="
                        isRedepositTierClaimed(tier)
                          ? 'success'
                          : isRedepositTierClaimable(tier)
                            ? 'warning'
                            : 'default'
                      "
                      plain
                      round
                    >
                      {{
                        isRedepositTierClaimed(tier)
                          ? t('common.claimed')
                          : isRedepositTierClaimable(tier)
                            ? t('common.claimable')
                            : t('activity.tierNotReached')
                      }}
                    </van-tag>
                  </div>
                  <div class="gear-sub">
                    <span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(getTierReward(tier)) }}</span>
                  </div>
                </div>

                <div class="gear-action">
                  <van-button
                    size="small"
                    round
                    type="primary"
                    :loading="claimingRedepositId === String(tier.id ?? tier.tierId)"
                    :disabled="claimingRedepositId !== null || !isRedepositTierClaimable(tier)"
                    @click="handleClaimRedeposit(tier)"
                  >
                    {{
                      isRedepositTierClaimed(tier)
                        ? t('common.claimed')
                        : isRedepositTierClaimable(tier)
                          ? t('activity.redepositClaimBtn')
                          : t('activity.tierNotReached')
                    }}
                  </van-button>
                </div>
              </div>
            </section>
          </template>
        </div>
      </van-tab>

      <!-- 16. 客户端/桌面安装见面礼（已拆分为独立子组件） -->
      <van-tab name="app-install" :title="t('activity.tabAppInstall')">
        <activity-app-install-panel
          :reward="appInstallReward"
          :claimed="appInstallClaimed"
          :claiming="claimingAppInstall"
          @claim="handleClaimAppInstallBonus"
          @download-apk="handleDownloadApkHint"
          @add-home-screen="handleAddHomeScreenHint"
        />
      </van-tab>
    </van-tabs>

    <!-- 锦标赛实时排名弹窗 -->
    <van-popup
      v-model:show="ranksVisible"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '72vh' }"
      class="ranks-popup"
    >
      <div class="popup-inner">
        <div class="popup-title gold-text">{{ currentChamp?.title || '锦标赛' }} · 实时排名</div>

        <div v-if="loadingRanks" class="loading-box">
          <van-loading size="22px" color="#d4af37">加载排行榜...</van-loading>
        </div>

        <template v-else>
          <!-- 多档奖励阶梯分布 -->
          <div class="champ-tiers-row popup-tiers">
            <span
              v-for="(tier, tIdx) in champPopupTiers"
              :key="tIdx"
              class="champ-tier-pill"
            >
              {{ tier.label }} <strong class="mono-num">{{ tier.rateText }}</strong>
            </span>
          </div>

          <!-- 我的当前排名与距上一名差额进度条 -->
          <div v-if="currentChamp?.joined || champMyRank" class="champ-my-progress">
            <div class="champ-my-progress-head">
              <span>
                我的排名：
                <strong class="mono-num gold-text">
                  {{ champMyRank ? `第 ${champMyRank} 名` : '暂未上榜' }}
                </strong>
              </span>
              <span class="mono-num">
                有效投注 {{ currencySymbol }} {{ formatMoney(champMyBet) }}
              </span>
            </div>
            <div class="pdd-progress-track">
              <div
                class="pdd-progress-fill"
                :style="{ width: `${champPopupGapProgress.percent}%` }"
              />
            </div>
            <div class="champ-progress-text">{{ champPopupGapProgress.gapText }}</div>
          </div>

          <van-empty v-if="champRanks.length === 0" description="暂无参赛排名数据" image-size="56" />

          <div v-else class="rank-list">
            <div
              v-for="row in champRanks"
              :key="`${row.rank}-${row.userId}`"
              class="rank-row"
              :class="{
                'is-bot': isBotRankRow(row),
                'is-me': isMeRankRow(row),
              }"
            >
              <div class="rank-no mono-num" :class="{ 'is-top': row.rank <= 3 }">#{{ row.rank }}</div>
              <div class="rank-user">
                <div class="rank-name-row">
                  <span class="rank-name">{{ row.memberAccount || `用户${row.userId}` }}</span>
                  <van-tag v-if="isMeRankRow(row)" type="warning" plain round>我</van-tag>
                  <van-tag v-else-if="isBotRankRow(row)" plain round color="#9ca3af">热场</van-tag>
                </div>
                <div class="rank-bet mono-num">有效投注：{{ currencySymbol }} {{ formatMoney(row.betAmount) }}</div>
              </div>
            </div>
          </div>
        </template>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import ActivityAppInstallPanel from './components/ActivityAppInstallPanel.vue';
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showConfirmDialog, showSuccessToast, showToast } from 'vant';
import { activityApi } from '@/api/activity';
import type {
  ActivityTaskItem,
  ActivityTaskOverview,
  ChampionshipItem,
  ChampionshipRankItem,
  ChampionshipRewardTier,
  CheckInInfo,
  CheckInTierItem,
  DailyRankInfo,
  DailyRankItem,
  FirstLossBackInfo,
  FirstRechargeInfo,
  FirstRechargeTier,
  GiftCodeRedeemResult,
  InvitationBonusInfo,
  InvitationTierItem,
  NewUserGiftItem,
  PddWheelInfo,
  PiggyBankInfo,
  RedepositBonusInfo,
  RedepositTierItem,
  ReliefInfo,
  ReliefTierItem,
  SpecialBonusesInfo,
  SuperJackpotItem,
  TurntableInfo,
  TurntableSlot,
} from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { hapticLight, hapticSuccess } from '@/shared/native/capacitorBridge';
import { compareMoney, formatMoney, isPositiveMoney, toDecimal } from '@/shared/utils/decimal';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

type ActivityTabName =
  | 'check-in'
  | 'first-recharge'
  | 'turntable'
  | 'new-user'
  | 'first-loss-back'
  | 'championship'
  | 'gift-code'
  | 'pdd-wheel'
  | 'tasks'
  | 'relief'
  | 'special-bonus'
  | 'super-jackpot'
  | 'invitation-bonus'
  | 'daily-rank'
  | 'piggy-bank'
  | 'redeposit-bonus'
  | 'app-install';

const DEFAULT_CHECKIN_TIERS: CheckInTierItem[] = [
  { day: 1, rewardAmount: '10' },
  { day: 2, rewardAmount: '20' },
  { day: 3, rewardAmount: '30' },
  { day: 4, rewardAmount: '50' },
  { day: 5, rewardAmount: '80' },
  { day: 6, rewardAmount: '120' },
  { day: 7, rewardAmount: '288' },
];

const DEFAULT_FIRST_RECHARGE_TIERS: FirstRechargeTier[] = [
  { gearNo: 1, minAmount: '200', rewardAmount: '28' },
  { gearNo: 2, minAmount: '1000', rewardAmount: '88' },
  { gearNo: 3, minAmount: '5000', rewardAmount: '388' },
  { gearNo: 4, minAmount: '10000', rewardAmount: '888' },
];

const DEFAULT_NEW_USER_GIFTS: NewUserGiftItem[] = [
  { gearNo: 1, requiredBet: '500', rewardAmount: '18', status: 1 },
  { gearNo: 2, requiredBet: '2000', rewardAmount: '58', status: 1 },
  { gearNo: 3, requiredBet: '10000', rewardAmount: '188', status: 1 },
];

const DEFAULT_TURNTABLE_SLOTS: TurntableSlot[] = Array.from({ length: 8 }, (_, idx) => ({
  slotNo: idx + 1,
  label: `幸运奖 ${idx + 1}`,
  rewardAmount: '0',
}));

/** 3x3 九宫格顺时针映射（slotNo 1..8，-1 为中心抽奖按钮） */
const wheelCellOrder = [1, 2, 3, 8, -1, 4, 7, 6, 5];

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const { checkinMinRecharge, features, refreshPublicConfig } = usePublicConfig();
const { t } = useI18n();

const validTabs: ActivityTabName[] = [
  'check-in',
  'first-recharge',
  'turntable',
  'new-user',
  'first-loss-back',
  'championship',
  'gift-code',
  'pdd-wheel',
  'tasks',
  'relief',
  'special-bonus',
  'super-jackpot',
  'invitation-bonus',
  'daily-rank',
  'piggy-bank',
  'redeposit-bonus',
  'app-install',
];
const initialTab = validTabs.includes(route.query.tab as ActivityTabName)
  ? (route.query.tab as ActivityTabName)
  : 'check-in';
const activeTab = ref<ActivityTabName>(initialTab);
const detailAnchorRef = ref<HTMLElement | null>(null);

type ActivityCategoryKey = 'all' | 'newbie' | 'recharge' | 'rebate' | 'lottery';

interface ActivityEntryMeta {
  name: ActivityTabName;
  category: Exclude<ActivityCategoryKey, 'all'>;
  titleKey: string;
  badge: string;
  desc: string;
}

const ACTIVITY_CATEGORIES: Array<{ key: ActivityCategoryKey; label: string }> = [
  { key: 'all', label: '全部' },
  { key: 'newbie', label: '新手福利' },
  { key: 'recharge', label: '充值加赠' },
  { key: 'rebate', label: '返利榜' },
  { key: 'lottery', label: '趣味抽奖' },
];

const ACTIVITY_ENTRIES = computed<ActivityEntryMeta[]>(() => [
  { name: 'check-in', category: 'newbie', titleKey: 'activity.tabCheckIn', badge: '7日连签', desc: '每日充值达标领阶梯礼金' },
  { name: 'app-install', category: 'newbie', titleKey: 'activity.tabAppInstall', badge: `${currencySymbol.value}8见面礼`, desc: `下载 APK 或添加桌面领 ${currencySymbol.value}8` },
  { name: 'first-recharge', category: 'recharge', titleKey: 'activity.tabFirstRecharge', badge: '终身1次', desc: '首充按最高档位领加赠' },
  { name: 'new-user', category: 'newbie', titleKey: 'activity.tabNewUser', badge: '新手专享', desc: '累计有效投注领迎新礼包' },
  { name: 'first-loss-back', category: 'newbie', titleKey: 'activity.tabFirstLossBack', badge: '首充包赔', desc: '首充当日净负盈利享兜底赔付' },
  { name: 'tasks', category: 'newbie', titleKey: 'activity.tabTasks', badge: '日常任务', desc: '完成打码与活跃任务领奖' },
  { name: 'gift-code', category: 'newbie', titleKey: 'activity.tabGiftCode', badge: '口令兑换', desc: '输入官方礼品码即时兑奖' },
  { name: 'invitation-bonus', category: 'newbie', titleKey: 'activity.tabInvitationBonus', badge: '邀友返现', desc: '邀请好友首充达标领阶梯奖' },
  { name: 'redeposit-bonus', category: 'recharge', titleKey: 'activity.tabRedeposit', badge: '续充加赠', desc: '当日再充值享额外返利' },
  { name: 'special-bonus', category: 'recharge', titleKey: 'activity.tabSpecialBonus', badge: '限时特惠', desc: '专属高额充值回馈档位' },
  { name: 'piggy-bank', category: 'recharge', titleKey: 'activity.tabPiggyBank', badge: '存钱罐', desc: '累计储蓄返利随时提取' },
  { name: 'relief', category: 'rebate', titleKey: 'activity.tabRelief', badge: '亏损救援', desc: '负盈利按阶梯领取救济金' },
  { name: 'championship', category: 'rebate', titleKey: 'activity.tabChampionship', badge: '争霸赛', desc: '周期流水冲榜赢巨额奖金' },
  { name: 'daily-rank', category: 'rebate', titleKey: 'activity.tabDailyRank', badge: '日榜奖励', desc: '每日投注排行瓜分奖池' },
  { name: 'turntable', category: 'lottery', titleKey: 'activity.tabTurntable', badge: '幸运转盘', desc: '消耗抽奖次数赢取现金奖' },
  { name: 'pdd-wheel', category: 'lottery', titleKey: 'activity.tabPddWheel', badge: '助力免单', desc: '集齐进度条直接提现领奖' },
  { name: 'super-jackpot', category: 'lottery', titleKey: 'activity.tabSuperJackpot', badge: '爆奖池', desc: '高倍中奖注单额外领大奖' },
]);

const activeCategory = ref<ActivityCategoryKey>('all');

const enabledActivityEntries = computed(() => {
  return ACTIVITY_ENTRIES.value.filter((item) => {
    if (item.name === 'championship' && !features.value.enableChampionship) return false;
    return true;
  });
});

const filteredActivityEntries = computed(() => {
  if (activeCategory.value === 'all') return enabledActivityEntries.value;
  return enabledActivityEntries.value.filter((item) => item.category === activeCategory.value);
});

function getCategoryCount(key: ActivityCategoryKey): number {
  if (key === 'all') return enabledActivityEntries.value.length;
  return enabledActivityEntries.value.filter((item) => item.category === key).length;
}

function selectCategory(key: ActivityCategoryKey): void {
  activeCategory.value = key;
  const list = key === 'all' ? enabledActivityEntries.value : enabledActivityEntries.value.filter((item) => item.category === key);
  if (list.length > 0 && !list.some((item) => item.name === activeTab.value)) {
    activeTab.value = list[0].name;
    loadTabData(list[0].name);
  }
}

function selectActivityEntry(name: ActivityTabName): void {
  void hapticLight();
  if (activeTab.value !== name) {
    activeTab.value = name;
    loadTabData(name);
  }
  detailAnchorRef.value?.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

/* ---------- 每日签到 ---------- */
const checkInInfo = ref<CheckInInfo | null>(null);
const loadingCheckIn = ref(false);
const submittingCheckIn = ref(false);
const makingUpCheckIn = ref(false);

const makeupCards = computed(() => {
  const count = Number(checkInInfo.value?.makeupCards ?? 0);
  return Number.isFinite(count) && count > 0 ? Math.floor(count) : 0;
});

const makeupCheckInCost = computed(() => {
  const raw = checkInInfo.value?.makeupScoreCost ?? checkInInfo.value?.makeupCost;
  const cost = Number(raw);
  return Number.isFinite(cost) && cost > 0 ? cost : 50;
});

const makeupCardMinRecharge = computed(() => {
  const raw = checkInInfo.value?.makeupCardMinRecharge;
  return raw !== undefined && raw !== null && String(raw).trim() !== '' ? raw : '200';
});

const makeupCardDailyLimit = computed(() => {
  const limit = Number(checkInInfo.value?.makeupCardDailyLimit ?? 1);
  return Number.isFinite(limit) && limit > 0 ? Math.floor(limit) : 1;
});

const makeupCardGrantedToday = computed(() => {
  const granted = Number(checkInInfo.value?.makeupCardGrantedToday ?? 0);
  return Number.isFinite(granted) && granted > 0 ? Math.floor(granted) : 0;
});

const makeupButtonText = computed(() => {
  if (makeupCards.value > 0) {
    return t('activity.makeupCardBtn', { count: makeupCards.value });
  }
  return t('activity.makeupBtn', { cost: makeupCheckInCost.value });
});

const checkInMinRecharge = computed(
  () => checkInInfo.value?.minRecharge || checkinMinRecharge.value,
);
const isCheckInRechargeEnough = computed(() => {
  const today = checkInInfo.value?.todayRecharge ?? '0';
  const min = checkInMinRecharge.value || '100';
  return compareMoney(today, min) >= 0;
});
const checkInButtonText = computed(() => {
  if (checkInInfo.value?.claimedToday) return '今日已领取签到奖励';
  if (!isCheckInRechargeEnough.value) {
    return `去充值 ${currencySymbol.value}${formatMoney(checkInMinRecharge.value, 0)} 解锁今日签到`;
  }
  return '立即签到领奖';
});

function handleCheckInPrimaryAction(): void {
  if (checkInInfo.value?.claimedToday) return;
  if (!isCheckInRechargeEnough.value) {
    void hapticLight();
    void router.push('/recharge');
    return;
  }
  void handleClaimCheckIn();
}
const checkInTiers = computed(() => {
  return checkInInfo.value?.tiers?.length ? checkInInfo.value.tiers : DEFAULT_CHECKIN_TIERS;
});

function isCheckInDayClaimed(day: number): boolean {
  const streak = checkInInfo.value?.streakDays ?? 0;
  if (streak <= 0) return false;
  const cycleDay = ((streak - 1) % 7) + 1;
  return day <= cycleDay;
}

function isCheckInDayCurrent(day: number): boolean {
  if (checkInInfo.value?.claimedToday) return false;
  const streak = checkInInfo.value?.streakDays ?? 0;
  const nextDay = (streak % 7) + 1;
  return day === nextDay;
}

async function fetchCheckIn(): Promise<void> {
  if (loadingCheckIn.value) return;
  loadingCheckIn.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const [data] = await Promise.all([
      activityApi.getCheckInInfo(),
      refreshPublicConfig(true),
    ]);
    if (epoch !== authStore.sessionEpoch) return;
    checkInInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载签到信息失败');
  } finally {
    loadingCheckIn.value = false;
  }
}

async function handleClaimCheckIn(): Promise<void> {
  if (submittingCheckIn.value) return;
  submittingCheckIn.value = true;
  try {
    const res = await activityApi.claimCheckIn();
    showSuccessToast(`签到成功，获得 ${currencySymbol.value} ${formatMoney(res.rewardAmount)}`);
    await fetchCheckIn();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '签到领奖失败');
  } finally {
    submittingCheckIn.value = false;
  }
}

async function handleMakeupCheckIn(): Promise<void> {
  if (makingUpCheckIn.value || submittingCheckIn.value) return;
  void hapticLight();
  const usingCard = makeupCards.value > 0;
  try {
    await showConfirmDialog({
      title: t('activity.makeupConfirmTitle'),
      message: usingCard
        ? t('activity.makeupConfirmCardMsg', { count: makeupCards.value })
        : t('activity.makeupConfirmScoreMsg', { cost: makeupCheckInCost.value }),
      confirmButtonText: t('common.confirm'),
      cancelButtonText: t('common.cancel'),
    });
  } catch {
    return;
  }

  makingUpCheckIn.value = true;
  try {
    const res = await activityApi.makeupCheckIn();
    void hapticSuccess();
    const rewardSuffix =
      res.rewardAmount && Number(res.rewardAmount) > 0
        ? t('activity.makeupRewardSuffix', {
            symbol: currencySymbol.value,
            amount: formatMoney(res.rewardAmount),
          })
        : '';
    const usedCard =
      typeof res.usedMakeupCard === 'boolean' ? res.usedMakeupCard : usingCard;
    const remainingCards =
      res.remainingMakeupCards !== undefined &&
      res.remainingMakeupCards !== null &&
      Number.isFinite(Number(res.remainingMakeupCards))
        ? Math.max(0, Math.floor(Number(res.remainingMakeupCards)))
        : Math.max(0, makeupCards.value - 1);
    const rawScoreCost = res.scoreCost ?? res.costScore;
    const deductedScore =
      rawScoreCost !== undefined &&
      rawScoreCost !== null &&
      Number.isFinite(Number(rawScoreCost))
        ? Math.max(0, Math.floor(Number(rawScoreCost)))
        : makeupCheckInCost.value;
    const baseMsg = usedCard
      ? t('activity.makeupSuccessCard', { remaining: remainingCards })
      : t('activity.makeupSuccessScore', { cost: deductedScore });
    showSuccessToast(`${baseMsg}${rewardSuffix}`);
    await fetchCheckIn();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    makingUpCheckIn.value = false;
  }
}

/* ---------- 客户端/桌面安装见面礼 ---------- */
const APP_INSTALL_CLAIMED_KEY = 'h5_app_install_bonus_claimed';
const claimingAppInstall = ref(false);
const appInstallReward = ref('8.00');
const appInstallClaimed = ref(
  (() => {
    try {
      return localStorage.getItem(APP_INSTALL_CLAIMED_KEY) === '1';
    } catch {
      return false;
    }
  })(),
);

async function handleClaimAppInstallBonus(): Promise<void> {
  if (claimingAppInstall.value || appInstallClaimed.value) return;
  void hapticLight();
  claimingAppInstall.value = true;
  try {
    const res = await activityApi.claimAppInstallBonus();
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? '8.00';
    appInstallReward.value = reward;
    appInstallClaimed.value = true;
    try {
      localStorage.setItem(APP_INSTALL_CLAIMED_KEY, '1');
    } catch {
      // 忽略存储写入失败
    }
    showSuccessToast(`领取成功，获得 ${currencySymbol.value} ${formatMoney(reward)} 见面礼`);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '安装见面礼领取失败');
  } finally {
    claimingAppInstall.value = false;
  }
}

function handleDownloadApkHint(): void {
  void hapticLight();
  showToast('请点击页面底部「下载 App」或联系在线客服获取最新官方 APK 安装包');
}

function handleAddHomeScreenHint(): void {
  void hapticLight();
  showToast('请使用浏览器菜单中的「添加到主屏幕 / 安装应用」完成桌面快捷方式创建');
}

/* ---------- 首充礼包 ---------- */
const firstRechargeInfo = ref<FirstRechargeInfo | null>(null);
const loadingFirstRecharge = ref(false);
const claimingFirstRecharge = ref(false);

const firstRechargeTiers = computed(() => {
  return firstRechargeInfo.value?.tiers?.length
    ? firstRechargeInfo.value.tiers
    : DEFAULT_FIRST_RECHARGE_TIERS;
});

function isTierQualified(tier: FirstRechargeTier): boolean {
  if (typeof tier.qualified === 'boolean') return tier.qualified;
  return compareMoney(firstRechargeInfo.value?.firstRechargeAmount, tier.minAmount) >= 0;
}

async function fetchFirstRecharge(): Promise<void> {
  if (loadingFirstRecharge.value) return;
  loadingFirstRecharge.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getFirstRechargeInfo();
    if (epoch !== authStore.sessionEpoch) return;
    firstRechargeInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载首充礼包失败');
  } finally {
    loadingFirstRecharge.value = false;
  }
}

async function handleClaimFirstRecharge(): Promise<void> {
  if (claimingFirstRecharge.value) return;
  claimingFirstRecharge.value = true;
  try {
    const res = await activityApi.claimFirstRecharge();
    showSuccessToast(`领取成功，获得 ${currencySymbol.value} ${formatMoney(res.rewardAmount)}`);
    await fetchFirstRecharge();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '首充礼包领取失败');
  } finally {
    claimingFirstRecharge.value = false;
  }
}

/* ---------- 幸运大转盘 ---------- */
const turntableInfo = ref<TurntableInfo | null>(null);
const loadingTurntable = ref(false);
const spinning = ref(false);
const activeSlotNo = ref<number | null>(null);
let spinTimer: number | null = null;

const turntableSlots = computed(() => {
  return turntableInfo.value?.slots?.length ? turntableInfo.value.slots : DEFAULT_TURNTABLE_SLOTS;
});

function getSlotByNo(slotNo: number): TurntableSlot | undefined {
  return turntableSlots.value.find((s) => s.slotNo === slotNo);
}

function clearSpinTimer(): void {
  if (spinTimer !== null) {
    window.clearInterval(spinTimer);
    spinTimer = null;
  }
}

async function fetchTurntable(): Promise<void> {
  if (loadingTurntable.value) return;
  loadingTurntable.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getTurntableInfo();
    if (epoch !== authStore.sessionEpoch) return;
    turntableInfo.value = data;
    if (data.todaySlotNo) {
      activeSlotNo.value = data.todaySlotNo;
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载大转盘失败');
  } finally {
    loadingTurntable.value = false;
  }
}

async function handleSpin(): Promise<void> {
  if (spinning.value) return;
  spinning.value = true;
  let step = activeSlotNo.value ?? 1;

  clearSpinTimer();
  spinTimer = window.setInterval(() => {
    step = (step % 8) + 1;
    activeSlotNo.value = step;
  }, 90);

  try {
    const res = await activityApi.spinTurntable();
    await new Promise((resolve) => window.setTimeout(resolve, 650));
    clearSpinTimer();
    activeSlotNo.value = res.slotNo;
    showSuccessToast(`恭喜抽中 ${res.label || '幸运奖励'} ${currencySymbol.value} ${formatMoney(res.rewardAmount)}`);
    await fetchTurntable();
  } catch (error) {
    clearSpinTimer();
    activeSlotNo.value = null;
    showToast(error instanceof ApiError ? error.message : '抽奖失败');
  } finally {
    spinning.value = false;
  }
}

/* ---------- 新会员礼包 ---------- */
const newUserList = ref<NewUserGiftItem[]>([]);
const newUserTotalBet = ref('0.00');
const loadingNewUser = ref(false);
const actingGiftGearNo = ref<number | null>(null);

function formatNewUserStatus(status: number): {
  label: string;
  tagType: 'default' | 'primary' | 'success' | 'warning' | 'danger';
} {
  switch (status) {
    case 0:
      return { label: '可申请', tagType: 'primary' };
    case 1:
      return { label: '未达标', tagType: 'default' };
    case 2:
      return { label: '审核中', tagType: 'warning' };
    case 3:
      return { label: '待领取', tagType: 'primary' };
    case 4:
      return { label: '已拒绝', tagType: 'danger' };
    case 5:
      return { label: '已领取', tagType: 'success' };
    default:
      return { label: '未达标', tagType: 'default' };
  }
}

async function fetchNewUserGifts(): Promise<void> {
  if (loadingNewUser.value) return;
  loadingNewUser.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getNewUserGifts();
    if (epoch !== authStore.sessionEpoch) return;
    if (Array.isArray(data)) {
      newUserList.value = data.length ? data : DEFAULT_NEW_USER_GIFTS;
    } else {
      newUserList.value = data.items?.length ? data.items : DEFAULT_NEW_USER_GIFTS;
      newUserTotalBet.value = data.totalValidBet || '0.00';
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载新会员礼包失败');
  } finally {
    loadingNewUser.value = false;
  }
}

async function handleApplyNewUser(gift: NewUserGiftItem): Promise<void> {
  if (actingGiftGearNo.value !== null) return;
  actingGiftGearNo.value = gift.gearNo;
  try {
    await activityApi.applyNewUserGift({ gearNo: gift.gearNo });
    showSuccessToast('已提交申请，请等待后台审核');
    await fetchNewUserGifts();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '申请失败');
  } finally {
    actingGiftGearNo.value = null;
  }
}

async function handleClaimNewUser(gift: NewUserGiftItem): Promise<void> {
  if (actingGiftGearNo.value !== null) return;
  actingGiftGearNo.value = gift.gearNo;
  try {
    const res = await activityApi.claimNewUserGift({ id: gift.id, gearNo: gift.gearNo });
    showSuccessToast(`领取成功，已入账 ${currencySymbol.value} ${formatMoney(res.rewardAmount)}`);
    await fetchNewUserGifts();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '领取失败');
  } finally {
    actingGiftGearNo.value = null;
  }
}

/* ---------- 锦标赛 ---------- */
const championships = ref<ChampionshipItem[]>([]);
const loadingChamp = ref(false);
const applyingChampId = ref<string | null>(null);

const ranksVisible = ref(false);
const loadingRanks = ref(false);
const currentChamp = ref<ChampionshipItem | null>(null);
const champRanks = ref<ChampionshipRankItem[]>([]);
const champRankTiers = ref<ChampionshipRewardTier[]>([]);
const champMyRank = ref<number | null>(null);
const champMyBet = ref<string>('0');
const champGapToPrev = ref<string | number | null>(null);
const champPrevBet = ref<string | number | null>(null);

const DEFAULT_CHAMP_TIERS: Array<{ label: string; rateText: string }> = [
  { label: '第1名', rateText: '50%' },
  { label: '第2名', rateText: '30%' },
  { label: '第3名', rateText: '20%' },
];

function formatRatePercentText(raw: number | string | undefined): string {
  if (raw === undefined || raw === null || raw === '') return '';
  const num = Number(raw);
  if (!Number.isFinite(num)) return String(raw);
  const pct = num <= 1 ? num * 100 : num;
  return `${Number.isInteger(pct) ? pct : pct.toFixed(1)}%`;
}

function getChampRewardTiers(
  tiers?: ChampionshipRewardTier[],
  jsonStr?: string,
): Array<{ label: string; rateText: string }> {
  let list = tiers;
  if ((!list || list.length === 0) && jsonStr) {
    try {
      const parsed = JSON.parse(jsonStr);
      if (Array.isArray(parsed)) list = parsed;
    } catch {
      list = undefined;
    }
  }
  if (!list || list.length === 0) return DEFAULT_CHAMP_TIERS;
  return list.map((t, idx) => {
    const label =
      t.label ||
      (t.rankFrom && t.rankTo && t.rankFrom !== t.rankTo
        ? `第${t.rankFrom}-${t.rankTo}名`
        : `第${t.rank ?? t.rankFrom ?? idx + 1}名`);
    const rateText = formatRatePercentText(t.rate ?? t.percent ?? t.ratio ?? t.rewardRate) || '0%';
    return { label, rateText };
  });
}

function getChampGapProgress(
  myBetRaw?: string | number,
  gapRaw?: string | number | null,
  prevBetRaw?: string | number | null,
  myRank?: number | null,
): { percent: number; gapText: string; isFirst: boolean } {
  if (myRank === 1) {
    return { percent: 100, gapText: '当前领跑榜首，继续保持！', isFirst: true };
  }
  const myBet = Number(myBetRaw ?? 0);
  const gap = gapRaw !== undefined && gapRaw !== null ? Number(gapRaw) : NaN;
  const prevBet = prevBetRaw !== undefined && prevBetRaw !== null ? Number(prevBetRaw) : NaN;

  if (Number.isFinite(gap) && gap > 0) {
    const denominator = Number.isFinite(prevBet) && prevBet > 0 ? prevBet : myBet + gap;
    const rawPct = denominator > 0 ? (myBet / denominator) * 100 : 0;
    const percent = myBet > 0 ? Math.min(99, Math.max(6, Math.round(rawPct))) : 0;
    return {
      percent,
      gapText: `距上一名还差 ${currencySymbol.value} ${formatMoney(gap)} 有效投注`,
      isFirst: false,
    };
  }
  if (Number.isFinite(gap) && gap === 0 && myRank && myRank > 1) {
    return { percent: 99, gapText: '与上一名有效投注持平，再下一注即可反超！', isFirst: false };
  }
  return {
    percent: myBet > 0 ? 15 : 0,
    gapText: '持续有效投注即可冲刺更高名次',
    isFirst: false,
  };
}

const champPopupTiers = computed(() =>
  getChampRewardTiers(
    champRankTiers.value.length > 0 ? champRankTiers.value : currentChamp.value?.rewardTiers,
    currentChamp.value?.rewardTiersJson,
  ),
);

const champPopupGapProgress = computed(() =>
  getChampGapProgress(champMyBet.value, champGapToPrev.value, champPrevBet.value, champMyRank.value),
);

function isBotRankRow(row: ChampionshipRankItem): boolean {
  return Boolean(row.isBot || row.isVirtual || row.virtual || row.bot || Number(row.userId) < 0);
}

function isMeRankRow(row: ChampionshipRankItem): boolean {
  if (row.isMe || row.currentUser) return true;
  if (champMyRank.value && row.rank === champMyRank.value && !isBotRankRow(row)) return true;
  return false;
}

function formatChampStatus(status: number): {
  label: string;
  tagType: 'default' | 'primary' | 'success' | 'warning';
} {
  if (status === 1) return { label: '进行中', tagType: 'success' };
  if (status === 2) return { label: '已结束', tagType: 'default' };
  return { label: '未开始', tagType: 'warning' };
}

async function fetchChampionships(): Promise<void> {
  if (loadingChamp.value) return;
  loadingChamp.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getChampionshipList();
    if (epoch !== authStore.sessionEpoch) return;
    championships.value = data ?? [];
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载锦标赛列表失败');
  } finally {
    loadingChamp.value = false;
  }
}

async function handleApplyChamp(item: ChampionshipItem): Promise<void> {
  if (applyingChampId.value) return;
  applyingChampId.value = item.id;
  try {
    await activityApi.applyChampionship(item.id);
    showSuccessToast('报名成功，下注即可实时累计排名');
    await fetchChampionships();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '锦标赛报名失败');
  } finally {
    applyingChampId.value = null;
  }
}

async function openRanksPopup(item: ChampionshipItem): Promise<void> {
  currentChamp.value = item;
  ranksVisible.value = true;
  loadingRanks.value = true;
  champRanks.value = [];
  champRankTiers.value = item.rewardTiers ?? [];
  champMyRank.value = item.myRank ?? null;
  champMyBet.value = item.myBetAmount ?? '0';
  champGapToPrev.value = item.gapToPrev ?? null;
  champPrevBet.value = item.prevBetAmount ?? null;
  try {
    const res = await activityApi.getChampionshipRanks(item.id);
    if (Array.isArray(res)) {
      champRanks.value = res;
    } else {
      champRanks.value = res.ranks ?? res.list ?? [];
      if (res.rewardTiers && res.rewardTiers.length > 0) {
        champRankTiers.value = res.rewardTiers;
      } else if (res.rewardTiersJson) {
        champRankTiers.value = getChampRewardTiers(undefined, res.rewardTiersJson).map((t, i) => ({
          rank: i + 1,
          label: t.label,
          rate: t.rateText,
        }));
      }
      if (res.myRank !== undefined) champMyRank.value = res.myRank;
      if (res.myBetAmount !== undefined) champMyBet.value = String(res.myBetAmount);
      if (res.gapToPrev !== undefined) champGapToPrev.value = res.gapToPrev;
      if (res.prevBetAmount !== undefined) champPrevBet.value = res.prevBetAmount;
    }

    // 兜底：若接口仅返回数组且未显式返回 gapToPrev，尝试从榜单自身推导
    if (champRanks.value.length > 0) {
      const meIdx = champRanks.value.findIndex((r) => r.isMe || r.currentUser);
      if (meIdx >= 0) {
        const meRow = champRanks.value[meIdx];
        if (!champMyRank.value) champMyRank.value = meRow.rank;
        if (!isPositiveMoney(champMyBet.value)) champMyBet.value = meRow.betAmount;
        if (meIdx > 0 && (champGapToPrev.value === null || champGapToPrev.value === undefined)) {
          const prevRow = champRanks.value[meIdx - 1];
          champPrevBet.value = prevRow.betAmount;
          const diff = Math.max(0, Number(prevRow.betAmount) - Number(meRow.betAmount));
          champGapToPrev.value = diff.toFixed(2);
        }
      }
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载排行榜失败');
  } finally {
    loadingRanks.value = false;
  }
}

/* ---------- 首充当日净负盈利兜底包 ---------- */
const firstLossBackInfo = ref<FirstLossBackInfo | null>(null);
const loadingFirstLossBack = ref(false);
const claimingFirstLossBack = ref(false);

const firstLossNetLoss = computed(
  () => firstLossBackInfo.value?.netLoss ?? firstLossBackInfo.value?.lossAmount ?? '0.00',
);
const firstLossCap = computed(
  () => firstLossBackInfo.value?.maxReward ?? firstLossBackInfo.value?.capAmount ?? '188.00',
);
const firstLossRateText = computed(() => {
  const raw = firstLossBackInfo.value?.rebateRate ?? firstLossBackInfo.value?.rate;
  return formatRatePercentText(raw ?? 0.1) || '10%';
});
const firstLossRewardAmount = computed(
  () => firstLossBackInfo.value?.rewardAmount ?? '0.00',
);
const canClaimFirstLossBack = computed(() => {
  const info = firstLossBackInfo.value;
  if (!info || info.enabled === false || info.claimed) return false;
  if (info.eligible === false) return false;
  return isPositiveMoney(firstLossRewardAmount.value);
});
const firstLossStatusMeta = computed<{
  label: string;
  tagType: 'default' | 'primary' | 'success' | 'warning';
}>(() => {
  const info = firstLossBackInfo.value;
  if (info?.claimed) return { label: '已领取', tagType: 'success' };
  if (info?.enabled === false) return { label: '暂未开启', tagType: 'default' };
  if (canClaimFirstLossBack.value) return { label: '可领取', tagType: 'primary' };
  return { label: '未达标', tagType: 'warning' };
});
const firstLossIneligibleHint = computed(() => {
  const info = firstLossBackInfo.value;
  if (!info) return '正在同步首充包赔资格...';
  if (info.reason || info.statusText) return info.reason || info.statusText || '';
  if (info.enabled === false) return '当前首充包赔活动暂未开启，请留意官方公告。';
  if (!isPositiveMoney(info.firstRechargeAmount ?? 0)) {
    return '尚未检测到首充记录，完成首笔充值后即可参与当日净负盈利包赔。';
  }
  if (!isPositiveMoney(firstLossNetLoss.value)) {
    return '首充当日暂无净负盈利，无需包赔（盈利状态下祝您继续长红！）。';
  }
  return '暂未达到首充包赔领取条件，请确认首充当日有效投注结算状态。';
});

async function fetchFirstLossBack(): Promise<void> {
  if (loadingFirstLossBack.value) return;
  loadingFirstLossBack.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getFirstLossBack();
    if (epoch !== authStore.sessionEpoch) return;
    firstLossBackInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载首充包赔信息失败');
  } finally {
    loadingFirstLossBack.value = false;
  }
}

async function handleClaimFirstLossBack(): Promise<void> {
  if (claimingFirstLossBack.value || !canClaimFirstLossBack.value) return;
  void hapticLight();
  claimingFirstLossBack.value = true;
  try {
    const res = await activityApi.claimFirstLossBack();
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? firstLossRewardAmount.value;
    showSuccessToast(`已成功领取首充包赔体验金 ${currencySymbol.value} ${formatMoney(reward)}`);
    await fetchFirstLossBack();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '领取首充包赔失败');
  } finally {
    claimingFirstLossBack.value = false;
  }
}

/* ---------- 口令红包 ---------- */
const giftCodeInput = ref('');
const redeemingGiftCode = ref(false);
const lastGiftCodeResult = ref<GiftCodeRedeemResult | null>(null);

function fillExampleGiftCode(code: string): void {
  void hapticLight();
  giftCodeInput.value = code;
}

async function handleRedeemGiftCode(): Promise<void> {
  const code = giftCodeInput.value.trim();
  if (!code || redeemingGiftCode.value) return;
  void hapticLight();
  redeemingGiftCode.value = true;
  try {
    const res = await activityApi.redeemGiftCode(code);
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? '0';
    lastGiftCodeResult.value = { ...res, code: res.code || code };
    giftCodeInput.value = '';
    showSuccessToast(`兑换成功，获得 ${currencySymbol.value} ${formatMoney(reward)}`);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '口令核销失败，请检查口令是否正确');
  } finally {
    redeemingGiftCode.value = false;
  }
}

/* ---------- 裂变转盘 ---------- */
const pddWheelInfo = ref<PddWheelInfo | null>(null);
const loadingPddWheel = ref(false);
const spinningPdd = ref(false);
const claimingPdd = ref(false);

const pddWheelTarget = computed(() => pddWheelInfo.value?.targetAmount || '100.00');

const pddWheelPercent = computed(() => {
  const target = toDecimal(pddWheelTarget.value);
  if (target.lte(0)) return 0;
  const current = toDecimal(pddWheelInfo.value?.currentAmount);
  const pct = current.div(target).mul(100);
  if (pct.lte(0)) return 0;
  if (pct.gte(100)) return 100;
  return Number(pct.toFixed(1));
});

const pddWheelRemaining = computed(() => {
  const diff = toDecimal(pddWheelTarget.value).minus(toDecimal(pddWheelInfo.value?.currentAmount));
  return diff.gt(0) ? diff.toFixed(2) : '0.00';
});

const canClaimPddWheel = computed(() => {
  const info = pddWheelInfo.value;
  if (!info || info.status === 2) return false;
  if (info.status === 1) return true;
  return compareMoney(info.currentAmount, pddWheelTarget.value) >= 0;
});

const pddWheelStatusMeta = computed<{
  label: string;
  tagType: 'default' | 'primary' | 'success' | 'warning';
}>(() => {
  const status = pddWheelInfo.value?.status;
  if (status === 1 || canClaimPddWheel.value) {
    return { label: '可一键领奖', tagType: 'success' };
  }
  if (status === 2) {
    return { label: '本轮已领取', tagType: 'default' };
  }
  return { label: '集奖冲刺中', tagType: 'warning' };
});

async function fetchPddWheel(): Promise<void> {
  if (loadingPddWheel.value) return;
  loadingPddWheel.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.fetchPddWheelInfo();
    if (epoch !== authStore.sessionEpoch) return;
    pddWheelInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载裂变转盘失败');
  } finally {
    loadingPddWheel.value = false;
  }
}

async function handleSpinPddWheel(): Promise<void> {
  if (spinningPdd.value || claimingPdd.value) return;
  void hapticLight();
  spinningPdd.value = true;
  try {
    const res = await activityApi.spinPddWheel();
    void hapticSuccess();
    const delta = res.spinAmount ?? res.recentPrize ?? '0';
    showSuccessToast(`进度 +${currencySymbol.value} ${formatMoney(delta)}`);
    await fetchPddWheel();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '裂变转盘抽奖失败');
  } finally {
    spinningPdd.value = false;
  }
}

async function handleClaimPddWheel(): Promise<void> {
  if (claimingPdd.value || spinningPdd.value || !canClaimPddWheel.value) return;
  void hapticLight();
  claimingPdd.value = true;
  try {
    const res = await activityApi.claimPddWheel();
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? pddWheelTarget.value;
    showSuccessToast(`领奖成功，已入账 ${currencySymbol.value} ${formatMoney(reward)}`);
    await fetchPddWheel();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '裂变转盘领奖失败');
  } finally {
    claimingPdd.value = false;
  }
}

/* ---------- 任务中心 ---------- */
const taskOverview = ref<ActivityTaskOverview | null>(null);
const activityTasks = ref<ActivityTaskItem[]>([]);
const loadingTasks = ref(false);
const claimingTaskId = ref<string | null>(null);

function getTaskCurrentBet(task: ActivityTaskItem): string {
  if (task.currentBet !== undefined) return task.currentBet;
  return task.taskType === 'WEEKLY'
    ? taskOverview.value?.weeklyBet || '0.00'
    : taskOverview.value?.dailyBet || '0.00';
}

function getTaskPercent(task: ActivityTaskItem): number {
  const target = toDecimal(task.targetBet);
  if (target.lte(0)) return 0;
  const pct = toDecimal(getTaskCurrentBet(task)).div(target).mul(100);
  if (pct.lte(0)) return 0;
  if (pct.gte(100)) return 100;
  return Number(pct.toFixed(0));
}

function isTaskClaimed(task: ActivityTaskItem): boolean {
  return Boolean(task.claimed) || task.status === 2;
}

function isTaskClaimable(task: ActivityTaskItem): boolean {
  if (isTaskClaimed(task)) return false;
  if (typeof task.canClaim === 'boolean') return task.canClaim;
  if (task.status === 1) return true;
  return compareMoney(getTaskCurrentBet(task), task.targetBet) >= 0;
}

const claimableTaskCount = computed(
  () => activityTasks.value.filter((item) => isTaskClaimable(item)).length,
);

async function fetchTasks(): Promise<void> {
  if (loadingTasks.value) return;
  loadingTasks.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.fetchActivityTasks();
    if (epoch !== authStore.sessionEpoch) return;
    if (Array.isArray(data)) {
      taskOverview.value = null;
      activityTasks.value = data;
    } else {
      taskOverview.value = data;
      activityTasks.value = data.tasks ?? data.items ?? [];
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载任务中心失败');
  } finally {
    loadingTasks.value = false;
  }
}

async function handleClaimTask(task: ActivityTaskItem): Promise<void> {
  if (claimingTaskId.value !== null || !isTaskClaimable(task)) return;
  void hapticLight();
  claimingTaskId.value = String(task.id);
  try {
    const res = await activityApi.claimActivityTask(task.id);
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? task.rewardAmount;
    showSuccessToast(`任务奖励已入账 ${currencySymbol.value} ${formatMoney(reward)}`);
    await fetchTasks();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '领取任务奖励失败');
  } finally {
    claimingTaskId.value = null;
  }
}

/* ---------- 亏损救济金 ---------- */
const reliefInfo = ref<ReliefInfo | null>(null);
const loadingRelief = ref(false);
const claimingRelief = ref(false);

const reliefTiers = computed<ReliefTierItem[]>(() => reliefInfo.value?.tiers ?? []);

const reliefRewardAmount = computed(() => reliefInfo.value?.rewardAmount ?? '0.00');

const canClaimRelief = computed(() => {
  const info = reliefInfo.value;
  if (!info || info.claimed || !info.eligible) return false;
  return isPositiveMoney(reliefRewardAmount.value);
});

function isReliefTierMatched(tier: ReliefTierItem): boolean {
  if (!isPositiveMoney(reliefRewardAmount.value)) return false;
  return compareMoney(tier.rewardAmount, reliefRewardAmount.value) === 0;
}

async function fetchRelief(): Promise<void> {
  if (loadingRelief.value) return;
  loadingRelief.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.fetchReliefInfo();
    if (epoch !== authStore.sessionEpoch) return;
    reliefInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载救济金信息失败');
  } finally {
    loadingRelief.value = false;
  }
}

async function handleClaimRelief(): Promise<void> {
  if (claimingRelief.value || !canClaimRelief.value) return;
  void hapticLight();
  claimingRelief.value = true;
  try {
    const res = await activityApi.claimRelief();
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? reliefRewardAmount.value;
    showSuccessToast(`救济金已入账 ${currencySymbol.value} ${formatMoney(reward)}`);
    await fetchRelief();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '领取救济金失败');
  } finally {
    claimingRelief.value = false;
  }
}

/* ---------- 专享福利（绑卡送礼与老会员回归） ---------- */
const specialBonuses = ref<SpecialBonusesInfo | null>(null);
const loadingSpecial = ref(false);
const claimingBindCard = ref(false);
const claimingReturnBonus = ref(false);

const bindCardAmount = computed(() => {
  const info = specialBonuses.value;
  return info?.bindCard?.bonusAmount ?? info?.bindCard?.amount ?? info?.bindCardBonusAmount ?? '8.00';
});

const bindCardClaimed = computed(() => {
  const info = specialBonuses.value;
  if (!info) return false;
  return Boolean(
    info.bindCard?.claimed ?? info.bindCardClaimed ?? info.bindCard?.status === 'CLAIMED',
  );
});

const bindCardBound = computed(() => {
  const info = specialBonuses.value;
  if (!info) return false;
  if (info.bindCard?.status === 'NOT_BOUND') return false;
  if (info.bindCard?.status === 'CLAIMABLE' || info.bindCard?.status === 'CLAIMED') return true;
  return Boolean(
    info.bindCard?.hasBankCard ??
      info.bindCard?.hasBoundCard ??
      info.bindCard?.boundCard ??
      info.hasBoundCard ??
      info.bindCard?.eligible,
  );
});

const returnBonusAmount = computed(() => {
  const info = specialBonuses.value;
  return info?.returnBonus?.bonusAmount ?? info?.returnBonus?.amount ?? info?.returnBonusAmount ?? '0.00';
});

const returnBonusClaimed = computed(() => {
  const info = specialBonuses.value;
  if (!info) return false;
  return Boolean(
    info.returnBonus?.claimed ?? info.returnBonusClaimed ?? info.returnBonus?.status === 'CLAIMED',
  );
});

const returnBonusEligible = computed(() => {
  const info = specialBonuses.value;
  if (!info || returnBonusClaimed.value) return false;
  if (info.returnBonus?.status === 'CLAIMABLE') return true;
  return Boolean(info.returnBonus?.eligible ?? info.returnBonusEligible);
});

function goBindCardPage(): void {
  void hapticLight();
  void router.push('/bank-cards');
}

async function fetchSpecialBonuses(): Promise<void> {
  if (loadingSpecial.value) return;
  loadingSpecial.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getSpecialBonuses();
    if (epoch !== authStore.sessionEpoch) return;
    specialBonuses.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingSpecial.value = false;
  }
}

async function handleClaimBindCard(): Promise<void> {
  if (claimingBindCard.value || bindCardClaimed.value || !bindCardBound.value) return;
  void hapticLight();
  claimingBindCard.value = true;
  try {
    const res = await activityApi.claimBindCardBonus();
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? bindCardAmount.value;
    showSuccessToast(t('activity.bindCardClaimSuccess', { amount: formatMoney(reward) }));
    await fetchSpecialBonuses();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claimingBindCard.value = false;
  }
}

async function handleClaimReturnBonus(): Promise<void> {
  if (claimingReturnBonus.value || returnBonusClaimed.value || !returnBonusEligible.value) return;
  void hapticLight();
  claimingReturnBonus.value = true;
  try {
    const res = await activityApi.claimReturnBonus();
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? returnBonusAmount.value;
    showSuccessToast(t('activity.returnBonusClaimSuccess', { amount: formatMoney(reward) }));
    await fetchSpecialBonuses();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claimingReturnBonus.value = false;
  }
}

/* ---------- 超级大奖 ---------- */
const superJackpots = ref<SuperJackpotItem[]>([]);
const loadingJackpots = ref(false);
const claimingJackpotId = ref<string | number | null>(null);

function isJackpotClaimed(item: SuperJackpotItem): boolean {
  return Boolean(item.claimed || item.status === 'CLAIMED' || item.status === 1);
}

function isJackpotClaimable(item: SuperJackpotItem): boolean {
  if (isJackpotClaimed(item)) return false;
  if (item.canClaim !== undefined) return Boolean(item.canClaim);
  if (item.eligible !== undefined) return Boolean(item.eligible);
  return item.status === undefined || item.status === 'CLAIMABLE' || item.status === 0;
}

async function fetchSuperJackpots(): Promise<void> {
  if (loadingJackpots.value) return;
  loadingJackpots.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const res = await activityApi.getSuperJackpots();
    if (epoch !== authStore.sessionEpoch) return;
    superJackpots.value = Array.isArray(res) ? res : (res.list ?? res.records ?? []);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingJackpots.value = false;
  }
}

async function handleClaimSuperJackpot(item: SuperJackpotItem): Promise<void> {
  if (claimingJackpotId.value !== null || !isJackpotClaimable(item)) return;
  void hapticLight();
  claimingJackpotId.value = item.id;
  try {
    const res = await activityApi.claimSuperJackpot(item.id);
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? item.rewardAmount ?? item.bonusAmount ?? item.amount;
    showSuccessToast(t('activity.superJackpotClaimSuccess', { amount: formatMoney(reward) }));
    await fetchSuperJackpots();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claimingJackpotId.value = null;
  }
}

function loadTabData(tab: ActivityTabName): void {
  switch (tab) {
    case 'check-in':
      void fetchCheckIn();
      break;
    case 'first-recharge':
      void fetchFirstRecharge();
      break;
    case 'turntable':
      void fetchTurntable();
      break;
    case 'new-user':
      void fetchNewUserGifts();
      break;
    case 'first-loss-back':
      void fetchFirstLossBack();
      break;
    case 'championship':
      void fetchChampionships();
      break;
    case 'gift-code':
      break;
    case 'pdd-wheel':
      void fetchPddWheel();
      break;
    case 'tasks':
      void fetchTasks();
      break;
    case 'relief':
      void fetchRelief();
      break;
    case 'special-bonus':
      void fetchSpecialBonuses();
      break;
    case 'super-jackpot':
      void fetchSuperJackpots();
      break;
    case 'invitation-bonus':
      void fetchInvitationBonus();
      break;
    case 'daily-rank':
      void fetchDailyRank();
      break;
    case 'piggy-bank':
      void fetchPiggyBank();
      break;
    case 'redeposit-bonus':
      void fetchRedepositBonus();
      break;
    case 'app-install':
      break;
  }
}

/* ---------- 邀请阶梯奖 ---------- */
const invitationInfo = ref<InvitationBonusInfo | null>(null);
const loadingInvitation = ref(false);
const claimingInvitationId = ref<string | null>(null);

const validInviteCount = computed(
  () =>
    invitationInfo.value?.qualifiedCount ??
    invitationInfo.value?.validInviteCount ??
    invitationInfo.value?.effectiveInviteCount ??
    invitationInfo.value?.inviteCount ??
    0,
);

const invitationTiers = computed<InvitationTierItem[]>(
  () => invitationInfo.value?.tiers ?? invitationInfo.value?.list ?? invitationInfo.value?.items ?? [],
);

function getInvitationRequiredCount(tier: InvitationTierItem): number {
  return Number(
    tier.invitedCount ?? tier.inviteCount ?? tier.requiredCount ?? tier.targetCount ?? tier.minInviteCount ?? 0,
  );
}

function getInvitationMinRecharge(tier: InvitationTierItem): string | number {
  return tier.minRechargeAmount ?? tier.minRecharge ?? tier.requiredRecharge ?? '100';
}

function getTierReward(tier: { rewardAmount?: string | number; bonusAmount?: string | number; amount?: string | number }): string | number {
  return tier.rewardAmount ?? tier.bonusAmount ?? tier.amount ?? '0';
}

function isInvitationTierClaimed(tier: InvitationTierItem): boolean {
  return Boolean(tier.claimed || tier.status === 'CLAIMED' || tier.status === 2);
}

function isInvitationTierClaimable(tier: InvitationTierItem): boolean {
  if (isInvitationTierClaimed(tier)) return false;
  if (tier.canClaim !== undefined) return Boolean(tier.canClaim);
  if (tier.eligible !== undefined) return Boolean(tier.eligible);
  if (tier.qualified !== undefined) return Boolean(tier.qualified);
  if (tier.status === 'CLAIMABLE' || tier.status === 1) return true;
  return validInviteCount.value >= getInvitationRequiredCount(tier);
}

async function fetchInvitationBonus(): Promise<void> {
  if (loadingInvitation.value) return;
  loadingInvitation.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getInvitationBonus();
    if (epoch !== authStore.sessionEpoch) return;
    invitationInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingInvitation.value = false;
  }
}

async function handleClaimInvitation(tier: InvitationTierItem): Promise<void> {
  const tierId = tier.id ?? tier.tierId;
  if (claimingInvitationId.value !== null || tierId === undefined || !isInvitationTierClaimable(tier)) return;
  void hapticLight();
  claimingInvitationId.value = String(tierId);
  try {
    const res = await activityApi.claimInvitationBonus(tierId);
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? getTierReward(tier);
    showSuccessToast(t('activity.invitationClaimSuccess', { amount: formatMoney(reward) }));
    await fetchInvitationBonus();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claimingInvitationId.value = null;
  }
}

/* ---------- 每日流水榜 ---------- */
const dailyRankInfo = ref<DailyRankInfo | null>(null);
const loadingDailyRank = ref(false);
const claimingDailyRank = ref(false);

const dailyRankMyBet = computed(
  () => dailyRankInfo.value?.todayBetAmount ?? dailyRankInfo.value?.myTodayBet ?? dailyRankInfo.value?.myBetAmount ?? '0',
);

const dailyRankMyRank = computed(
  () => dailyRankInfo.value?.myTodayRank ?? dailyRankInfo.value?.myRank ?? dailyRankInfo.value?.todayRank ?? null,
);

const dailyRankYesterdayRank = computed(
  () => dailyRankInfo.value?.myYesterdayRank ?? dailyRankInfo.value?.yesterdayRank ?? null,
);

const dailyRankYesterdayReward = computed(
  () =>
    dailyRankInfo.value?.yesterdayBonus ??
    dailyRankInfo.value?.yesterdayReward ??
    dailyRankInfo.value?.rewardAmount ??
    dailyRankInfo.value?.claimableAmount ??
    '0',
);

const isDailyRankYesterdayClaimed = computed(() =>
  Boolean(dailyRankInfo.value?.yesterdayClaimed ?? dailyRankInfo.value?.claimed),
);

const canClaimDailyRank = computed(() => {
  const info = dailyRankInfo.value;
  if (!info || isDailyRankYesterdayClaimed.value) return false;
  if (info.canClaimYesterday !== undefined) return Boolean(info.canClaimYesterday);
  if (info.canClaim !== undefined) return Boolean(info.canClaim);
  if (info.eligible !== undefined) return Boolean(info.eligible);
  return isPositiveMoney(dailyRankYesterdayReward.value);
});

const dailyRankTopBonuses = computed(() => ({
  top1: dailyRankInfo.value?.bonuses?.top1 ?? dailyRankInfo.value?.top1Bonus ?? '188.00',
  top2: dailyRankInfo.value?.bonuses?.top2 ?? dailyRankInfo.value?.top2Bonus ?? '88.00',
  top3: dailyRankInfo.value?.bonuses?.top3 ?? dailyRankInfo.value?.top3Bonus ?? '38.00',
}));

const dailyRankList = computed<DailyRankItem[]>(
  () =>
    dailyRankInfo.value?.todayRanks ??
    dailyRankInfo.value?.ranks ??
    dailyRankInfo.value?.topList ??
    dailyRankInfo.value?.list ??
    dailyRankInfo.value?.leaderboard ??
    [],
);

async function fetchDailyRank(): Promise<void> {
  if (loadingDailyRank.value) return;
  loadingDailyRank.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getDailyRank();
    if (epoch !== authStore.sessionEpoch) return;
    dailyRankInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingDailyRank.value = false;
  }
}

async function handleClaimDailyRank(): Promise<void> {
  if (claimingDailyRank.value || !canClaimDailyRank.value) return;
  void hapticLight();
  claimingDailyRank.value = true;
  try {
    const res = await activityApi.claimDailyRank();
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? dailyRankYesterdayReward.value;
    showSuccessToast(t('activity.dailyRankClaimSuccess', { amount: formatMoney(reward) }));
    await fetchDailyRank();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claimingDailyRank.value = false;
  }
}

/* ---------- 存钱罐 ---------- */
const piggyInfo = ref<PiggyBankInfo | null>(null);
const loadingPiggy = ref(false);
const claimingPiggy = ref(false);

const piggySavedAmount = computed(
  () => piggyInfo.value?.savedAmount ?? piggyInfo.value?.balance ?? piggyInfo.value?.amount ?? '0',
);

const piggySaveRate = computed(
  () => piggyInfo.value?.saveRate ?? piggyInfo.value?.rate ?? piggyInfo.value?.piggyBankRate ?? '0.005',
);

const piggyMinClaim = computed(
  () => piggyInfo.value?.minClaimAmount ?? piggyInfo.value?.minClaim ?? '10.00',
);

const canClaimPiggy = computed(() => {
  if (!piggyInfo.value) return false;
  if (piggyInfo.value.canClaim !== undefined) return Boolean(piggyInfo.value.canClaim);
  return compareMoney(piggySavedAmount.value, piggyMinClaim.value) >= 0;
});

const piggyProgressPercent = computed(() => {
  const saved = toDecimal(piggySavedAmount.value);
  const min = toDecimal(piggyMinClaim.value);
  if (min.lte(0)) return 100;
  const pct = saved.div(min).mul(100).toNumber();
  return Math.max(0, Math.min(100, Math.round(pct)));
});

function formatPiggyRate(rate?: string | number): string {
  if (rate === undefined || rate === null || rate === '') return '0.50%';
  const raw = String(rate).trim();
  if (raw.endsWith('%')) return raw;
  const dec = toDecimal(raw);
  if (dec.gt(0) && dec.lt(0.05)) {
    return `${dec.mul(100).toFixed(2)}%`;
  }
  return `${dec.toFixed(2)}%`;
}

async function fetchPiggyBank(): Promise<void> {
  if (loadingPiggy.value) return;
  loadingPiggy.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getPiggyBank();
    if (epoch !== authStore.sessionEpoch) return;
    piggyInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingPiggy.value = false;
  }
}

async function handleClaimPiggyBank(): Promise<void> {
  if (claimingPiggy.value || !canClaimPiggy.value) return;
  void hapticLight();
  claimingPiggy.value = true;
  try {
    const res = await activityApi.claimPiggyBank();
    void hapticSuccess();
    const reward = res.claimedAmount ?? res.rewardAmount ?? res.amount ?? piggySavedAmount.value;
    showSuccessToast(t('activity.piggyBankClaimSuccess', { amount: formatMoney(reward) }));
    await fetchPiggyBank();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claimingPiggy.value = false;
  }
}

/* ---------- 日常复充 ---------- */
const redepositInfo = ref<RedepositBonusInfo | null>(null);
const loadingRedeposit = ref(false);
const claimingRedepositId = ref<string | null>(null);

const redepositTodayAmount = computed(
  () => redepositInfo.value?.todayRecharge ?? redepositInfo.value?.todayDeposit ?? redepositInfo.value?.redepositAmount ?? '0',
);

const redepositTiers = computed<RedepositTierItem[]>(
  () => redepositInfo.value?.tiers ?? redepositInfo.value?.list ?? redepositInfo.value?.items ?? [],
);

function getRedepositMinAmount(tier: RedepositTierItem): string | number {
  return (
    tier.minRechargeAmount ??
    tier.minRecharge ??
    tier.minAmount ??
    tier.minDeposit ??
    tier.requiredAmount ??
    '0'
  );
}

function isRedepositTierClaimed(tier: RedepositTierItem): boolean {
  return Boolean(tier.claimed || tier.status === 'CLAIMED' || tier.status === 2);
}

function isRedepositTierClaimable(tier: RedepositTierItem): boolean {
  if (isRedepositTierClaimed(tier)) return false;
  if (tier.canClaim !== undefined) return Boolean(tier.canClaim);
  if (tier.eligible !== undefined) return Boolean(tier.eligible);
  if (tier.qualified !== undefined) return Boolean(tier.qualified);
  if (tier.status === 'CLAIMABLE' || tier.status === 1) return true;
  return compareMoney(redepositTodayAmount.value, getRedepositMinAmount(tier)) >= 0;
}

async function fetchRedepositBonus(): Promise<void> {
  if (loadingRedeposit.value) return;
  loadingRedeposit.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await activityApi.getRedepositBonus();
    if (epoch !== authStore.sessionEpoch) return;
    redepositInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingRedeposit.value = false;
  }
}

async function handleClaimRedeposit(tier: RedepositTierItem): Promise<void> {
  const tierId = tier.id ?? tier.tierId;
  if (claimingRedepositId.value !== null || tierId === undefined || !isRedepositTierClaimable(tier)) return;
  void hapticLight();
  claimingRedepositId.value = String(tierId);
  try {
    const res = await activityApi.claimRedepositBonus(tierId);
    void hapticSuccess();
    const reward = res.rewardAmount ?? res.amount ?? getTierReward(tier);
    showSuccessToast(t('activity.redepositClaimSuccess', { amount: formatMoney(reward) }));
    await fetchRedepositBonus();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    claimingRedepositId.value = null;
  }
}

function handleTabChange(name: string | number): void {
  void hapticLight();
  loadTabData(name as ActivityTabName);
}

function refreshActiveTab(): void {
  loadTabData(activeTab.value);
}

onMounted(() => {
  loadTabData(activeTab.value);
});

onUnmounted(() => {
  clearSpinTimer();
});
</script>

<style scoped>
.activity-hub {
  padding: 12px 16px 4px;
}

.category-pills {
  display: flex;
  align-items: center;
  gap: 8px;
  overflow-x: auto;
  margin-bottom: 10px;
}

.cat-pill {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  border-radius: 999px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.cat-pill.is-active {
  background: var(--gold-gradient);
  border-color: var(--gold-primary);
  color: #151006;
  font-weight: 700;
}

.cat-count {
  font-size: 10px;
  opacity: 0.85;
}

.activity-entry-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
}

.activity-entry-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  text-align: left;
  padding: 10px 12px;
  border-radius: 12px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.activity-entry-card.is-active {
  background: var(--gold-card-gradient);
  border-color: var(--gold-primary);
  box-shadow: 0 0 0 1px rgba(212, 175, 55, 0.25);
}

.entry-top {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}

.entry-badge {
  font-size: 10px;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 999px;
  background: rgba(212, 175, 55, 0.14);
  color: var(--gold-light);
}

.entry-current {
  font-size: 10px;
  font-weight: 700;
  color: #151006;
  background: var(--gold-primary);
  padding: 1px 6px;
  border-radius: 999px;
}

.entry-title {
  margin-top: 6px;
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.entry-desc {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
  line-height: 1.35;
}

.detail-anchor {
  scroll-margin-top: 54px;
}

.activity-tabs :deep(.van-tabs__wrap) {
  display: none;
}

.tab-body {
  padding: 14px 16px 28px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.loading-box {
  padding: 36px 0;
  display: flex;
  justify-content: center;
}

.hero-card {
  background: var(--gold-card-gradient);
}

.hero-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.hero-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.hero-value {
  margin-top: 4px;
  font-size: 24px;
  font-weight: 700;
}

.threshold-row {
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 12px;
  line-height: 1.5;
}

.highlight-num {
  color: var(--gold-light);
  font-weight: 600;
}

.divider-dot {
  margin: 0 6px;
}

.makeup-card-strip {
  margin-bottom: 12px;
  padding: 9px 11px;
  border-radius: 10px;
  background: var(--surface-accent-soft);
  border: 1px solid var(--border-gold);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.makeup-card-strip__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.makeup-card-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  font-size: 11px;
  font-weight: 700;
}

.makeup-card-strip__rule {
  font-size: 11px;
  line-height: 1.45;
  color: var(--text-secondary);
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--gold-light);
}

.card-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.checkin-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}

.checkin-cell {
  padding: 10px 6px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  text-align: center;
}

.checkin-cell.is-day7 {
  grid-column: span 2;
}

.checkin-cell.is-current {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.12);
}

.checkin-cell.is-claimed {
  opacity: 0.65;
  border-color: rgba(46, 189, 133, 0.4);
}

.checkin-day {
  font-size: 11px;
  color: var(--text-secondary);
}

.checkin-amount {
  margin: 4px 0 2px;
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
}

.checkin-state {
  font-size: 10px;
  color: var(--text-muted);
}

.gear-list,
.champ-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.gear-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.gear-card.is-claimed {
  border-color: rgba(46, 189, 133, 0.4);
}

.gear-info {
  flex: 1;
  min-width: 0;
}

.gear-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.gear-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.gear-bonus {
  margin-top: 4px;
  font-size: 18px;
  font-weight: 700;
}

.gear-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}

.gear-remark {
  margin-top: 4px;
  font-size: 11px;
  color: var(--status-danger);
}

.wheel-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.wheel-slot {
  min-height: 78px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 8px 6px;
  text-align: center;
  transition: all 0.12s ease;
}

.wheel-slot.is-active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.22);
  box-shadow: 0 0 12px rgba(212, 175, 55, 0.35);
}

.slot-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.slot-amount {
  margin-top: 4px;
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
}

.wheel-center-btn {
  min-height: 78px;
  border-radius: 12px;
  border: 1px solid var(--gold-light);
  background: var(--gold-gradient);
  color: #161106;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.wheel-center-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.center-title {
  font-size: 15px;
  font-weight: 700;
}

.center-sub {
  font-size: 11px;
  margin-top: 2px;
}

.champ-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.champ-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
}

.champ-meta {
  font-size: 12px;
  color: var(--text-secondary);
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 12px;
}

.champ-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.popup-inner {
  padding: 18px 16px 26px;
}

.popup-title {
  font-size: 16px;
  font-weight: 700;
  margin-bottom: 14px;
  padding-right: 24px;
}

.rank-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rank-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.rank-no {
  width: 34px;
  font-size: 14px;
  font-weight: 700;
  color: var(--text-secondary);
}

.rank-no.is-top {
  color: var(--gold-light);
}

.rank-user {
  flex: 1;
  min-width: 0;
}

.rank-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.rank-bet {
  font-size: 11px;
  color: var(--text-secondary);
}

.gift-input-wrap {
  margin-bottom: 10px;
}

.gift-field {
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.gift-hint-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 14px;
  font-size: 11px;
  color: var(--text-secondary);
}

.gift-example-chip {
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid rgba(212, 175, 55, 0.4);
  background: rgba(212, 175, 55, 0.12);
  color: var(--gold-light);
  font-size: 11px;
  cursor: pointer;
}

.gift-hint-note {
  color: var(--text-muted);
}

.gift-result-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.gift-result-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  color: var(--text-secondary);
}

.hero-target {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-secondary);
}

.pdd-progress-wrap {
  margin: 10px 0 12px;
}

.pdd-progress-track {
  height: 8px;
  border-radius: 999px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  overflow: hidden;
}

.pdd-progress-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--gold-gradient);
  transition: width 0.25s ease;
}

.pdd-progress-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 6px;
  font-size: 11px;
  color: var(--text-secondary);
}

.pdd-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.task-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.task-card.is-claimed {
  border-color: rgba(46, 189, 133, 0.4);
}

.task-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.task-reward {
  font-size: 15px;
  font-weight: 700;
  white-space: nowrap;
}

.task-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.relief-reward-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  margin-bottom: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  font-size: 13px;
  color: var(--text-secondary);
}

.relief-reward-val {
  font-size: 16px;
  font-weight: 700;
}

.relief-table {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.relief-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  align-items: center;
  padding: 9px 12px;
  border-radius: 8px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  font-size: 12px;
  color: var(--text-primary);
}

.relief-col-right {
  text-align: right;
}

.relief-row.relief-head {
  background: transparent;
  border-color: transparent;
  padding-top: 2px;
  padding-bottom: 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.relief-row.is-matched {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.14);
}

.special-card__title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 6px;
}

.rank-pool-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.rank-pool-cell {
  padding: 10px 8px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  text-align: center;
}

.rank-pool-no {
  font-size: 11px;
  color: var(--text-muted);
}

.rank-pool-val {
  margin-top: 4px;
  font-size: 15px;
  font-weight: 700;
}

.loss-back-hint {
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  background: rgba(212, 175, 55, 0.08);
  border: 1px solid rgba(212, 175, 55, 0.2);
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.champ-tiers-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.champ-tiers-row.popup-tiers {
  margin-top: 0;
  margin-bottom: 12px;
}

.champ-tier-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--bg-elevated);
  border: 1px solid rgba(212, 175, 55, 0.25);
  font-size: 11px;
  color: var(--text-secondary);
}

.champ-tier-pill strong {
  color: var(--gold-primary);
}

.champ-progress-box {
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.champ-progress-text {
  margin-top: 6px;
  font-size: 11px;
  color: var(--text-secondary);
}

.champ-my-progress {
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid rgba(212, 175, 55, 0.3);
}

.champ-my-progress-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--text-primary);
}

.rank-name-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.rank-row.is-bot {
  opacity: 0.85;
  background: rgba(255, 255, 255, 0.02);
}

.rank-row.is-me {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.12);
}

.checkin-actions,
.app-install-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.install-guide-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.install-guide-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.install-guide-info {
  flex: 1;
  min-width: 0;
}

.install-guide-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
}

.install-guide-desc {
  font-size: 12px;
  line-height: 1.45;
  color: var(--text-secondary);
}
</style>
