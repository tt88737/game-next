<template>
  <div class="self-service-page">
    <van-nav-bar
      :title="t('selfService.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshList"
    />

    <div class="page-body">
      <!-- 常用自助指引 -->
      <section class="guide-card gold-card">
        <div class="card-title">{{ t('selfService.guideTitle') }}</div>
        <div class="guide-grid">
          <button
            type="button"
            class="guide-item tap-press"
            @click="goPage('/bank-cards')"
          >
            <van-icon name="credit-pay" class="guide-icon" />
            <span class="guide-name">{{ t('selfService.guideBindCard') }}</span>
            <span class="guide-sub">{{ t('selfService.guideBindCardSub') }}</span>
          </button>

          <button
            type="button"
            class="guide-item tap-press"
            @click="goPage('/profile?securityTab=password')"
          >
            <van-icon name="lock" class="guide-icon" />
            <span class="guide-name">{{ t('selfService.guidePwd') }}</span>
            <span class="guide-sub">{{ t('selfService.guidePwdSub') }}</span>
          </button>

          <button
            type="button"
            class="guide-item tap-press"
            @click="goPage('/work-orders')"
          >
            <van-icon name="service-o" class="guide-icon" />
            <span class="guide-name">{{ t('selfService.guideSupport') }}</span>
            <span class="guide-sub">{{ t('selfService.guideSupportSub') }}</span>
          </button>

          <button
            type="button"
            class="guide-item tap-press"
            @click="goPage('/recharge')"
          >
            <van-icon name="balance-o" class="guide-icon" />
            <span class="guide-name">{{ t('selfService.guideRecords') }}</span>
            <span class="guide-sub">{{ t('selfService.guideRecordsSub') }}</span>
          </button>
        </div>
      </section>

      <!-- 充值未到账自助补单提交 -->
      <section class="form-card gold-card">
        <div class="card-head">
          <div class="card-title">{{ t('selfService.formTitle') }}</div>
          <span class="card-tip">{{ t('selfService.etaTip') }}</span>
        </div>

        <div v-if="pendingOrders.length > 0" class="pending-order-picker">
          <button
            type="button"
            class="pending-picker-btn tap-press"
            @click="showOrderPicker = true"
          >
            <div class="pending-picker-left">
              <van-icon name="orders-o" />
              <span>
                {{
                  form.rechargeOrderNo
                    ? t('selfService.linkedOrder', { orderNo: form.rechargeOrderNo })
                    : t('selfService.detectedPending', { count: pendingOrders.length })
                }}
              </span>
            </div>
            <span class="pending-picker-action">{{ t('selfService.chooseOrderBtn') }} ›</span>
          </button>
        </div>

        <van-form @submit="handleSubmit">
          <van-field
            v-model.trim="form.rechargeOrderNo"
            :label="t('recharge.orderNo')"
            :placeholder="t('selfService.orderNoPlaceholder')"
            clearable
            class="form-field"
          />

          <van-field
            v-model.trim="form.utrNo"
            :label="t('selfService.utrLabel')"
            :placeholder="t('selfService.utrPlaceholder')"
            required
            clearable
            class="form-field"
            :rules="[{ required: true, message: t('selfService.utrRequired') }]"
          />

          <van-field
            v-model.trim="form.channelCode"
            :label="t('recharge.payChannel')"
            :placeholder="t('selfService.channelPlaceholder')"
            clearable
            class="form-field"
          />

          <van-field
            v-model.trim="form.amount"
            :label="t('selfService.amountLabel')"
            type="number"
            :placeholder="t('selfService.amountPlaceholder')"
            required
            clearable
            class="form-field"
            :rules="[
              { required: true, message: t('selfService.amountRequired') },
              { validator: validateAmount, message: t('selfService.amountInvalid') },
            ]"
          />

          <div class="proof-upload-box">
            <div class="proof-upload-head">
              <span class="proof-upload-label">{{ t('selfService.proofLabel') }}</span>
              <span class="proof-upload-hint">{{ t('selfService.proofHint') }}</span>
            </div>

            <div class="proof-upload-body">
              <div v-if="form.proofUrl" class="proof-preview-wrap">
                <img :src="form.proofUrl" :alt="t('selfService.proofLabel')" class="proof-preview-img" />
                <button
                  type="button"
                  class="proof-remove-btn"
                  :aria-label="t('common.delete')"
                  @click="clearProofImage"
                >
                  <van-icon name="cross" />
                </button>
              </div>

              <label v-else class="proof-uploader-trigger tap-press">
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/jpg,image/webp,image/gif"
                  class="proof-file-input"
                  :disabled="uploadingProof"
                  @change="handleProofFileChange"
                />
                <van-loading v-if="uploadingProof" size="20px" color="var(--gold-primary)" />
                <van-icon v-else name="photograph" class="proof-upload-icon" />
                <span class="proof-upload-text">
                  {{ uploadingProof ? t('selfService.uploadingProof') : t('selfService.uploadProofBtn') }}
                </span>
              </label>
            </div>
          </div>

          <div class="submit-eta-note">
            <van-icon name="clock-o" />
            <span>{{ t('selfService.submitEtaNote') }}</span>
          </div>

          <div class="submit-wrap">
            <van-button
              round
              block
              type="primary"
              native-type="submit"
              :loading="submitting"
              :disabled="submitting || uploadingProof"
              :loading-text="t('selfService.submitting')"
            >
              {{ t('selfService.submitBtn') }}
            </van-button>
          </div>
        </van-form>
      </section>

      <!-- 我的自助补单进度列表 -->
      <section class="records-section">
        <div class="section-head">
          <span class="section-title">{{ t('selfService.listTitle') }}</span>
          <span class="section-sub">{{ t('workOrders.totalCount', { count: total }) }}</span>
        </div>

        <div v-if="loading && records.length === 0" class="loading-box">
          <van-loading size="22px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
        </div>

        <van-empty
          v-else-if="records.length === 0"
          :description="t('selfService.empty')"
          image-size="68"
        />

        <div v-else class="record-list">
          <div
            v-for="item in records"
            :key="String(item.id || item.replenishNo || item.utrNo)"
            class="record-card gold-card"
          >
            <div class="record-top">
              <span class="record-no mono-num">
                {{ item.replenishNo || `#${item.id}` }}
              </span>
              <van-tag :type="formatStatus(item.status).type" plain round>
                {{ formatStatus(item.status).text }}
              </van-tag>
            </div>

            <div class="record-amount-row">
              <span class="record-label">{{ t('selfService.amountLabel') }}</span>
              <span class="record-amount mono-num gold-text">
                {{ currencySymbol }}{{ formatMoney(item.amount) }}
              </span>
            </div>

            <div class="record-info-row">
              <span class="record-label">{{ t('selfService.utrLabel') }}</span>
              <span class="record-val mono-num">{{ item.utrNo }}</span>
            </div>

            <div v-if="item.rechargeOrderNo" class="record-info-row">
              <span class="record-label">{{ t('selfService.linkedOrderLabel') }}</span>
              <span class="record-val mono-num">{{ item.rechargeOrderNo }}</span>
            </div>

            <div v-if="item.channelCode" class="record-info-row">
              <span class="record-label">{{ t('recharge.payChannel') }}</span>
              <span class="record-val mono-num">{{ item.channelCode }}</span>
            </div>

            <div v-if="item.proofUrl" class="record-info-row">
              <span class="record-label">{{ t('selfService.proofLabel') }}</span>
              <img :src="item.proofUrl" :alt="t('selfService.proofLabel')" class="record-proof-thumb" />
            </div>

            <div
              v-if="item.auditRemark"
              class="record-remark"
              :class="{ 'is-rejected': String(item.status).toUpperCase() === 'REJECTED' }"
            >
              {{ t('selfService.auditRemarkPrefix') }}{{ item.auditRemark }}
            </div>

            <div class="record-meta mono-num">
              <span>{{ t('selfService.submitTimePrefix') }}{{ formatDateTime(item.createTime) }}</span>
              <span v-if="item.auditTime">{{ t('selfService.auditTimePrefix') }}{{ formatDateTime(item.auditTime) }}</span>
            </div>
          </div>

          <div v-if="hasMore" class="load-more-wrap">
            <van-button
              size="small"
              plain
              type="primary"
              round
              :loading="loading"
              @click="loadMore"
            >
              {{ t('common.loadMore') }}
            </van-button>
          </div>
        </div>
      </section>
    </div>

    <!-- 待确认充值订单选择弹窗 -->
    <van-popup
      v-model:show="showOrderPicker"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '70vh' }"
    >
      <div class="order-picker-popup">
        <div class="order-picker-title gold-text">{{ t('selfService.pickerTitle') }}</div>
        <div class="order-picker-list">
          <button
            v-for="order in pendingOrders"
            :key="order.id"
            type="button"
            class="order-picker-item tap-press"
            :class="{ active: form.rechargeOrderNo === order.orderNo }"
            @click="applyPendingOrder(order)"
          >
            <div class="order-picker-top">
              <span class="mono-num gold-text">{{ currencySymbol }} {{ formatMoney(order.amount) }}</span>
              <span class="order-picker-channel">{{ order.channelName }}</span>
            </div>
            <div class="order-picker-no mono-num">{{ t('recharge.orderNoPrefix') }}{{ order.orderNo }}</div>
            <div class="order-picker-time">{{ formatDateTime(order.createTime) }}</div>
          </button>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { commonApi } from '@/api/common';
