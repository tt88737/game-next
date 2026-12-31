<template>
  <div class="kyc-page">
    <van-nav-bar
      :title="t('kyc.navTitle')"
      left-arrow
      fixed
      placeholder
      @click-left="goBack"
    />

    <div class="page-body">
      <div v-if="initialLoading" class="loading-wrap">
        <van-loading size="24px">{{ t('common.loading') }}</van-loading>
      </div>

      <template v-else>
        <!-- 状态概览卡 -->
        <div class="gold-card status-card">
          <div class="status-card__top">
            <span class="status-card__label">{{ t('kyc.currentStatusLabel') }}</span>
            <van-tag :type="statusTagType" round size="medium">
              {{ statusLabel }}
            </van-tag>
          </div>
          <div class="status-card__desc">{{ statusDesc }}</div>

          <div v-if="kycInfo?.status === 'REJECTED' && kycInfo.rejectReason" class="reject-box">
            <van-icon name="warning-o" />
            <div>
              <div class="reject-box__title">{{ t('kyc.rejectReasonLabel') }}</div>
              <div class="reject-box__text">{{ kycInfo.rejectReason }}</div>
            </div>
          </div>
        </div>

        <!-- 已提交 / 已通过 只读信息（仅脱敏证件号） -->
        <div
          v-if="kycInfo && (kycInfo.status === 'PENDING' || kycInfo.status === 'APPROVED')"
          class="gold-card readonly-card"
        >
          <div class="section-title">{{ t('kyc.submittedInfoTitle') }}</div>
          <div class="info-row">
            <span class="info-label">{{ t('kyc.realNameLabel') }}</span>
            <span class="info-value">{{ kycInfo.realName || '--' }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">{{ t('kyc.idTypeLabel') }}</span>
            <span class="info-value">{{ getIdTypeLabel(kycInfo.idType) }}</span>
          </div>
          <div class="info-row">
            <span class="info-label">{{ t('kyc.idNumberLabel') }}</span>
            <span class="info-value mono-num">{{ kycInfo.idNumberMasked || '--' }}</span>
          </div>
          <div v-if="kycInfo.createTime" class="info-row">
            <span class="info-label">{{ t('kyc.submitTimeLabel') }}</span>
            <span class="info-value mono-num">{{ formatDateTimeInSiteTz(kycInfo.createTime) }}</span>
          </div>
          <div v-if="kycInfo.reviewTime" class="info-row">
            <span class="info-label">{{ t('kyc.reviewTimeLabel') }}</span>
            <span class="info-value mono-num">{{ formatDateTimeInSiteTz(kycInfo.reviewTime) }}</span>
          </div>

          <div
            v-if="readonlyPhotos.length > 0"
            class="readonly-photo-grid"
          >
            <div v-for="item in readonlyPhotos" :key="item.slot" class="readonly-photo-item">
              <div class="readonly-photo-label">{{ item.label }}</div>
              <img
                v-if="previewUrls[item.slot]"
                :src="previewUrls[item.slot]"
                :alt="item.label"
                class="readonly-photo-img"
              />
              <div v-else class="readonly-photo-loading">
                <van-loading size="18px" />
              </div>
            </div>
          </div>
        </div>

        <!-- 未提交 / 已驳回 提交表单 -->
        <div v-else class="gold-card form-card">
          <div class="section-title">{{ t('kyc.formTitle') }}</div>
          <div class="section-tip">{{ t('kyc.formTip') }}</div>

          <van-form @submit="handleSubmit">
            <van-cell-group inset class="kyc-group">
              <van-field
                v-model.trim="form.realName"
                name="realName"
                :label="t('kyc.realNameLabel')"
                :placeholder="t('kyc.realNamePlaceholder')"
                maxlength="64"
                clearable
                :rules="[{ required: true, message: t('kyc.realNameRequired') }]"
              />

              <van-field
                :model-value="getIdTypeLabel(form.idType)"
                name="idType"
                is-link
                readonly
                :label="t('kyc.idTypeLabel')"
                @click="showIdTypePopup = true"
              />

              <van-field
                v-model.trim="form.idNumber"
                name="idNumber"
                :label="t('kyc.idNumberLabel')"
                :placeholder="t('kyc.idNumberPlaceholder')"
                maxlength="40"
                clearable
                :rules="[{ required: true, message: t('kyc.idNumberRequired') }]"
              />
            </van-cell-group>

            <!-- 证件上传区 -->
            <div class="upload-section">
              <div class="upload-item">
                <div class="upload-label">
                  <span>{{ t('kyc.frontPhotoLabel') }}</span>
                  <span class="required-mark">*</span>
                </div>
                <input
                  ref="frontInputRef"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  class="hidden-file"
                  @change="onFileSelected($event, 'front')"
                />
                <button
                  type="button"
                  class="upload-box tap-press"
                  :disabled="uploadingSlot === 'front'"
                  @click="pickFile('front')"
                >
                  <img
                    v-if="previewUrls.front"
                    :src="previewUrls.front"
                    alt="front"
                    class="upload-preview"
                  />
                  <div v-else class="upload-placeholder">
                    <van-loading v-if="uploadingSlot === 'front'" size="20px" />
                    <template v-else>
                      <van-icon name="photograph" class="upload-icon" />
                      <span>{{ t('kyc.uploadTap') }}</span>
                    </template>
                  </div>
                </button>
              </div>

              <div class="upload-item">
                <div class="upload-label">
                  <span>{{ t('kyc.backPhotoLabel') }}</span>
                  <span class="optional-mark">{{ t('kyc.optionalTag') }}</span>
                </div>
                <input
                  ref="backInputRef"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  class="hidden-file"
                  @change="onFileSelected($event, 'back')"
                />
                <button
                  type="button"
                  class="upload-box tap-press"
                  :disabled="uploadingSlot === 'back'"
                  @click="pickFile('back')"
                >
                  <img
                    v-if="previewUrls.back"
                    :src="previewUrls.back"
                    alt="back"
                    class="upload-preview"
                  />
                  <div v-else class="upload-placeholder">
                    <van-loading v-if="uploadingSlot === 'back'" size="20px" />
                    <template v-else>
                      <van-icon name="photograph" class="upload-icon" />
                      <span>{{ t('kyc.uploadTap') }}</span>
                    </template>
                  </div>
                </button>
              </div>

              <div class="upload-item">
                <div class="upload-label">
                  <span>{{ t('kyc.selfiePhotoLabel') }}</span>
                  <span class="required-mark">*</span>
                </div>
                <input
                  ref="selfieInputRef"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  class="hidden-file"
                  @change="onFileSelected($event, 'selfie')"
                />
                <button
                  type="button"
                  class="upload-box tap-press"
                  :disabled="uploadingSlot === 'selfie'"
                  @click="pickFile('selfie')"
                >
                  <img
                    v-if="previewUrls.selfie"
                    :src="previewUrls.selfie"
                    alt="selfie"
                    class="upload-preview"
                  />
                  <div v-else class="upload-placeholder">
                    <van-loading v-if="uploadingSlot === 'selfie'" size="20px" />
                    <template v-else>
                      <van-icon name="user-circle-o" class="upload-icon" />
                      <span>{{ t('kyc.uploadTap') }}</span>
                    </template>
                  </div>
                </button>
              </div>
            </div>

            <div class="upload-hint">{{ t('kyc.uploadRuleHint') }}</div>

            <div class="submit-wrap">
              <van-button
                round
                block
                type="primary"
                native-type="submit"
                :loading="submitting"
                :disabled="submitting || Boolean(uploadingSlot)"
              >
                {{ t('kyc.submitBtn') }}
              </van-button>
            </div>
          </van-form>
        </div>
      </template>
    </div>

    <van-popup v-model:show="showIdTypePopup" position="bottom" round closeable>
      <div class="type-popup">
        <div class="type-popup__title gold-text">{{ t('kyc.idTypeLabel') }}</div>
        <div class="type-list">
          <button
            v-for="opt in idTypeOptions"
            :key="opt.value"
            type="button"
            class="type-item tap-press"
            :class="{ 'is-active': form.idType === opt.value }"
            @click="selectIdType(opt.value)"
          >
            <span>{{ opt.label }}</span>
            <van-icon v-if="form.idType === opt.value" name="success" class="type-check" />
          </button>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { complianceApi } from '@/api/compliance';
import type { KycIdType, KycSubmissionInfo } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatDateTimeInSiteTz } from '@/shared/utils/datetime';
import { ApiError } from '@/utils/http';

