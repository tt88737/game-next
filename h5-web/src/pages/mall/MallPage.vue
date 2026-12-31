<template>
  <div class="mall-page">
    <van-nav-bar
      :title="t('mall.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshAll"
    />

    <div class="page-head">
      <section class="score-hero gold-card">
        <div class="score-hero__left">
          <div class="score-label">{{ t('mall.availableScore') }}</div>
          <div class="score-value mono-num gold-text">{{ formatScore(account?.score) }}</div>
          <div class="score-tip">{{ t('mall.scoreTip', { symbol: currencySymbol }) }}</div>
        </div>
        <div class="score-hero__right">
          <div class="score-hero__badge">
            <van-icon name="gem-o" />
            <span>{{ t('mall.scoreBadge') }}</span>
          </div>
          <div class="score-hero__btns">
            <van-button
              size="mini"
              round
              plain
              type="warning"
              icon="question-o"
              @click="earnScorePopupVisible = true"
            >
              {{ t('mall.howToEarnBtn') }}
            </van-button>
            <van-button
              size="mini"
              round
              plain
              type="primary"
              icon="location-o"
              @click="openAddressBook"
            >
              {{ t('mall.addressBookBtn') }}
            </van-button>
          </div>
        </div>
      </section>
    </div>

    <van-tabs
      v-model:active="activeTab"
      sticky
      offset-top="46"
      swipeable
      animated
      @change="handleTabChange"
    >
      <!-- 1. 实物兑换 -->
      <van-tab name="exchange" :title="t('mall.tabExchange')">
        <div class="tab-body">
          <div v-if="loadingProducts && exchangeProducts.length === 0" class="loading-box">
            <van-loading size="22px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
          </div>

          <van-empty
            v-else-if="exchangeProducts.length === 0"
            :description="t('mall.emptyExchange')"
            image-size="64"
          />

          <div v-else class="product-list">
            <div v-for="item in exchangeProducts" :key="item.id" class="product-card gold-card">
              <div class="product-cover">
                <img
                  v-if="resolveProductCover(item) && !failedCovers[String(item.id)]"
                  :src="resolveProductCover(item)"
                  :alt="item.title"
                  class="cover-img"
                  @error="onCoverError(item.id)"
                />
                <div v-else class="cover-placeholder">G</div>
              </div>
              <div class="product-info">
                <div class="product-title" style="display: flex; align-items: center; gap: 6px">
                  <span>{{ item.title }}</span>
                  <van-tag size="medium" plain :type="item.kind === 2 ? 'primary' : 'warning'">
                    {{ t('mall.physicalGiftTag') }}
                  </van-tag>
                </div>
                <div class="product-meta">
                  <span class="price-score mono-num">{{ t('mall.scoreCostLabel', { score: formatScore(item.scoreCost) }) }}</span>
                  <span class="stock-text mono-num">{{ t('mall.stockLabel', { stock: item.stock }) }}</span>
                </div>
              </div>
              <van-button
                size="small"
                round
                type="primary"
                :disabled="item.stock <= 0 || !isScoreEnough(item.scoreCost)"
                @click="openExchangePopup(item)"
              >
                {{
                  item.stock <= 0
                    ? t('mall.soldOutBtn')
                    : !isScoreEnough(item.scoreCost)
                      ? t('mall.shortfallBtn', { score: scoreShortfall(item.scoreCost) })
                      : t('mall.exchangeBtn')
                }}
              </van-button>
            </div>
          </div>
        </div>
      </van-tab>

      <!-- 2. 夺宝活动 -->
      <van-tab name="raffle" :title="t('mall.tabRaffle')">
        <div class="tab-body">
          <div v-if="loadingProducts && raffleProducts.length === 0" class="loading-box">
            <van-loading size="22px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
          </div>

          <van-empty
            v-else-if="raffleProducts.length === 0"
            :description="t('mall.emptyRaffle')"
            image-size="64"
          />

          <div v-else class="product-list">
            <div v-for="item in raffleProducts" :key="item.id" class="raffle-card gold-card">
              <div class="raffle-head">
                <div class="raffle-head__main">
                  <div class="raffle-cover">
                    <img
                      v-if="resolveProductCover(item) && !failedCovers[String(item.id)]"
                      :src="resolveProductCover(item)"
                      :alt="item.title"
                      class="cover-img"
                      @error="onCoverError(item.id)"
                    />
                    <div v-else class="cover-placeholder">R</div>
                  </div>
                  <div>
                    <div class="product-title">{{ item.title }}</div>
                    <div class="raffle-prize">
                      {{ t('mall.rafflePrizePrefix') }}<span class="mono-num highlight-num">{{ currencySymbol }} {{ formatMoney(item.prizeCash) }}</span>
                    </div>
                  </div>
                </div>
                <van-tag :type="item.status === 1 ? 'success' : 'warning'" plain round>
                  {{ item.status === 1 ? t('mall.raffleDrawn') : t('mall.raffleActive') }}
                </van-tag>
              </div>

              <div class="progress-wrap">
                <div class="progress-labels">
                  <span>{{ t('mall.raffleProgressPrefix') }}<span class="mono-num">{{ item.soldNum }} / {{ item.taskNum }}</span></span>
                  <span>{{ t('mall.ticketPriceLabel', { score: formatScore(item.scoreCost) }) }}</span>
                </div>
                <van-progress
                  :percentage="calcProgress(item.soldNum, item.taskNum)"
                  stroke-width="8"
                  color="var(--gold-gradient)"
                  track-color="var(--surface-tint)"
                  :show-pivot="false"
                />
              </div>

              <!-- 已开奖结果展示 -->
              <div v-if="item.status === 1" class="raffle-result-box">
                <div class="result-row">
                  <span>{{ t('mall.winCodeLabel') }}</span>
                  <span class="mono-num gold-text">{{ item.winCode || '--' }}</span>
                </div>
                <div v-if="item.winnerUserId" class="result-row">
                  <span>{{ t('mall.winnerIdLabel') }}</span>
                  <span class="mono-num">#{{ item.winnerUserId }}</span>
                </div>
              </div>

              <!-- 进行中购票操作 -->
              <div v-else class="raffle-buy-row">
                <div class="stepper-wrap">
                  <span class="stepper-label">{{ t('mall.ticketQtyLabel') }}</span>
                  <van-stepper
                    v-model="ticketCounts[item.id]"
                    :min="1"
                    :max="Math.max(1, item.taskNum - item.soldNum)"
                    integer
                    theme="round"
                    button-size="24"
                  />
                </div>
                <van-button
                  size="small"
                  round
                  type="primary"
                  :loading="buyingRaffleId === item.id"
                  :disabled="
                    buyingRaffleId !== null ||
                    item.soldNum >= item.taskNum ||
                    !isScoreEnough(getRaffleTotalCost(item))
                  "
                  @click="handleBuyRaffle(item)"
                >
                  {{
                    item.soldNum >= item.taskNum
                      ? t('mall.raffleFullBtn')
                      : !isScoreEnough(getRaffleTotalCost(item))
                        ? t('mall.shortfallBtn', { score: scoreShortfall(getRaffleTotalCost(item)) })
                        : t('mall.buyTicketBtn')
                  }}
                </van-button>
              </div>
            </div>
          </div>
        </div>
      </van-tab>

      <!-- 3. 我的订单 -->
      <van-tab name="orders" :title="t('mall.tabOrders')">
        <div class="tab-body">
          <div v-if="loadingOrders && orders.length === 0" class="loading-box">
            <van-loading size="22px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
          </div>

          <van-empty
            v-else-if="orders.length === 0"
            :description="t('mall.emptyOrders')"
            image-size="64"
          />

          <div v-else class="order-list">
            <div v-for="order in orders" :key="order.id || order.orderNo" class="order-card gold-card">
              <div class="order-head">
                <span class="order-kind">{{ order.kind === 2 ? t('mall.tabRaffle') : t('mall.tabExchange') }}</span>
                <van-tag :type="formatOrderStatus(order).tagType" plain round>
                  {{ formatOrderStatus(order).label }}
                </van-tag>
              </div>

              <div class="order-title">{{ order.productTitle || `#${order.productId}` }}</div>
              <div class="order-meta mono-num">
                {{ t('mall.orderMeta', { orderNo: order.orderNo, score: formatScore(order.scoreSpent) }) }}
              </div>

              <div v-if="order.kind === 1" class="order-extra">
                <div>{{ t('mall.receiverInfoPrefix') }}{{ order.receiverInfo || '--' }}</div>
              </div>

              <div v-else class="order-extra">
                <div v-if="order.ticketCodes">
                  {{ t('mall.ticketCodesPrefix') }}<span class="mono-num highlight-num">{{ order.ticketCodes }}</span>
                </div>
              </div>

              <div class="order-time">{{ formatDateTime(order.createTime) }}</div>
            </div>
          </div>
        </div>
      </van-tab>

      <!-- 4. 积分流水 -->
      <van-tab name="points-records" :title="t('mall.tabPointsRecords')">
        <div class="tab-body">
          <div v-if="loadingPoints && pointsRecords.length === 0" class="loading-box">
            <van-loading size="22px" color="var(--gold-primary)">{{ t('mall.loadingPoints') }}</van-loading>
          </div>

          <van-empty
            v-else-if="pointsRecords.length === 0"
            :description="t('mall.pointsEmpty')"
            image-size="64"
          />

          <div v-else class="order-list">
            <div
              v-for="rec in pointsRecords"
              :key="String(rec.id || rec.bizNo || rec.orderNo)"
              class="order-card gold-card points-card"
            >
              <div class="points-card__top">
                <div class="points-card__title">
                  {{ rec.remark || rec.reason || rec.bizType || rec.type || t('mall.pointsChangeDefault') }}
                </div>
                <div
                  class="points-card__delta mono-num"
                  :class="isPositivePoints(rec) ? 'is-plus' : 'is-minus'"
                >
                  {{ formatPointsDelta(rec) }}
                </div>
              </div>
              <div class="points-card__meta">
                <span
                  v-if="
                    rec.afterPoints !== undefined ||
                    rec.balanceAfter !== undefined ||
                    rec.afterScore !== undefined
                  "
                  class="mono-num"
                >
                  {{ t('mall.pointsAfterLabel') }}{{ formatScore(rec.afterPoints ?? rec.balanceAfter ?? rec.afterScore) }}
                </span>
                <span class="points-card__time">{{ formatDateTime(rec.createTime || rec.createdAt) }}</span>
              </div>
            </div>

            <div v-if="pointsHasMore" class="load-more-wrap">
              <van-button
                size="small"
                round
                plain
                type="primary"
                :loading="loadingPoints"
                @click="loadMorePoints"
              >
                {{ t('common.loadMore') }}
              </van-button>
            </div>
          </div>
        </div>
      </van-tab>
    </van-tabs>

    <!-- 实物兑换收货信息弹窗 -->
    <van-popup
      v-model:show="exchangePopupVisible"
      position="bottom"
      round
      closeable
      class="exchange-popup"
    >
      <div class="popup-inner">
        <div class="popup-title gold-text">{{ t('mall.exchangePopupTitle', { title: currentProduct?.title || '' }) }}</div>
        <div class="popup-sub">
          {{ t('mall.exchangePopupSub', { score: formatScore(currentProduct?.scoreCost) }) }}
        </div>

        <!-- 快捷选择常用地址 -->
        <div class="quick-address-box">
          <div class="quick-address-head">
            <span>{{ t('mall.addressQuickSelect') }}</span>
            <button type="button" class="link-btn" @click="openAddressBook">
              {{ t('mall.addressManageLink') }}
            </button>
          </div>
          <div v-if="addresses.length > 0" class="quick-address-list">
            <button
              v-for="addr in addresses"
              :key="String(addr.id)"
              type="button"
              class="quick-address-chip tap-press"
              @click="applyAddressToExchange(addr)"
            >
              <span class="chip-name">{{ addr.receiverName }}</span>
              <span class="chip-phone mono-num">{{ addr.receiverPhone }}</span>
              <van-tag v-if="isAddressDefault(addr)" type="warning" plain size="medium">
                {{ t('mall.addressDefaultTag') }}
              </van-tag>
            </button>
          </div>
        </div>

        <van-form @submit="submitExchange">
          <van-cell-group inset class="form-group">
            <van-field
              v-model.trim="exchangeForm.receiverName"
              :label="t('mall.addressNameLabel')"
              :placeholder="t('mall.addressNamePlaceholder')"
              :rules="[{ required: true, message: t('mall.addressNamePlaceholder') }]"
            />
            <van-field
              v-model.trim="exchangeForm.receiverPhone"
              :label="t('mall.addressPhoneLabel')"
              type="tel"
              :placeholder="t('mall.addressPhonePlaceholder')"
              :rules="[{ required: true, message: t('mall.addressPhonePlaceholder') }]"
            />
            <van-field
              v-model.trim="exchangeForm.receiverAddress"
              :label="t('mall.addressDetailLabel')"
              type="textarea"
              rows="2"
              autosize
              :placeholder="t('mall.addressDetailPlaceholder')"
              :rules="[{ required: true, message: t('mall.addressDetailPlaceholder') }]"
            />
          </van-cell-group>

          <div class="popup-btn-wrap">
            <van-button
              round
              block
              type="primary"
              native-type="submit"
              :loading="submittingExchange"
              :disabled="submittingExchange"
              :loading-text="t('mall.submittingExchange')"
            >
              {{ t('mall.confirmExchangeBtn') }}
            </van-button>
          </div>
        </van-form>
      </div>
    </van-popup>

    <!-- 收货地址簿管理弹窗 -->
    <van-popup
      v-model:show="addressPopupVisible"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '85vh' }"
      class="address-popup"
    >
      <div class="popup-inner address-popup__inner">
        <div class="popup-title gold-text">{{ t('mall.addressBookTitle') }}</div>

        <div v-if="loadingAddresses && addresses.length === 0" class="loading-box">
          <van-loading size="22px" color="#d4af37">{{ t('common.loading') }}</van-loading>
        </div>

        <van-empty
          v-else-if="addresses.length === 0"
          :description="t('mall.addressEmpty')"
          image-size="48"
        />

        <div v-else class="address-list">
          <div v-for="addr in addresses" :key="String(addr.id)" class="address-card gold-card">
            <div class="address-card__head">
              <div class="address-card__person">
                <span class="person-name">{{ addr.receiverName }}</span>
                <span class="person-phone mono-num">{{ addr.receiverPhone }}</span>
                <van-tag v-if="isAddressDefault(addr)" type="warning" plain round>
                  {{ t('mall.addressDefaultTag') }}
                </van-tag>
              </div>
              <div class="address-card__actions">
                <van-button
                  v-if="!isAddressDefault(addr)"
                  size="mini"
                  round
                  plain
                  type="primary"
                  :loading="addressActionId === addr.id"
                  @click="handleSetDefaultAddress(addr)"
                >
                  {{ t('mall.addressSetDefault') }}
                </van-button>
                <van-button
                  size="mini"
                  round
                  plain
                  type="danger"
                  :loading="addressActionId === addr.id"
                  @click="handleDeleteAddress(addr)"
                >
                  {{ t('mall.addressDelete') }}
                </van-button>
              </div>
            </div>
            <div class="address-card__detail">{{ formatFullAddress(addr) }}</div>
          </div>
        </div>

        <div class="address-add-section">
          <div class="address-add-title">{{ t('mall.addressAddTitle') }}</div>
          <van-form @submit="handleSaveAddress">
            <van-cell-group inset class="form-group">
              <van-field
                v-model.trim="addressForm.receiverName"
                :label="t('mall.addressNameLabel')"
                :placeholder="t('mall.addressNamePlaceholder')"
                :rules="[{ required: true, message: t('mall.addressNamePlaceholder') }]"
              />
              <van-field
                v-model.trim="addressForm.receiverPhone"
                :label="t('mall.addressPhoneLabel')"
                type="tel"
                :placeholder="t('mall.addressPhonePlaceholder')"
                :rules="[{ required: true, message: t('mall.addressPhonePlaceholder') }]"
              />
              <van-field
                v-model.trim="addressForm.detailAddress"
                :label="t('mall.addressDetailLabel')"
                type="textarea"
                rows="2"
                autosize
                :placeholder="t('mall.addressDetailPlaceholder')"
                :rules="[{ required: true, message: t('mall.addressDetailPlaceholder') }]"
              />
              <van-cell :title="t('mall.addressDefaultLabel')" center>
                <template #right-icon>
                  <van-switch v-model="addressForm.isDefault" size="20" active-color="#d4af37" />
                </template>
              </van-cell>
            </van-cell-group>
            <div class="popup-btn-wrap">
              <van-button
                round
                block
                type="primary"
                native-type="submit"
                :loading="savingAddress"
                :disabled="savingAddress"
              >
                {{ t('mall.addressSaveBtn') }}
              </van-button>
            </div>
          </van-form>
        </div>
      </div>
    </van-popup>

    <!-- 如何赚积分规则弹窗 -->
    <van-popup
      v-model:show="earnScorePopupVisible"
      position="bottom"
      round
      closeable
      class="exchange-popup"
    >
      <div class="popup-inner">
        <div class="popup-title gold-text">{{ t('mall.earnTitle') }}</div>
        <div class="popup-sub">{{ t('mall.earnSub') }}</div>

        <div class="earn-rules-list">
          <div class="earn-rule-item">
            <div class="earn-rule-item__badge">01</div>
            <div class="earn-rule-item__body">
              <div class="earn-rule-item__title">{{ t('mall.earnRule1Title') }}</div>
              <div class="earn-rule-item__desc">{{ t('mall.earnRule1Desc', { symbol: currencySymbol }) }}</div>
            </div>
          </div>
          <div class="earn-rule-item">
            <div class="earn-rule-item__badge">02</div>
            <div class="earn-rule-item__body">
              <div class="earn-rule-item__title">{{ t('mall.earnRule2Title') }}</div>
              <div class="earn-rule-item__desc">{{ t('mall.earnRule2Desc') }}</div>
            </div>
          </div>
          <div class="earn-rule-item">
            <div class="earn-rule-item__badge">03</div>
            <div class="earn-rule-item__body">
              <div class="earn-rule-item__title">{{ t('mall.earnRule3Title') }}</div>
              <div class="earn-rule-item__desc">{{ t('mall.earnRule3Desc') }}</div>
            </div>
          </div>
        </div>

        <div class="earn-actions">
          <van-button round block plain type="warning" @click="goActivityPage">
            {{ t('mall.goCheckInBtn') }}
          </van-button>
          <van-button round block type="primary" @click="goHomePage">
            {{ t('mall.goBetEarnBtn') }}
          </van-button>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showConfirmDialog, showDialog, showSuccessToast, showToast } from 'vant';