import { financeApi } from '@/api/finance';
import { opsApi } from '@/api/ops';
import type { H5ReplenishmentItem, RechargeOrderItem } from '@/api/types';
import { hapticLight } from '@/shared/native/capacitorBridge';
import { useI18n } from '@/shared/i18n';
import { formatMoney, isPositiveMoney, normalizeSubmitAmount } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const { t } = useI18n();
const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();

const form = reactive({
  rechargeOrderNo: '',
  utrNo: '',
  channelCode: '',
  amount: '',
  proofUrl: '',
});

const submitting = ref(false);
const uploadingProof = ref(false);
const pendingOrders = ref<RechargeOrderItem[]>([]);
const showOrderPicker = ref(false);
const records = ref<H5ReplenishmentItem[]>([]);
const pageNo = ref(1);
const pageSize = 10;
const total = ref(0);
const loading = ref(false);

const hasMore = computed(() => records.value.length < total.value);

function goPage(path: string): void {
  void hapticLight();
  void router.push(path);
}

function validateAmount(val: string): boolean {
  return isPositiveMoney(val);
}

function formatStatus(status: string): {
  text: string;
  type: 'warning' | 'success' | 'danger' | 'primary';
} {
  const upper = String(status || '').toUpperCase();
  if (upper === 'APPROVED') {
    return { text: '已入账', type: 'success' };
  }
  if (upper === 'REJECTED') {
    return { text: '已驳回', type: 'danger' };
  }
  if (upper === 'PENDING') {
    return { text: '待审核', type: 'warning' };
  }
  return { text: status || '处理中', type: 'primary' };
}