type UploadSlot = 'front' | 'back' | 'selfie';

const router = useRouter();
const { t } = useI18n();

const initialLoading = ref(true);
const submitting = ref(false);
const uploadingSlot = ref<UploadSlot | null>(null);
const showIdTypePopup = ref(false);
const kycInfo = ref<KycSubmissionInfo | null>(null);

const frontInputRef = ref<HTMLInputElement | null>(null);
const backInputRef = ref<HTMLInputElement | null>(null);
const selfieInputRef = ref<HTMLInputElement | null>(null);

const previewUrls = reactive<Record<UploadSlot, string>>({
  front: '',
  back: '',
  selfie: '',
});
const managedBlobUrls = reactive<Record<UploadSlot, string>>({
  front: '',
  back: '',
  selfie: '',
});
const previewSeq: Record<UploadSlot, number> = {
  front: 0,
  back: 0,
  selfie: 0,
};

function revokeSlotBlob(slot: UploadSlot): void {
  const existing = managedBlobUrls[slot];
  if (existing) {
    URL.revokeObjectURL(existing);
    managedBlobUrls[slot] = '';
  }
}

function revokeAllBlobs(): void {
  revokeSlotBlob('front');
  revokeSlotBlob('back');
  revokeSlotBlob('selfie');
}

async function resolvePreviewUrl(slot: UploadSlot, rawUrl?: string | null): Promise<void> {
  const seq = ++previewSeq[slot];
  const url = (rawUrl || '').trim();
  if (!url) {
    revokeSlotBlob(slot);
    previewUrls[slot] = '';
    return;
  }

  if (url.startsWith('/uploads/kyc/')) {
    try {
      const blobUrl = await complianceApi.fetchKycFileBlobUrl(url);
      if (seq !== previewSeq[slot]) {
        URL.revokeObjectURL(blobUrl);
        return;
      }
      revokeSlotBlob(slot);
      managedBlobUrls[slot] = blobUrl;
      previewUrls[slot] = blobUrl;
    } catch {
      if (seq === previewSeq[slot]) {
        revokeSlotBlob(slot);
        previewUrls[slot] = '';
      }
    }
    return;
  }

  revokeSlotBlob(slot);
  previewUrls[slot] = url;
}