import { mallApi } from '@/api/mall';
import type {
  MallAccountInfo,
  MallAddressItem,
  MallOrderItem,
  MallPointsRecordItem,
  MallProductItem,
} from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatMoney, toDecimal } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

type MallTabName = 'exchange' | 'raffle' | 'orders' | 'points-records';

const router = useRouter();
const authStore = useAuthStore();
const { t } = useI18n();

const activeTab = ref<MallTabName>('exchange');
const account = ref<MallAccountInfo | null>(null);
const products = ref<MallProductItem[]>([]);
const orders = ref<MallOrderItem[]>([]);
const pointsRecords = ref<MallPointsRecordItem[]>([]);
const pointsPage = ref(1);
const pointsHasMore = ref(false);
const addresses = ref<MallAddressItem[]>([]);

const loadingProducts = ref(false);
const loadingOrders = ref(false);
const loadingPoints = ref(false);
const loadingAddresses = ref(false);
const savingAddress = ref(false);
const addressActionId = ref<string | number | null>(null);
const addressPopupVisible = ref(false);
const buyingRaffleId = ref<string | null>(null);
const ticketCounts = reactive<Record<string, number>>({});

const addressForm = reactive({
  receiverName: '',
  receiverPhone: '',
  detailAddress: '',
  isDefault: false,
});