async function fetchPage(targetPage: number, append: boolean): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const res = await opsApi.getReplenishments({
      pageNo: targetPage,
      pageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;

    if (Array.isArray(res)) {
      pageNo.value = 1;
      total.value = res.length;
      records.value = res;
    } else {
      const list = Array.isArray(res.records) ? res.records : [];
      pageNo.value = res.pageNo || targetPage;
      total.value = typeof res.total === 'number' ? res.total : list.length;
      records.value = append ? [...records.value, ...list] : list;
    }
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载补单进度失败';
    showToast(message);
  } finally {
    loading.value = false;
  }
}

async function refreshList(): Promise<void> {
  void hapticLight();
  await fetchPage(1, false);
}

async function loadMore(): Promise<void> {
  if (!hasMore.value || loading.value) return;
  await fetchPage(pageNo.value + 1, true);
}

async function fetchPendingRechargeOrders(): Promise<void> {
  try {
    const res = await financeApi.getRechargePage({ pageNo: 1, pageSize: 20 });
    const list = Array.isArray(res?.records) ? res.records : [];
    pendingOrders.value = list.filter((item) => item.status === 0);
  } catch {
    // 静默降级：获取待确认订单失败不影响手动填写
  }
}

function applyPendingOrder(order: RechargeOrderItem): void {
  void hapticLight();
  form.rechargeOrderNo = order.orderNo;
  form.amount = normalizeSubmitAmount(order.amount);
  form.channelCode = order.channelName || '';
  showOrderPicker.value = false;
  showToast('已自动填充充值单号与金额');
}

