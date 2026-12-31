<template>
  <div class="messages-page">
    <van-nav-bar
      :title="t('messages.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshList"
    />

    <div class="page-body">
      <div v-if="loading && records.length === 0" class="loading-box">
        <van-loading size="22px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
      </div>

      <van-empty
        v-else-if="records.length === 0"
        :description="t('messages.empty')"
        image-size="68"
      />

      <div v-else class="message-list">
        <button
          v-for="item in records"
          :key="item.id"
          type="button"
          class="message-card gold-card"
          :class="{ 'is-unread': isUnread(item) }"
          @click="openDetail(item)"
        >
          <div class="message-top">
            <div class="message-title-wrap">
              <span v-if="isUnread(item)" class="unread-dot" />
              <span class="message-title">{{ item.title }}</span>
            </div>
            <van-tag
              :type="isUnread(item) ? 'warning' : 'default'"
              plain
              round
            >
              {{ isUnread(item) ? t('messages.unread') : t('messages.read') }}
            </van-tag>
          </div>

          <div class="message-preview">{{ item.content }}</div>

          <div class="message-meta">
            <span class="scope-tag">
              {{ isBroadcast(item) ? t('messages.broadcast') : t('messages.personal') }}
            </span>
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
    </div>

    <van-popup
      v-model:show="detailVisible"
      round
      position="bottom"
      class="detail-popup"
    >
      <div v-if="activeMessage" class="detail-sheet">
        <div class="detail-head">
          <div class="detail-title">{{ activeMessage.title }}</div>
          <button type="button" class="close-btn" @click="detailVisible = false">
            <van-icon name="cross" />
          </button>
        </div>

        <div class="detail-meta">
          <van-tag type="warning" plain round>
            {{ isBroadcast(activeMessage) ? t('messages.broadcast') : t('messages.personal') }}
          </van-tag>
          <span class="detail-time">{{ formatDateTime(activeMessage.createTime) }}</span>
        </div>

        <div class="detail-content">{{ activeMessage.content }}</div>

        <div class="detail-actions">
          <van-button round block type="primary" @click="detailVisible = false">
            {{ t('common.confirm') }}
          </van-button>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showToast } from 'vant';
import { opsApi } from '@/api/ops';
import type { SiteMessageItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const { t } = useI18n();
const router = useRouter();
const authStore = useAuthStore();

const records = ref<SiteMessageItem[]>([]);
const pageNo = ref(1);
const pageSize = 15;
const total = ref(0);
const loading = ref(false);

const detailVisible = ref(false);
const activeMessage = ref<SiteMessageItem | null>(null);

const hasMore = computed(() => records.value.length < total.value);

function isUnread(item: SiteMessageItem): boolean {
  return item.isRead === 0 || item.isRead === false;
}

function isBroadcast(item: SiteMessageItem): boolean {
  return String(item.userId ?? '') === '0';
}

async function fetchPage(targetPage: number, append: boolean): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const res = await opsApi.getMessages({
      pageNo: targetPage,
      pageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    pageNo.value = res.pageNo;
    total.value = res.total;
    records.value = append ? [...records.value, ...res.records] : res.records;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载站内信失败';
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

async function openDetail(item: SiteMessageItem): Promise<void> {
  activeMessage.value = item;
  detailVisible.value = true;

  if (!isUnread(item)) return;

  try {
    await opsApi.markMessageRead(item.id);
    item.isRead = 1;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '标记已读失败';
    showToast(message);
  }
}

onMounted(() => {
  void refreshList();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 28px;
}

.loading-box {
  display: flex;
  justify-content: center;
  padding: 36px 0;
}

.message-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.message-card {
  width: 100%;
  text-align: left;
  cursor: pointer;
  color: var(--text-primary);
  transition: border-color 0.2s ease;
}

.message-card.is-unread {
  border-color: rgba(212, 175, 55, 0.52);
}

.message-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.message-title-wrap {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
  flex: 1;
}

.unread-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--gold-primary);
  box-shadow: 0 0 6px rgba(212, 175, 55, 0.7);
  flex-shrink: 0;
}

.message-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--gold-light);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.message-preview {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 8px;
}

.message-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  color: var(--text-muted);
}

.scope-tag {
  color: var(--gold-primary);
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
  line-height: 1.4;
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

.detail-meta {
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

.detail-content {
  font-size: 14px;
  line-height: 1.7;
  color: var(--text-primary);
  white-space: pre-wrap;
  word-break: break-word;
  min-height: 80px;
  max-height: 46vh;
  overflow-y: auto;
  margin-bottom: 18px;
}
</style>