const exchangePopupVisible = ref(false);
const earnScorePopupVisible = ref(false);
const failedCovers = ref<Record<string, boolean>>({});
const currentProduct = ref<MallProductItem | null>(null);
const submittingExchange = ref(false);
const exchangeForm = reactive({
  receiverName: '',
  receiverPhone: '',
  receiverAddress: '',
});

const exchangeProducts = computed(() => products.value.filter((p) => p.kind === 1));
const raffleProducts = computed(() => products.value.filter((p) => p.kind === 2));

function formatScore(val?: string | number | null): string {
  return toDecimal(val).toFixed(0);
}

function getAvailableScore(): number {
  return Math.max(0, Math.floor(Number(account.value?.score ?? 0)));
}

function isScoreEnough(cost?: string | number | null): boolean {
  const required = Math.max(0, Math.ceil(Number(cost ?? 0)));
  return getAvailableScore() >= required;
}

function scoreShortfall(cost?: string | number | null): number {
  const required = Math.max(0, Math.ceil(Number(cost ?? 0)));
  return Math.max(0, required - getAvailableScore());
}

function getRaffleTotalCost(item: MallProductItem): number {
  const count = ticketCounts[item.id] || 1;
  return Number(item.scoreCost || 0) * count;
}

function resolveProductCover(item: MallProductItem): string {
  const raw = (item.coverUrl || '').trim();
  const lowerRaw = raw.toLowerCase();
  if (lowerRaw.includes('keyboard')) return '/assets/mall/keyboard.svg';
  if (lowerRaw.includes('cash50') || lowerRaw.includes('cash-treasure') || item.kind === 2) {
    return '/assets/mall/cash-treasure.svg';
  }
  if (lowerRaw.includes('bonus') || lowerRaw.includes('voucher')) {
    return '/assets/mall/bonus-voucher.svg';
  }
  if (raw && !lowerRaw.includes('example.com') && !lowerRaw.endsWith('.png')) {
    return raw;
  }
  const title = (item.title || '').toLowerCase();
  if (title.includes('键盘') || title.includes('keyboard')) return '/assets/mall/keyboard.svg';
  if (title.includes('券') || title.includes('voucher') || title.includes('彩金')) {
    return '/assets/mall/bonus-voucher.svg';
  }
  if (title.includes('夺宝') || title.includes('宝箱')) {
    return '/assets/mall/cash-treasure.svg';
  }
  return '/assets/mall/bonus-voucher.svg';
}