function clearProofImage(): void {
  void hapticLight();
  form.proofUrl = '';
}

async function handleProofFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;

  if (!/^image\/(png|jpe?g|webp|gif)$/i.test(file.type)) {
    showToast('仅支持 JPG、PNG、WEBP、GIF 格式图片');
    return;
  }
  if (file.size > 5 * 1024 * 1024) {
    showToast('图片大小不能超过 5MB');
    return;
  }

  uploadingProof.value = true;
  try {
    const res = await commonApi.uploadImage(file);
    if (!res?.url) {
      showToast('上传成功但未返回图片地址，请重试');
      return;
    }
    form.proofUrl = res.url;
    showSuccessToast('付款截图上传成功');
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '图片上传失败，请重试');
  } finally {
    uploadingProof.value = false;
  }
}

async function handleSubmit(): Promise<void> {
  if (submitting.value) return;
  const utrNo = form.utrNo.trim();
  if (!utrNo) {
    showToast('请输入转账回单号或交易哈希 (TxID)');
    return;
  }
  if (!isPositiveMoney(form.amount)) {
    showToast('请输入大于 0 的补单金额');
    return;
  }

  submitting.value = true;
  try {
    await opsApi.createReplenishment({
      rechargeOrderNo: form.rechargeOrderNo.trim() || undefined,
      utrNo,
      channelCode: form.channelCode.trim() || undefined,
      amount: normalizeSubmitAmount(form.amount),
      proofUrl: form.proofUrl.trim() || undefined,
    });
    showSuccessToast('补单申请已提交');
    form.rechargeOrderNo = '';
    form.utrNo = '';
    form.channelCode = '';
    form.amount = '';
    form.proofUrl = '';
    await fetchPage(1, false);
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '提交补单申请失败';
    showToast(message);
  } finally {
    submitting.value = false;
  }
}

onMounted(() => {
  window.scrollTo({ top: 0 });
  const qOrderNo = String(route.query.orderNo || '').trim();
  const qAmount = String(route.query.amount || '').trim();
  const qChannel = String(route.query.channel || '').trim();
  if (qOrderNo) form.rechargeOrderNo = qOrderNo;
  if (qAmount && isPositiveMoney(qAmount)) form.amount = normalizeSubmitAmount(qAmount);
  if (qChannel) form.channelCode = qChannel;

  void fetchPage(1, false);
  void fetchPendingRechargeOrders();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 28px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.card-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.card-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
  margin-bottom: 10px;
}

.card-head .card-title {
  margin-bottom: 0;
}

.card-tip {
  font-size: 11px;
  color: var(--text-muted);
}

.guide-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.guide-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  text-align: left;
  cursor: pointer;
}