const readonlyPhotos = computed<Array<{ slot: UploadSlot; label: string; url: string }>>(() => {
  if (!kycInfo.value) return [];
  const items: Array<{ slot: UploadSlot; label: string; url: string }> = [];
  if (kycInfo.value.frontImageUrl) {
    items.push({ slot: 'front', label: t('kyc.frontPhotoLabel'), url: kycInfo.value.frontImageUrl });
  }
  if (kycInfo.value.backImageUrl) {
    items.push({ slot: 'back', label: t('kyc.backPhotoLabel'), url: kycInfo.value.backImageUrl });
  }
  if (kycInfo.value.selfieUrl) {
    items.push({ slot: 'selfie', label: t('kyc.selfiePhotoLabel'), url: kycInfo.value.selfieUrl });
  }
  return items;
});

const form = reactive<{
  realName: string;
  idType: KycIdType;
  idNumber: string;
  frontImageUrl: string;
  backImageUrl: string;
  selfieUrl: string;
}>({
  realName: '',
  idType: 'ID_CARD',
  idNumber: '',
  frontImageUrl: '',
  backImageUrl: '',
  selfieUrl: '',
});

const idTypeOptions = computed<Array<{ value: KycIdType; label: string }>>(() => [
  { value: 'ID_CARD', label: t('kyc.idTypeIdCard') },
  { value: 'PASSPORT', label: t('kyc.idTypePassport') },
  { value: 'DRIVER_LICENSE', label: t('kyc.idTypeDriverLicense') },
]);