function onCoverError(id: string | number): void {
  failedCovers.value = {
    ...failedCovers.value,
    [String(id)]: true,
  };
}

function goActivityPage(): void {
  earnScorePopupVisible.value = false;
  void router.push('/activity');
}

function goHomePage(): void {
  earnScorePopupVisible.value = false;
  void router.push('/home');
}

function calcProgress(sold: number, task: number): number {
  if (!task || task <= 0) return 0;
  return Math.min(100, Math.round((sold / task) * 100));
}

function formatOrderStatus(order: MallOrderItem): {
  label: string;
  tagType: 'default' | 'primary' | 'success' | 'warning';
} {
  if (order.kind === 1) {
    return order.status === 1
      ? { label: '已发货', tagType: 'success' }
      : { label: '待发货', tagType: 'warning' };
  }
  if (order.status === 1) {
    return { label: '已中奖', tagType: 'success' };
  }
  if (order.status === 2) {
    return { label: '未中奖', tagType: 'default' };
  }
  return { label: '待开奖', tagType: 'warning' };
}

async function fetchAccount(): Promise<void> {
  const epoch = authStore.sessionEpoch;
  try {
    const data = await mallApi.getAccount();
    if (epoch !== authStore.sessionEpoch) return;
    account.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载积分余额失败');
  }
}