.guide-icon {
  font-size: 18px;
  color: var(--gold-primary);
}

.guide-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.guide-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.form-field {
  margin-bottom: 10px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.submit-wrap {
  margin-top: 12px;
}

.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
}

.section-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--gold-light);
}

.section-sub {
  font-size: 12px;
  color: var(--text-muted);
}

.loading-box {
  display: flex;
  justify-content: center;
  padding: 32px 0;
}

.record-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.record-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.record-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 6px;
  border-bottom: 1px solid var(--border-subtle);
}

.record-no {
  font-size: 13px;
  font-weight: 700;
  color: var(--gold-light);
}

.record-amount-row,
.record-info-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 12px;
}

.record-label {
  color: var(--text-muted);
  flex-shrink: 0;
}

.record-amount {
  font-size: 15px;
  font-weight: 700;
}

.record-val {
  color: var(--text-primary);
  text-align: right;
  word-break: break-all;
}

.record-url {
  max-width: 210px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-secondary);
}

.record-remark {
  margin-top: 2px;
  padding: 6px 10px;
  border-radius: 8px;
  background: rgba(212, 175, 55, 0.1);
  border: 1px solid rgba(212, 175, 55, 0.24);
  color: var(--gold-light);
  font-size: 12px;
  line-height: 1.5;
}

.record-remark.is-rejected {
  background: rgba(239, 68, 68, 0.1);
  border-color: rgba(239, 68, 68, 0.28);
  color: #fca5a5;
}

.record-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding-top: 6px;
}

.pending-order-picker {
  margin-bottom: 12px;
}

.pending-picker-btn {
  width: 100%;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px dashed rgba(212, 175, 55, 0.48);
  background: rgba(212, 175, 55, 0.08);
  color: var(--gold-light);
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  cursor: pointer;
}

.pending-picker-left {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  text-align: left;
}

.pending-picker-action {
  flex-shrink: 0;
  font-weight: 600;
}

.proof-upload-box {
  margin-bottom: 10px;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.proof-upload-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.proof-upload-label {
  font-size: 13px;
  color: var(--text-secondary);
}

.proof-upload-hint {
  font-size: 11px;
  color: var(--text-muted);
}

.proof-uploader-trigger {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 92px;
  border-radius: 10px;
  border: 1px dashed rgba(212, 175, 55, 0.4);
  background: rgba(212, 175, 55, 0.04);
  cursor: pointer;
}

.proof-file-input {
  position: absolute;
  inset: 0;
  opacity: 0;
  cursor: pointer;
}

.proof-upload-icon {
  font-size: 24px;
  color: var(--gold-primary);
}

.proof-upload-text {
  font-size: 12px;
  color: var(--gold-light);
}

.proof-preview-wrap {
  position: relative;
  display: inline-block;
}

.proof-preview-img {
  display: block;
  width: 96px;
  height: 96px;
  object-fit: cover;
  border-radius: 10px;
  border: 1px solid var(--border-gold);
}

.proof-remove-btn {
  position: absolute;
  top: -6px;
  right: -6px;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  border: none;
  background: #e55353;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  cursor: pointer;
}

.submit-eta-note {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 4px;
}

.record-proof-thumb {
  width: 44px;
  height: 44px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--border-gold);
}

.order-picker-popup {
  padding: 18px 16px 24px;
}

.order-picker-title {
  font-size: 16px;
  font-weight: 700;
  text-align: center;
  margin-bottom: 14px;
}

.order-picker-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 50vh;
  overflow-y: auto;
}

.order-picker-item {
  width: 100%;
  text-align: left;
  padding: 12px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  cursor: pointer;
}

.order-picker-item.active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.12);
}

.order-picker-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 15px;
  font-weight: 700;
  margin-bottom: 4px;
}

.order-picker-channel {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
}

.order-picker-no,
.order-picker-time {
  font-size: 11px;
  color: var(--text-muted);
}
</style>