function getIdTypeLabel(type?: string | null): string {
  const matched = idTypeOptions.value.find((item) => item.value === type);
  return matched ? matched.label : t('kyc.idTypeIdCard');
}

const statusLabel = computed(() => {
  const s = kycInfo.value?.status ?? 'UNSUBMITTED';
  if (s === 'APPROVED') return t('kyc.statusApproved');
  if (s === 'PENDING') return t('kyc.statusPending');
  if (s === 'REJECTED') return t('kyc.statusRejected');
  return t('kyc.statusUnsubmitted');
});

const statusTagType = computed<'success' | 'warning' | 'danger' | 'default'>(() => {
  const s = kycInfo.value?.status ?? 'UNSUBMITTED';
  if (s === 'APPROVED') return 'success';
  if (s === 'PENDING') return 'warning';
  if (s === 'REJECTED') return 'danger';
  return 'default';
});

const statusDesc = computed(() => {
  const s = kycInfo.value?.status ?? 'UNSUBMITTED';
  if (s === 'APPROVED') return t('kyc.statusApprovedDesc');
  if (s === 'PENDING') return t('kyc.statusPendingDesc');
  if (s === 'REJECTED') return t('kyc.statusRejectedDesc');
  return t('kyc.statusUnsubmittedDesc');
});

function selectIdType(val: KycIdType): void {
  form.idType = val;
  showIdTypePopup.value = false;
}

function pickFile(slot: UploadSlot): void {
  if (uploadingSlot.value) return;
  if (slot === 'front') frontInputRef.value?.click();
  else if (slot === 'back') backInputRef.value?.click();
  else selfieInputRef.value?.click();
}