async function fetchProducts(): Promise<void> {
  if (loadingProducts.value) return;
  loadingProducts.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const list = await mallApi.getProducts();
    if (epoch !== authStore.sessionEpoch) return;
    products.value = list ?? [];
    for (const item of products.value) {
      if (item.kind === 2 && !ticketCounts[item.id]) {
        ticketCounts[item.id] = 1;
      }
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载商品列表失败');
  } finally {
    loadingProducts.value = false;
  }
}

async function fetchOrders(): Promise<void> {
  if (loadingOrders.value) return;
  loadingOrders.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const res = await mallApi.getOrders({ pageNo: 1, pageSize: 30 });
    if (epoch !== authStore.sessionEpoch) return;
    orders.value = Array.isArray(res) ? res : (res.records ?? []);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载订单列表失败');
  } finally {
    loadingOrders.value = false;
  }
}

function openExchangePopup(item: MallProductItem): void {
  currentProduct.value = item;
  if (
    !exchangeForm.receiverName &&
    !exchangeForm.receiverPhone &&
    !exchangeForm.receiverAddress &&
    addresses.value.length > 0
  ) {
    const def = addresses.value.find((a) => isAddressDefault(a)) ?? addresses.value[0];
    if (def) {
      applyAddressToExchange(def);
    }
  }
  exchangePopupVisible.value = true;
}

