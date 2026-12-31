<template>
  <div class="work-orders-page">
    <van-nav-bar
      :title="t('workOrders.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshList"
    />

    <div class="page-body">
      <section class="self-service-banner gold-card">
        <div class="self-service-banner__info">
          <div class="self-service-banner__title">{{ t('workOrders.bannerTitle') }}</div>
          <div class="self-service-banner__sub">{{ t('workOrders.bannerSub') }}</div>
        </div>
        <van-button
          size="small"
          type="primary"
          round
          class="self-service-banner__btn"
          @click="router.push('/self-service')"
        >
          {{ t('workOrders.bannerBtn') }}
        </van-button>
      </section>

      <section class="submit-card gold-card">
        <div class="card-title">{{ t('workOrders.submitCardTitle') }}</div>

        <div class="field-label">{{ t('workOrders.categoryLabel') }}</div>
        <div class="category-grid">
          <button
            v-for="cat in categoryOptions"
            :key="cat"
            type="button"
            class="category-pill"
            :class="{ 'is-active': selectedCategory === cat }"
            @click="selectedCategory = cat"
          >
            {{ cat }}
          </button>
        </div>

        <div class="field-label">{{ t('workOrders.descLabel') }}</div>
        <van-field
          v-model="contentInput"
          type="textarea"
          rows="3"
          autosize
          maxlength="500"
          show-word-limit
          :placeholder="t('workOrders.descPlaceholder')"
          class="desc-field"
        />

        <div class="submit-wrap">
          <van-button
            round
            block
            type="primary"
            :loading="submitting"
            :disabled="submitting"
            :loading-text="t('workOrders.submitting')"
            @click="handleSubmit"
          >
            {{ t('workOrders.submitBtn') }}
          </van-button>
        </div>
      </section>

      <section class="orders-section">
        <div class="section-head">
          <span class="section-title">{{ t('workOrders.listTitle') }}</span>
          <span class="section-sub">{{ t('workOrders.totalCount', { count: total }) }}</span>
        </div>

        <div v-if="loading && records.length === 0" class="loading-box">
          <van-loading size="22px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
        </div>

        <van-empty
          v-else-if="records.length === 0"
          :description="t('workOrders.empty')"
          image-size="68"
        />

        <div v-else class="order-list">
          <button
            v-for="item in records"
            :key="item.id"
            type="button"
            class="order-card gold-card"
            @click="openDetail(item)"
          >
            <div class="order-top">
              <span class="order-category">{{ item.category }}</span>
              <van-tag
                :type="item.status === 1 ? 'success' : 'warning'"
                plain
                round
              >
                {{ item.status === 1 ? t('workOrders.statusReplied') : t('workOrders.statusPending') }}
              </van-tag>
            </div>

            <div class="order-content">{{ item.content }}</div>

            <div v-if="item.status === 1 && item.replyContent" class="order-reply-preview">
              {{ t('workOrders.replyPrefix') }}{{ item.replyContent }}
            </div>

            <div class="order-meta mono-num">
              <span>{{ t('recharge.orderNoPrefix') }}{{ item.orderNo }}</span>
              <span>{{ formatDateTime(item.createTime) }}</span>
            </div>
          </button>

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

    <van-popup
      v-model:show="detailVisible"
      round
      position="bottom"
      class="detail-popup"
    >
      <div v-if="activeOrder" class="detail-sheet">
        <div class="detail-head">
          <div>
            <div class="detail-title">{{ activeOrder.category }}</div>
            <div class="detail-order-no mono-num">{{ t('workOrders.orderNoPrefix') }}{{ activeOrder.orderNo }}</div>
          </div>
          <button type="button" class="close-btn" @click="detailVisible = false">
            <van-icon name="cross" />
          </button>
        </div>

        <div class="detail-status-row">
          <van-tag
            :type="activeOrder.status === 1 ? 'success' : 'warning'"
            plain
            round
          >
            {{ activeOrder.status === 1 ? t('workOrders.statusReplied') : t('workOrders.statusPending') }}
          </van-tag>
          <span class="detail-time">{{ t('workOrders.submitTimePrefix') }}{{ formatDateTime(activeOrder.createTime) }}</span>
        </div>

        <div v-if="loadingDetail" class="detail-loading">
          <van-loading size="18px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
        </div>

        <div class="detail-block">
          <div class="detail-block-label">{{ t('workOrders.myQuestion') }}</div>
          <div class="detail-block-text">{{ activeOrder.content }}</div>
        </div>

        <div class="detail-block is-reply">
          <div class="detail-block-label">{{ t('workOrders.supportReply') }}</div>
          <template v-if="activeOrder.status === 1 && activeOrder.replyContent">
            <div class="detail-block-text">{{ activeOrder.replyContent }}</div>
            <div class="reply-meta">
              <span v-if="activeOrder.replyBy">{{ t('workOrders.replyByPrefix') }}{{ activeOrder.replyBy }}</span>
              <span v-if="activeOrder.replyTime">{{ t('workOrders.replyTimePrefix') }}{{ formatDateTime(activeOrder.replyTime) }}</span>
            </div>
          </template>
          <div v-else class="reply-pending">
            {{ t('workOrders.replyPendingTip') }}
          </div>
        </div>

        <div class="detail-actions">
          <van-button round block type="primary" @click="detailVisible = false">
            {{ t('common.close') }}
          </van-button>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { opsApi } from '@/api/ops';