async function onFileSelected(event: Event, slot: UploadSlot): Promise<void> {
  const input = event.target as HTMLInputElement | null;
  const file = input?.files?.[0];
  if (input) input.value = '';
  if (!file) return;

  const allowedTypes = ['image/jpeg', 'image/png', 'image/webp'];
  const ext = file.name.split('.').pop()?.toLowerCase() ?? '';
  const allowedExts = ['jpg', 'jpeg', 'png', 'webp'];
  if (!allowedTypes.includes(file.type) && !allowedExts.includes(ext)) {
    showToast(t('kyc.uploadTypeError'));
    return;
  }
  if (file.size > 5 * 1024 * 1024) {
    showToast(t('kyc.uploadSizeError'));
    return;
  }

  uploadingSlot.value = slot;
  try {
    const res = await complianceApi.uploadKycImage(file);
    if (!res?.url) {
      showToast(t('common.operationFailed'));
      return;
    }
    if (slot === 'front') form.frontImageUrl = res.url;
    else if (slot === 'back') form.backImageUrl = res.url;
    else form.selfieUrl = res.url;
    await resolvePreviewUrl(slot, res.url);
    showSuccessToast(t('kyc.uploadSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    uploadingSlot.value = null;
  }
}

async function loadStatus(): Promise<void> {
  try {
    const data = await complianceApi.getKycStatus();
    kycInfo.value = data;
    if (data && (data.status === 'PENDING' || data.status === 'APPROVED')) {
      await Promise.all([
        resolvePreviewUrl('front', data.frontImageUrl),
        resolvePreviewUrl('back', data.backImageUrl),
        resolvePreviewUrl('selfie', data.selfieUrl),
      ]);
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  }
}

async function handleSubmit(): Promise<void> {
  if (submitting.value || uploadingSlot.value) return;
  if (!form.frontImageUrl) {
    showToast(t('kyc.frontPhotoRequired'));
    return;
  }
  if (!form.selfieUrl) {
    showToast(t('kyc.selfiePhotoRequired'));
    return;
  }

  submitting.value = true;
  try {
    const res = await complianceApi.submitKyc({
      realName: form.realName,
      idType: form.idType,
      idNumber: form.idNumber,
      frontImageUrl: form.frontImageUrl,
      backImageUrl: form.backImageUrl || undefined,
      selfieUrl: form.selfieUrl,
    });
    kycInfo.value = res;
    form.idNumber = '';
    await Promise.all([
      resolvePreviewUrl('front', res?.frontImageUrl || form.frontImageUrl),
      resolvePreviewUrl('back', res?.backImageUrl || form.backImageUrl),
      resolvePreviewUrl('selfie', res?.selfieUrl || form.selfieUrl),
    ]);
    showSuccessToast(t('kyc.submitSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    submitting.value = false;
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
    await loadStatus();
  } finally {
    initialLoading.value = false;
  }
});

onBeforeUnmount(() => {
  revokeAllBlobs();
});
</script>

<style scoped>
.kyc-page {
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

.status-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.status-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.status-card__label {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.status-card__desc {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.reject-box {
  margin-top: 4px;
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(229, 83, 83, 0.1);
  border: 1px solid rgba(229, 83, 83, 0.3);
  color: var(--status-danger);
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.reject-box__title {
  font-size: 12px;
  font-weight: 700;
}

.reject-box__text {
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.45;
}

.section-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}

.section-tip {
  margin-top: 4px;
  margin-bottom: 12px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.readonly-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.info-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px solid var(--border-subtle);
  font-size: 13px;
}

.info-row:last-child {
  border-bottom: none;
  padding-bottom: 0;
}

.info-label {
  color: var(--text-secondary);
}

.info-value {
  color: var(--text-primary);
  font-weight: 600;
  text-align: right;
}

.readonly-photo-grid {
  margin-top: 4px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.readonly-photo-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.readonly-photo-label {
  font-size: 11px;
  color: var(--text-muted);
  text-align: center;
}

.readonly-photo-img,
.readonly-photo-loading {
  width: 100%;
  height: 68px;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
}

.readonly-photo-img {
  object-fit: cover;
}

.readonly-photo-loading {
  display: flex;
  align-items: center;
  justify-content: center;
}

.kyc-group {
  margin: 0 !important;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
}

.upload-section {
  margin-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.upload-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.upload-label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.required-mark {
  color: var(--status-danger);
}

.optional-mark {
  font-size: 11px;
  font-weight: 400;
  color: var(--text-muted);
}

.hidden-file {
  display: none;
}

.upload-box {
  width: 100%;
  height: 132px;
  padding: 0;
  border-radius: 12px;
  border: 1px dashed var(--border-gold);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.upload-preview {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.upload-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  font-size: 12px;
}

.upload-icon {
  font-size: 28px;
  color: var(--gold-primary);
}

.upload-hint {
  margin-top: 10px;
  font-size: 11px;
  color: var(--text-muted);
}

.submit-wrap {
  margin-top: 16px;
}

.type-popup {
  padding: 18px 16px calc(24px + var(--safe-bottom));
  background: var(--bg-card);
  color: var(--text-primary);
}

.type-popup__title {
  font-size: 16px;
  font-weight: 700;
  margin-bottom: 12px;
}

.type-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.type-item {
  width: 100%;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-primary);
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  cursor: pointer;
}

.type-item.is-active {
  border-color: var(--border-gold);
  background: var(--surface-accent-soft);
  color: var(--gold-light);
  font-weight: 600;
}

.type-check {
  color: var(--gold-primary);
}
</style>