function isPositivePoints(rec: MallPointsRecordItem): boolean {
  const val = Number(
    rec.changePoints ?? rec.points ?? rec.delta ?? rec.amount ?? rec.changeScore ?? 0,
  );
  return val >= 0;
}

function formatPointsDelta(rec: MallPointsRecordItem): string {
  const raw = Number(
    rec.changePoints ?? rec.points ?? rec.delta ?? rec.amount ?? rec.changeScore ?? 0,
  );
  const abs = Math.abs(raw).toFixed(0);
  return raw >= 0 ? `+${abs}` : `-${abs}`;
}

async function fetchPointsRecords(reset = true): Promise<void> {
  if (loadingPoints.value) return;
  loadingPoints.value = true;
  const epoch = authStore.sessionEpoch;
  const nextPage = reset ? 1 : pointsPage.value + 1;
  try {
    const res = await mallApi.getPointsRecords({ page: nextPage, size: 15 });
    if (epoch !== authStore.sessionEpoch) return;
    const list = Array.isArray(res) ? res : (res.records ?? res.list ?? []);
    if (reset) {
      pointsRecords.value = list;
    } else {
      pointsRecords.value = [...pointsRecords.value, ...list];
    }
    pointsPage.value = nextPage;
    if (Array.isArray(res)) {
      pointsHasMore.value = list.length >= 15;
    } else {
      const total = Number(res.total ?? 0);
      pointsHasMore.value = total > 0 ? pointsRecords.value.length < total : list.length >= 15;
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingPoints.value = false;
  }
}

function loadMorePoints(): void {
  void fetchPointsRecords(false);
}

function isAddressDefault(addr: MallAddressItem): boolean {
  return addr.isDefault === 1 || addr.isDefault === true;
}

function formatFullAddress(addr: MallAddressItem): string {
  return [addr.province, addr.city, addr.district, addr.detailAddress].filter(Boolean).join(' ');
}

function applyAddressToExchange(addr: MallAddressItem): void {
  exchangeForm.receiverName = addr.receiverName;
  exchangeForm.receiverPhone = addr.receiverPhone;
  exchangeForm.receiverAddress = formatFullAddress(addr);
}

async function fetchAddresses(): Promise<void> {
  if (loadingAddresses.value) return;
  loadingAddresses.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const res = await mallApi.getAddresses();
    if (epoch !== authStore.sessionEpoch) return;
    addresses.value = Array.isArray(res) ? res : (res.records ?? res.list ?? []);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingAddresses.value = false;
  }
}