import type { WorkOrderItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const { t } = useI18n();
const router = useRouter();
const authStore = useAuthStore();

const categoryOptions = [
  '充值/提现问题',
  '游戏/开奖异常',
  '活动/返佣咨询',
  '账号/安全问题',
  '其他建议',
];

const selectedCategory = ref(categoryOptions[0]);
const contentInput = ref('');
const submitting = ref(false);

const records = ref<WorkOrderItem[]>([]);
const pageNo = ref(1);
const pageSize = 10;
const total = ref(0);
const loading = ref(false);

const detailVisible = ref(false);
const loadingDetail = ref(false);
const activeOrder = ref<WorkOrderItem | null>(null);

const hasMore = computed(() => records.value.length < total.value);

async function fetchPage(targetPage: number, append: boolean): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const res = await opsApi.getWorkOrders({
      pageNo: targetPage,
      pageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    pageNo.value = res.pageNo;
    total.value = res.total;
    records.value = append ? [...records.value, ...res.records] : res.records;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载工单列表失败';
    showToast(message);
  } finally {
    loading.value = false;
  }
}

async function refreshList(): Promise<void> {
  await fetchPage(1, false);
}

async function loadMore(): Promise<void> {
  if (!hasMore.value || loading.value) return;
  await fetchPage(pageNo.value + 1, true);
}

async function handleSubmit(): Promise<void> {
  if (submitting.value) return;
  const trimmedContent = contentInput.value.trim();
  if (!trimmedContent) {
    showToast('请填写问题描述');
    return;
  }

  submitting.value = true;
  try {
    await opsApi.submitWorkOrder({
      category: selectedCategory.value,
      content: trimmedContent,
    });
    showSuccessToast('工单提交成功');
    contentInput.value = '';
    await refreshList();
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '提交工单失败';
    showToast(message);
  } finally {
    submitting.value = false;
  }
}

async function openDetail(item: WorkOrderItem): Promise<void> {
  activeOrder.value = item;
  detailVisible.value = true;
  loadingDetail.value = true;

  try {
    const latest = await opsApi.getWorkOrderDetail(item.id);
    activeOrder.value = latest;
    const index = records.value.findIndex((row) => row.id === item.id);
    if (index !== -1) {
      records.value[index] = latest;
    }
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '获取工单最新状态失败';
    showToast(message);
  } finally {
    loadingDetail.value = false;
  }
}

onMounted(() => {
  void refreshList();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 28px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.self-service-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.self-service-banner__info {
  flex: 1;
  min-width: 0;
}

.self-service-banner__title {
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
}

.self-service-banner__sub {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.self-service-banner__btn {
  flex-shrink: 0;
  font-weight: 600;
}

.card-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
  margin-bottom: 12px;
}

.field-label {
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.category-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}

.category-pill {
  padding: 6px 12px;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.category-pill.is-active {
  background: rgba(212, 175, 55, 0.16);
  border-color: var(--gold-primary);
  color: var(--gold-light);
  font-weight: 600;
}

.desc-field {
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  margin-bottom: 14px;
}

.submit-wrap {
  margin-top: 4px;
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

.order-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.order-card {
  width: 100%;
  text-align: left;
  cursor: pointer;
  color: var(--text-primary);
}

.order-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.order-category {
  font-size: 14px;
  font-weight: 600;
  color: var(--gold-light);
}

.order-content {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 8px;
}

.order-reply-preview {
  padding: 6px 10px;
  border-radius: 8px;
  background: rgba(46, 189, 133, 0.1);
  border: 1px solid rgba(46, 189, 133, 0.24);
  color: #7ee2b8;
  font-size: 12px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  margin-bottom: 8px;
}

.order-meta {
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

.detail-sheet {
  padding: 18px 16px 24px;
  background: var(--bg-card);
}

.detail-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.detail-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--gold-light);
}

.detail-order-no {
  font-size: 12px;
  color: var(--text-muted);
  margin-top: 2px;
}

.close-btn {
  border: none;
  background: rgba(255, 255, 255, 0.06);
  color: var(--text-secondary);
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  cursor: pointer;
}

.detail-status-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border-subtle);
}

.detail-time {
  font-size: 12px;
  color: var(--text-muted);
}

.detail-loading {
  display: flex;
  justify-content: center;
  margin-bottom: 10px;
}

.detail-block {
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  margin-bottom: 12px;
}

.detail-block.is-reply {
  border-color: rgba(212, 175, 55, 0.24);
}

.detail-block-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--gold-light);
  margin-bottom: 6px;
}

.detail-block-text {
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-primary);
  white-space: pre-wrap;
  word-break: break-word;
}

.reply-meta {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  margin-top: 8px;
  font-size: 11px;
  color: var(--text-muted);
}

.reply-pending {
  font-size: 12px;
  color: var(--text-secondary);
}

.detail-actions {
  margin-top: 16px;
}
</style>