function openAddressBook(): void {
  addressPopupVisible.value = true;
  void fetchAddresses();
}

async function handleSaveAddress(): Promise<void> {
  if (savingAddress.value) return;
  savingAddress.value = true;
  try {
    await mallApi.saveAddress({
      receiverName: addressForm.receiverName,
      receiverPhone: addressForm.receiverPhone,
      detailAddress: addressForm.detailAddress,
      isDefault: addressForm.isDefault ? 1 : 0,
    });
    showSuccessToast(t('mall.addressSaveSuccess'));
    addressForm.receiverName = '';
    addressForm.receiverPhone = '';
    addressForm.detailAddress = '';
    addressForm.isDefault = false;
    await fetchAddresses();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    savingAddress.value = false;
  }
}

async function handleSetDefaultAddress(addr: MallAddressItem): Promise<void> {
  if (addressActionId.value !== null) return;
  addressActionId.value = addr.id;
  try {
    await mallApi.saveAddress({
      id: addr.id,
      receiverName: addr.receiverName,
      receiverPhone: addr.receiverPhone,
      province: addr.province,
      city: addr.city,
      district: addr.district,
      detailAddress: addr.detailAddress,
      isDefault: 1,
    });
    showSuccessToast(t('mall.addressSetDefaultSuccess'));
    await fetchAddresses();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    addressActionId.value = null;
  }
}

async function handleDeleteAddress(addr: MallAddressItem): Promise<void> {
  if (addressActionId.value !== null) return;
  try {
    await showConfirmDialog({
      title: t('mall.addressDeleteConfirmTitle'),
      message: t('mall.addressDeleteConfirmMsg'),
      confirmButtonText: t('common.confirm'),
      cancelButtonText: t('common.cancel'),
    });
  } catch {
    return;
  }
  addressActionId.value = addr.id;
  try {
    await mallApi.deleteAddress(addr.id);
    showSuccessToast(t('mall.addressDeleteSuccess'));
    await fetchAddresses();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    addressActionId.value = null;
  }
}

async function submitExchange(): Promise<void> {
  if (!currentProduct.value || submittingExchange.value) return;
  submittingExchange.value = true;
  try {
    const receiverInfo = `${exchangeForm.receiverName} / ${exchangeForm.receiverPhone} / ${exchangeForm.receiverAddress}`;
    await mallApi.exchangeProduct({
      productId: currentProduct.value.id,
      quantity: 1,
      receiverInfo,
    });
    showSuccessToast('兑换成功，等待后台发货');
    exchangePopupVisible.value = false;
    exchangeForm.receiverName = '';
    exchangeForm.receiverPhone = '';
    exchangeForm.receiverAddress = '';
    await Promise.all([fetchAccount(), fetchProducts(), fetchOrders()]);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '兑换失败');
  } finally {
    submittingExchange.value = false;
  }
}

async function handleBuyRaffle(item: MallProductItem): Promise<void> {
  if (buyingRaffleId.value) return;
  const count = ticketCounts[item.id] || 1;
  buyingRaffleId.value = item.id;
  try {
    const res = await mallApi.buyRaffleTickets({
      productId: item.id,
      quantity: count,
    });
    if (res.drawn) {
      await showDialog({
        title: '满额已开奖！',
        message: `您的票号：${res.ticketCodes?.join(', ') || '--'}\n中奖幸运号：${res.winCode || '--'}\n奖金池：${currencySymbol.value} ${formatMoney(item.prizeCash)}`,
        confirmButtonText: '太棒了',
      });
    } else {
      const codeText = res.ticketCodes?.length ? `票号：${res.ticketCodes.join(', ')}` : '购票成功';
      showSuccessToast(codeText);
    }
    await Promise.all([fetchAccount(), fetchProducts(), fetchOrders()]);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '夺宝购票失败');
  } finally {
    buyingRaffleId.value = null;
  }
}

function handleTabChange(name: string | number): void {
  if (name === 'orders') {
    void fetchOrders();
  } else if (name === 'points-records') {
    void fetchPointsRecords(true);
  } else {
    void fetchProducts();
  }
}

function refreshAll(): void {
  void fetchAccount();
  if (activeTab.value === 'orders') {
    void fetchOrders();
  } else if (activeTab.value === 'points-records') {
    void fetchPointsRecords(true);
  } else {
    void fetchProducts();
  }
}

onMounted(() => {
  void Promise.all([fetchAccount(), fetchProducts(), fetchAddresses()]);
});
</script>

<style scoped>
.page-head {
  padding: 12px 16px 8px;
}

.score-hero {
  background: var(--gold-card-gradient);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.score-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.score-value {
  margin-top: 4px;
  font-size: 26px;
  font-weight: 700;
}

.score-tip {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.score-hero__badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 0;
  color: var(--gold-light);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.4px;
  opacity: 0.85;
  flex-shrink: 0;
}

.tab-body {
  padding: 14px 16px 28px;
}

.loading-box {
  padding: 36px 0;
  display: flex;
  justify-content: center;
}

.product-list,
.order-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.product-card {
  display: flex;
  align-items: center;
  gap: 12px;
}

.product-cover {
  width: 58px;
  height: 58px;
  border-radius: 12px;
  overflow: hidden;
  flex-shrink: 0;
  background: var(--bg-elevated);
  border: 1px solid var(--border-gold);
}

.cover-img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  background: var(--bg-elevated);
}

.cover-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  font-weight: 700;
  color: var(--gold-light);
  background: var(--gold-card-gradient);
}

.product-info {
  flex: 1;
  min-width: 0;
}

.product-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.product-desc {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.product-meta {
  margin-top: 6px;
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.price-score {
  color: var(--gold-light);
  font-weight: 700;
}

.stock-text {
  color: var(--text-secondary);
}

.raffle-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.raffle-prize {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary);
}

.highlight-num {
  color: var(--gold-light);
  font-weight: 700;
}

.progress-wrap {
  margin-bottom: 12px;
}

.progress-labels {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--text-secondary);
  margin-bottom: 6px;
}

.raffle-result-box {
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(46, 189, 133, 0.08);
  border: 1px solid rgba(46, 189, 133, 0.3);
  font-size: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.result-row {
  display: flex;
  justify-content: space-between;
}

.raffle-buy-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-top: 8px;
  border-top: 1px solid var(--border-subtle);
}

.stepper-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
}

.stepper-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.order-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.order-kind {
  font-size: 11px;
  color: var(--gold-primary);
  font-weight: 600;
}

.order-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.order-meta {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-secondary);
}

.order-extra {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--border-subtle);
  font-size: 12px;
  color: var(--text-secondary);
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.tracking-line,
.win-line {
  color: var(--status-success);
  font-weight: 600;
}

.order-time {
  margin-top: 8px;
  font-size: 11px;
  color: var(--text-muted);
}

.popup-inner {
  padding: 20px 16px 26px;
}

.popup-title {
  font-size: 16px;
  font-weight: 700;
  margin-bottom: 4px;
}

.popup-sub {
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 14px;
}

.form-group {
  margin: 0 !important;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--border-gold);
}

.popup-btn-wrap {
  margin-top: 16px;
}

.score-hero__right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  flex-shrink: 0;
}

.points-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.points-card__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.points-card__delta {
  font-size: 15px;
  font-weight: 700;
}

.points-card__delta.is-plus {
  color: var(--status-success);
}

.points-card__delta.is-minus {
  color: #f87171;
}

.points-card__meta {
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  color: var(--text-muted);
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding-top: 6px;
}

.quick-address-box {
  margin-bottom: 12px;
}

.quick-address-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 6px;
}

.link-btn {
  background: none;
  border: none;
  padding: 0;
  font-size: 12px;
  color: var(--gold-light);
  cursor: pointer;
}

.quick-address-list {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.quick-address-chip {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  border-radius: 10px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.08);
  color: var(--text-primary);
  font-size: 12px;
  cursor: pointer;
}

.chip-phone {
  color: var(--text-secondary);
  font-size: 11px;
}

.address-popup__inner {
  max-height: 80vh;
  overflow-y: auto;
}

.address-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 10px;
}

.address-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.address-card__person {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.person-name {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.person-phone {
  font-size: 12px;
  color: var(--text-secondary);
}

.address-card__actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.address-card__detail {
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.address-add-section {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--border-subtle);
}

.address-add-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
  margin-bottom: 10px;
}

.score-hero__btns {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.raffle-head__main {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.raffle-cover {
  width: 48px;
  height: 48px;
  border-radius: 10px;
  overflow: hidden;
  flex-shrink: 0;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid rgba(212, 175, 55, 0.22);
}

.earn-rules-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 14px 0 18px;
}

.earn-rule-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid rgba(212, 175, 55, 0.16);
}

.earn-rule-item__badge {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: rgba(212, 175, 55, 0.18);
  color: var(--gold-light);
  font-weight: 800;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.earn-rule-item__title {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 3px;
}

.earn-rule-item__desc {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.earn-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
</style>
