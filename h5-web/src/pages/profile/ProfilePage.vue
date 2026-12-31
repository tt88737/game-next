<template>
  <div class="profile-page">
    <van-nav-bar
      :title="t('profile.navTitle')"
      :right-text="currentLocaleShortLabel"
      fixed
      placeholder
      @click-right="handleToggleLocale"
    />

    <van-pull-refresh v-model="refreshing" @refresh="onPullRefresh">
      <div class="page-body">
        <app-skeleton v-if="initialLoading" variant="profile" />
        <template v-else>
          <div class="profile-card gold-card">
        <div class="avatar-box tap-press" @click="openSecurityPopup('avatar')">
          <img
            v-if="isImageAvatar(profile?.avatar)"
            :src="profile?.avatar || ''"
            alt="avatar"
            class="avatar-img"
          />
          <span v-else>{{ formatAvatarGlyph(profile?.avatar) }}</span>
        </div>
        <div class="profile-info">
          <div class="profile-name">
            <span>{{ profile?.nickname || profile?.account || t('profile.defaultName') }}</span>
            <van-tag type="success" plain round>{{ t('profile.statusNormal') }}</van-tag>
          </div>
          <div class="profile-account mono-num">{{ t('profile.accountLabel') }}{{ profile?.account || '--' }}</div>
          <div class="profile-time">{{ t('profile.registerTimeLabel') }}{{ formatDateTime(profile?.createTime) }}</div>
        </div>
      </div>

      <wallet-summary-card :wallet="wallet" :loading="loading" @refresh="loadAll">
        <template #actions>
          <van-button
            round
            block
            size="small"
            type="primary"
            icon="balance-pay"
            class="tap-press"
            @click="goPage('/recharge')"
          >
            {{ t('profile.depositNow') }}
          </van-button>
          <van-button
            round
            block
            size="small"
            plain
            type="warning"
            icon="cash-on-deliver"
            class="tap-press"
            @click="goPage('/withdraw')"
          >
            {{ t('profile.withdrawNow') }}
          </van-button>
        </template>
      </wallet-summary-card>

      <!-- 常用金刚区（6 宫格） -->
      <div class="kingkong-card gold-card">
        <button type="button" class="kingkong-item tap-press" @click="goPage('/bet-history')">
          <div class="kingkong-icon"><van-icon name="records-o" /></div>
          <span class="kingkong-label">{{ t('profile.betHistoryTitle') }}</span>
        </button>
        <button type="button" class="kingkong-item tap-press" @click="goPage('/ledger')">
          <div class="kingkong-icon"><van-icon name="orders-o" /></div>
          <span class="kingkong-label">{{ t('profile.ledgerTitle') }}</span>
        </button>
        <button type="button" class="kingkong-item tap-press" @click="goPage('/bank-cards')">
          <div class="kingkong-icon"><van-icon name="credit-pay" /></div>
          <span class="kingkong-label">{{ t('profile.bankCardsTitle') }}</span>
        </button>
        <button type="button" class="kingkong-item tap-press" @click="goPage('/self-service')">
          <div class="kingkong-icon is-accent"><van-icon name="replay" /></div>
          <span class="kingkong-label">{{ t('profile.depositClaim') }}</span>
        </button>
        <button type="button" class="kingkong-item tap-press" @click="goPage('/vip')">
          <div class="kingkong-icon"><van-icon name="vip-card-o" /></div>
          <span class="kingkong-label">{{ t('profile.vipClub') }}</span>
        </button>
        <button type="button" class="kingkong-item tap-press" @click="goPage('/wash')">
          <div class="kingkong-icon"><van-icon name="gold-coin-o" /></div>
          <span class="kingkong-label">{{ t('profile.cashback') }}</span>
        </button>
      </div>

      <!-- 分组菜单 1：资产与记录 -->
      <div class="menu-section-title">{{ t('profile.groupAssets') }}</div>
      <van-cell-group inset class="menu-group">
        <van-cell
          v-if="features.enableSafe"
          :title="t('profile.safeTitle')"
          icon="shield-o"
          is-link
          :value="t('profile.safeValue')"
          @click="goPage('/safe')"
        />
        <van-cell
          :title="t('profile.rechargeRecordTitle')"
          icon="balance-o"
          is-link
          @click="goPage('/recharge')"
        />
        <van-cell
          :title="t('profile.withdrawRecordTitle')"
          icon="cash-back-record-o"
          is-link
          @click="goPage('/withdraw')"
        />
        <van-cell
          :title="t('profile.selfServiceTitle')"
          icon="replay"
          is-link
          :value="t('profile.selfServiceValue')"
          @click="goPage('/self-service')"
        />
      </van-cell-group>

      <!-- 分组菜单 2：福利与推广 -->
      <div class="menu-section-title">{{ t('profile.groupRewards') }}</div>
      <van-cell-group inset class="menu-group">
        <van-cell
          v-if="features.enableAgentApply"
          :title="t('profile.promotionTitle')"
          icon="friends-o"
          is-link
          :value="t('profile.promotionValue')"
          @click="goPage('/promotion')"
        />
        <van-cell
          :title="t('profile.activityTitle')"
          icon="gift-o"
          is-link
          :value="t('profile.activityValue')"
          @click="goPage('/activity')"
        />
        <van-cell
          v-if="features.enableMall"
          :title="t('profile.mallTitle')"
          icon="shop-o"
          is-link
          :value="t('profile.mallValue')"
          @click="goPage('/mall')"
        />
      </van-cell-group>

      <!-- 分组菜单 3：安全与客服 -->
      <div class="menu-section-title">{{ t('profile.groupSecurity') }}</div>
      <van-cell-group inset class="menu-group">
        <van-cell
          :title="t('profile.securityTitle')"
          icon="lock"
          is-link
          :value="securitySummaryText"
          @click="openSecurityPopup('avatar')"
        />
        <van-cell
          v-if="compliance.enableResponsibleGaming"
          :title="t('rg.navTitle')"
          icon="shield-o"
          is-link
          :value="t('rg.entryValue')"
          @click="goPage('/responsible-gaming')"
        />
        <van-cell
          :title="t('kyc.navTitle')"
          icon="idcard"
          is-link
          @click="goPage('/kyc')"
        >
          <template #value>
            <van-tag :type="kycStatusTagType" round plain>
              {{ kycStatusLabel }}
            </van-tag>
          </template>
        </van-cell>
        <van-cell
          :title="t('compliance.legalTitle')"
          icon="description"
          is-link
          :value="t('compliance.entryValue')"
          @click="openLegalCenter"
        />
        <van-cell
          :title="t('profile.messagesTitle')"
          icon="envelop-o"
          is-link
          :value="t('profile.messagesValue')"
          @click="goPage('/messages')"
        />
        <van-cell
          v-if="features.enableLiveChat"
          :title="t('profile.serviceTitle')"
          icon="chat-o"
          is-link
          :value="t('profile.serviceValue')"
          @click="openCustomerServicePopup"
        />
        <van-cell
          :title="t('profile.workOrdersTitle')"
          icon="service-o"
          is-link
          :value="t('profile.workOrdersValue')"
          @click="goPage('/work-orders')"
        />
        <van-cell
          :title="t('profile.helpTitle')"
          icon="question-o"
          is-link
          :value="t('profile.helpValue')"
          @click="openHelpPopup"
        />
        <van-cell
          :title="t('profile.feedbackTitle')"
          icon="comment-o"
          is-link
          :value="t('profile.feedbackValue')"
          @click="openFeedbackPopup"
        />
        <van-cell
          :title="t('common.language')"
          icon="exchange"
          is-link
          :value="t('common.langName')"
          @click="handleToggleLocale"
        />
        <van-cell
          v-if="!isNativeApp"
          :title="t('profile.pwaTitle')"
          icon="upgrade"
          is-link
          :value="isInstalled ? t('profile.pwaInstalled') : t('profile.pwaFastOpen')"
          @click="triggerPwaInstall"
        />
        <van-cell
          v-if="hasApkDownloadUrl"
          :title="t('profile.apkTitle')"
          icon="down"
          is-link
          :value="t('profile.apkValue')"
          @click="onApkDownloadClick"
        />
        <van-cell
          v-else
          :title="t('profile.apkTitle')"
          icon="down"
          is-link
          :value="t('profile.notConfigured')"
          @click="handleMissingApkUrl"
        />
      </van-cell-group>

      <div class="logout-wrap">
        <van-button round block plain type="danger" class="tap-press" @click="handleLogout">
          {{ t('profile.logoutBtn') }}
        </van-button>
      </div>
        </template>
      </div>
    </van-pull-refresh>

    <!-- 账号安全中心弹窗 -->
    <van-popup
      v-model:show="showSecurityPopup"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '85vh' }"
    >
      <div class="security-popup">
        <div class="security-popup__title gold-text">{{ t('profile.securityTitle') }}</div>
        <van-tabs v-model:active="securityTab" shrink animated class="security-tabs">
          <!-- 修改头像 -->
          <van-tab :title="t('profile.securityTabAvatar')" name="avatar">
            <div class="sec-panel">
              <div class="sec-tip">{{ t('profile.avatarPresetTip') }}</div>
              <div class="avatar-presets">
                <button
                  v-for="preset in avatarPresets"
                  :key="preset"
                  type="button"
                  class="avatar-preset-btn tap-press"
                  :class="{ 'is-active': avatarInput === preset }"
                  @click="avatarInput = preset"
                >
                  {{ preset }}
                </button>
              </div>
              <van-field
                v-model.trim="avatarInput"
                :label="t('profile.avatarUrlLabel')"
                :placeholder="t('profile.avatarUrlPlaceholder')"
                clearable
                class="sec-field"
              />
              <div class="avatar-upload-row">
                <input
                  ref="avatarFileInputRef"
                  type="file"
                  accept="image/png,image/jpeg,image/webp,image/gif"
                  class="hidden-file-input"
                  @change="handleAvatarFileChange"
                />
                <van-button
                  size="small"
                  plain
                  type="primary"
                  round
                  icon="photograph"
                  :loading="uploadingAvatar"
                  :disabled="uploadingAvatar"
                  class="tap-press"
                  @click="triggerAvatarFilePick"
                >
                  {{ uploadingAvatar ? t('profile.avatarUploading') : t('profile.avatarUploadBtn') }}
                </van-button>
                <img
                  v-if="isImageAvatar(avatarInput)"
                  :src="avatarInput"
                  alt="preview"
                  class="avatar-upload-preview"
                />
              </div>
              <van-button
                round
                block
                type="primary"
                :loading="savingAvatar"
                :disabled="savingAvatar"
                class="sec-submit"
                @click="handleSaveAvatar"
              >
                {{ t('profile.avatarSaveBtn') }}
              </van-button>
            </div>
          </van-tab>

          <!-- 绑定手机/邮箱 -->
          <van-tab :title="t('profile.securityTabContact')" name="contact">
            <div class="sec-panel">
              <div class="contact-status-card">
                <div class="contact-status-row">
                  <span>{{ t('profile.contactBoundPhone') }}</span>
                  <span class="mono-num gold-text">
                    {{ profile?.phone || t('profile.contactUnbound') }}
                  </span>
                </div>
                <div class="contact-status-row">
                  <span>{{ t('profile.contactBoundEmail') }}</span>
                  <span class="mono-num gold-text">
                    {{ profile?.email || t('profile.contactUnbound') }}
                  </span>
                </div>
              </div>

              <van-form @submit="handleBindContact">
                <div class="contact-type-row">
                  <button
                    type="button"
                    class="type-pill tap-press"
                    :class="{ 'is-active': contactForm.contactType === 'PHONE' }"
                    @click="switchContactType('PHONE')"
                  >
                    {{ t('profile.contactPhone') }}
                  </button>
                  <button
                    type="button"
                    class="type-pill tap-press"
                    :class="{ 'is-active': contactForm.contactType === 'EMAIL' }"
                    @click="switchContactType('EMAIL')"
                  >
                    {{ t('profile.contactEmail') }}
                  </button>
                </div>

                <van-field
                  v-model.trim="contactForm.contactValue"
                  :label="t('profile.contactValueLabel')"
                  :placeholder="
                    contactForm.contactType === 'PHONE'
                      ? t('profile.contactPhonePlaceholder')
                      : t('profile.contactEmailPlaceholder')
                  "
                  clearable
                  class="sec-field"
                  :rules="[{ required: true, message: t('profile.contactValueLabel') }]"
                />
                <van-field
                  v-model.trim="contactForm.otpCode"
                  type="digit"
                  maxlength="6"
                  :label="t('profile.contactOtpLabel')"
                  :placeholder="t('profile.contactOtpPlaceholder')"
                  clearable
                  class="sec-field"
                  :rules="[{ required: true, message: t('profile.contactOtpRequired') }]"
                >
                  <template #button>
                    <van-button
                      size="small"
                      type="primary"
                      plain
                      round
                      :loading="sendingContactOtp"
                      :disabled="sendingContactOtp || contactOtpCountdown > 0"
                      @click="handleSendContactOtp"
                    >
                      {{
                        contactOtpCountdown > 0
                          ? t('login.resendOtpBtn', { seconds: contactOtpCountdown })
                          : t('login.sendOtpBtn')
                      }}
                    </van-button>
                  </template>
                </van-field>
                <van-button
                  round
                  block
                  type="primary"
                  native-type="submit"
                  :loading="savingContact"
                  :disabled="savingContact"
                  class="sec-submit"
                >
                  {{ t('profile.contactSaveBtn') }}
                </van-button>
              </van-form>
            </div>
          </van-tab>

          <!-- 修改登录密码 -->
          <van-tab :title="t('profile.securityTabPassword')" name="password">
            <div class="sec-panel">
              <van-form @submit="handleChangePassword">
                <van-field
                  v-model="pwdForm.oldPassword"
                  type="password"
                  :label="t('profile.oldPwdLabel')"
                  :placeholder="t('profile.oldPwdPlaceholder')"
                  class="sec-field"
                  :rules="[{ required: true, message: t('profile.oldPwdPlaceholder') }]"
                />
                <van-field
                  v-model="pwdForm.newPassword"
                  type="password"
                  :label="t('profile.newPwdLabel')"
                  :placeholder="t('profile.newPwdPlaceholder')"
                  class="sec-field"
                  :rules="[
                    { required: true, message: t('profile.newPwdPlaceholder') },
                    { validator: validatePwdLength, message: t('login.passwordLength') },
                  ]"
                />
                <van-field
                  v-model="pwdForm.confirmPassword"
                  type="password"
                  :label="t('profile.confirmNewPwdLabel')"
                  :placeholder="t('profile.confirmNewPwdPlaceholder')"
                  class="sec-field"
                  :rules="[
                    { required: true, message: t('profile.confirmNewPwdPlaceholder') },
                    { validator: validateConfirmNewPwd, message: t('login.confirmPasswordMismatch') },
                  ]"
                />
                <van-button
                  round
                  block
                  type="primary"
                  native-type="submit"
                  :loading="savingPassword"
                  :disabled="savingPassword"
                  class="sec-submit"
                >
                  {{ t('profile.pwdSaveBtn') }}
                </van-button>
              </van-form>
            </div>
          </van-tab>

          <!-- Google 2FA -->
          <van-tab :title="t('profile.securityTabTotp')" name="totp">
            <div class="sec-panel">
              <div class="totp-status-row">
                <span>{{ t('profile.totpStatusLabel') }}</span>
                <van-tag :type="isTotpEnabled ? 'success' : 'warning'" round>
                  {{ isTotpEnabled ? t('profile.totpEnabled') : t('profile.totpDisabled') }}
                </van-tag>
              </div>

              <template v-if="!isTotpEnabled">
                <div class="sec-tip">{{ t('profile.totpSetupTip') }}</div>
                <van-button
                  v-if="!totpSecret"
                  round
                  block
                  type="primary"
                  :loading="loadingTotpSetup"
                  :disabled="loadingTotpSetup"
                  class="sec-submit"
                  @click="handleSetupTotp"
                >
                  {{ t('profile.totpSetupBtn') }}
                </van-button>

                <template v-else>
                  <div class="totp-secret-box">
                    <div class="totp-secret-label">{{ t('profile.totpSecretLabel') }}</div>
                    <div class="totp-secret-row">
                      <span class="totp-secret-code mono-num">{{ totpSecret }}</span>
                      <button
                        type="button"
                        class="copy-secret-btn tap-press"
                        @click="copyTotpSecret"
                      >
                        {{ t('common.copy') }}
                      </button>
                    </div>
                  </div>

                  <van-form @submit="handleEnableTotp">
                    <van-field
                      v-model.trim="totpCode"
                      type="digit"
                      maxlength="6"
                      :label="t('profile.totpCodeLabel')"
                      :placeholder="t('profile.totpCodePlaceholder')"
                      class="sec-field"
                      :rules="[
                        { required: true, message: t('profile.totpCodePlaceholder') },
                        { pattern: /^\d{6}$/, message: t('profile.totpCodePattern') },
                      ]"
                    />
                    <van-button
                      round
                      block
                      type="primary"
                      native-type="submit"
                      :loading="submittingTotp"
                      :disabled="submittingTotp"
                      class="sec-submit"
                    >
                      {{ t('profile.totpEnableBtn') }}
                    </van-button>
                  </van-form>
                </template>
              </template>

              <template v-else>
                <div class="sec-tip">{{ t('profile.totpDisableTip') }}</div>
                <van-form @submit="handleDisableTotp">
                  <van-field
                    v-model.trim="totpCode"
                    type="digit"
                    maxlength="6"
                    :label="t('profile.totpCodeLabel')"
                    :placeholder="t('profile.totpCodePlaceholder')"
                    class="sec-field"
                    :rules="[
                      { required: true, message: t('profile.totpCodePlaceholder') },
                      { pattern: /^\d{6}$/, message: t('profile.totpCodePattern') },
                    ]"
                  />
                  <van-button
                    round
                    block
                    plain
                    type="danger"
                    native-type="submit"
                    :loading="submittingTotp"
                    :disabled="submittingTotp"
                    class="sec-submit"
                  >
                    {{ t('profile.totpDisableBtn') }}
                  </van-button>
                </van-form>
              </template>
            </div>
          </van-tab>
        </van-tabs>
      </div>
    </van-popup>

    <!-- 帮助中心弹窗 -->
    <van-popup
      v-model:show="showHelpPopup"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '85vh' }"
    >
      <div class="security-popup">
        <div class="security-popup__title gold-text">{{ t('profile.helpTitle') }}</div>
        <van-tabs
          v-model:active="helpCategory"
          shrink
          animated
          class="security-tabs"
          @change="onHelpCategoryChange"
        >
          <van-tab name="GUIDE" :title="t('profile.helpTabGuide')" />
          <van-tab name="ABOUT" :title="t('profile.helpTabAbout')" />
          <van-tab name="PRIVACY" :title="t('profile.helpTabPrivacy')" />
        </van-tabs>

        <div class="sec-panel help-panel">
          <div v-if="loadingHelp" class="loading-box">
            <van-loading size="22px" color="#d4af37">{{ t('profile.helpLoading') }}</van-loading>
          </div>
          <van-empty
            v-else-if="filteredHelpArticles.length === 0"
            :description="t('profile.helpEmpty')"
            image-size="56"
          />
          <div v-else class="help-article-list">
            <div v-for="art in filteredHelpArticles" :key="String(art.id)" class="help-article-card">
              <div class="help-article-title">{{ art.title }}</div>
              <div class="help-article-content">{{ art.content }}</div>
            </div>
          </div>
        </div>
      </div>
    </van-popup>

    <!-- 意见反馈弹窗 -->
    <van-popup
      v-model:show="showFeedbackPopup"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '85vh' }"
    >
      <div class="security-popup feedback-popup">
        <div class="security-popup__title gold-text">{{ t('profile.feedbackTitle') }}</div>

        <div class="sec-panel">
          <div class="sec-tip">{{ t('profile.feedbackFormTitle') }}</div>
          <van-form @submit="handleSubmitFeedback">
            <van-field
              v-model.trim="feedbackForm.title"
              :label="t('profile.feedbackSubjectLabel')"
              :placeholder="t('profile.feedbackSubjectPlaceholder')"
              maxlength="80"
              clearable
              class="sec-field"
              :rules="[{ required: true, message: t('profile.feedbackSubjectRequired') }]"
            />
            <van-field
              v-model.trim="feedbackForm.content"
              :label="t('profile.feedbackContentLabel')"
              type="textarea"
              rows="3"
              autosize
              maxlength="500"
              show-word-limit
              :placeholder="t('profile.feedbackContentPlaceholder')"
              class="sec-field"
              :rules="[{ required: true, message: t('profile.feedbackContentRequired') }]"
            />
            <van-button
              round
              block
              type="primary"
              native-type="submit"
              :loading="submittingFeedback"
              :disabled="submittingFeedback"
              class="sec-submit"
            >
              {{ t('profile.feedbackSubmitBtn') }}
            </van-button>
          </van-form>

          <div class="feedback-history-head">{{ t('profile.feedbackHistoryTitle') }}</div>

          <div v-if="loadingFeedbacks && feedbacks.length === 0" class="loading-box">
            <van-loading size="20px" color="#d4af37">{{ t('common.loading') }}</van-loading>
          </div>
          <van-empty
            v-else-if="feedbacks.length === 0"
            :description="t('profile.feedbackEmpty')"
            image-size="48"
          />
          <div v-else class="feedback-list">
            <div v-for="fb in feedbacks" :key="String(fb.id)" class="feedback-card">
              <div class="feedback-card__top">
                <span class="feedback-card__title">{{ fb.title }}</span>
                <van-tag :type="isFeedbackReplied(fb) ? 'success' : 'warning'" plain round>
                  {{ isFeedbackReplied(fb) ? t('profile.feedbackStatusReplied') : t('profile.feedbackStatusPending') }}
                </van-tag>
              </div>
              <div class="feedback-card__content">{{ fb.content }}</div>
              <div v-if="fb.replyContent || fb.reply" class="feedback-card__reply">
                <span class="reply-label">{{ t('profile.feedbackReplyPrefix') }}</span>
                <span>{{ fb.replyContent || fb.reply }}</span>
              </div>
              <div v-if="fb.createTime || fb.createdAt" class="feedback-card__time">
                {{ formatDateTime(fb.createTime || fb.createdAt) }}
              </div>
            </div>
          </div>
        </div>
      </div>
    </van-popup>

    <customer-service-popup
      v-model:show="customerServiceVisible"
      :fallback-url="serviceUrl"
    />

    <legal-doc-popup
      v-model:show="legalCenterVisible"
      doc-type="TERMS"
      allow-switch
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showConfirmDialog, showSuccessToast, showToast } from 'vant';
import { authApi } from '@/api/auth';
import { commonApi } from '@/api/common';
import { complianceApi } from '@/api/compliance';
import { financeApi } from '@/api/finance';
import { opsApi } from '@/api/ops';
import type {
  FeedbackItem,
  HelpArticleCategory,
  HelpArticleItem,
  KycStatus,
  WalletInfo,
} from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';
import { usePwaInstall } from '@/shared/pwa/usePwaInstall';
import AppSkeleton from '@/shared/ui/AppSkeleton.vue';
import LegalDocPopup from '@/shared/ui/LegalDocPopup.vue';
import WalletSummaryCard from '@/shared/ui/WalletSummaryCard.vue';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { openExternalUrl } from '@/utils/externalUrl';
import { ApiError } from '@/utils/http';
import CustomerServicePopup from '@/components/CustomerServicePopup.vue';

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const { serviceUrl, apkDownloadUrl, features, compliance, refreshPublicConfig } = usePublicConfig();
const { currentLocaleShortLabel, toggleLocale, t } = useI18n();
const { isNativeApp, isInstalled, triggerPwaInstall } = usePwaInstall();

function handleToggleLocale(): void {
  void hapticLight();
  toggleLocale();
  showToast(t('common.switchLangSuccess'));
}

const wallet = ref<WalletInfo | null>(null);
const loading = ref(false);
const initialLoading = ref(true);
const refreshing = ref(false);
const legalCenterVisible = ref(false);
const kycStatus = ref<KycStatus>('UNSUBMITTED');

const kycStatusLabel = computed(() => {
  const s = kycStatus.value;
  if (s === 'APPROVED') return t('kyc.statusApproved');
  if (s === 'PENDING') return t('kyc.statusPending');
  if (s === 'REJECTED') return t('kyc.statusRejected');
  return t('kyc.statusUnsubmitted');
});

const kycStatusTagType = computed<'success' | 'warning' | 'danger' | 'default'>(() => {
  const s = kycStatus.value;
  if (s === 'APPROVED') return 'success';
  if (s === 'PENDING') return 'warning';
  if (s === 'REJECTED') return 'danger';
  return 'default';
});

function openLegalCenter(): void {
  void hapticLight();
  legalCenterVisible.value = true;
}

const profile = computed(() => authStore.profile);
const securitySummaryText = computed(() =>
  profile.value?.totpEnabled || profile.value?.phone || profile.value?.email
    ? t('profile.securityValueBound')
    : t('profile.securityValueUnbound'),
);

type SecurityTabName = 'avatar' | 'contact' | 'password' | 'totp';
const showSecurityPopup = ref(false);
const securityTab = ref<SecurityTabName>('avatar');

const avatarPresets = ['♛', '♔', '♦', '♠', '★', '🐉'];
const avatarInput = ref('');
const savingAvatar = ref(false);
const uploadingAvatar = ref(false);
const avatarFileInputRef = ref<HTMLInputElement | null>(null);

const contactForm = reactive({
  contactType: 'PHONE' as 'PHONE' | 'EMAIL',
  contactValue: '',
  otpCode: '',
});
const savingContact = ref(false);
const sendingContactOtp = ref(false);
const contactOtpCountdown = ref(0);
let contactOtpTimer: number | null = null;

const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
});
const savingPassword = ref(false);

const totpSecret = ref('');
const totpCode = ref('');
const loadingTotpSetup = ref(false);
const submittingTotp = ref(false);
const isTotpEnabled = computed(() => Boolean(profile.value?.totpEnabled));

function isImageAvatar(val?: string | null): boolean {
  if (!val) return false;
  return /^(https?:\/\/|\/|data:image\/)/i.test(val.trim());
}

function formatAvatarGlyph(val?: string | null): string {
  const s = (val || '').trim();
  if (!s || s.startsWith('avatar-')) return '♛';
  return s;
}

function openSecurityPopup(tab: SecurityTabName = 'avatar'): void {
  void hapticLight();
  securityTab.value = tab;
  avatarInput.value = profile.value?.avatar || '♛';
  totpCode.value = '';
  showSecurityPopup.value = true;
}

async function handleSaveAvatar(): Promise<void> {
  if (savingAvatar.value) return;
  const targetAvatar = avatarInput.value.trim() || '♛';
  savingAvatar.value = true;
  try {
    await authApi.updateAvatar({ avatar: targetAvatar });
    await authStore.fetchProfile();
    showSuccessToast(t('profile.avatarSaveSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    savingAvatar.value = false;
  }
}

function triggerAvatarFilePick(): void {
  if (uploadingAvatar.value) return;
  avatarFileInputRef.value?.click();
}

async function handleAvatarFileChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement | null;
  const file = input?.files?.[0];
  if (input) input.value = '';
  if (!file) return;

  const allowedTypes = ['image/png', 'image/jpeg', 'image/webp', 'image/gif'];
  const ext = file.name.split('.').pop()?.toLowerCase() ?? '';
  const allowedExts = ['png', 'jpg', 'jpeg', 'webp', 'gif'];
  if (!allowedTypes.includes(file.type) && !allowedExts.includes(ext)) {
    showToast(t('profile.avatarUploadTypeError'));
    return;
  }
  if (file.size > 5 * 1024 * 1024) {
    showToast(t('profile.avatarUploadSizeError'));
    return;
  }

  uploadingAvatar.value = true;
  try {
    const res = await commonApi.uploadImage(file);
    if (res?.url) {
      avatarInput.value = res.url;
      showSuccessToast(t('profile.avatarUploadSuccess'));
    } else {
      showToast(t('common.operationFailed'));
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    uploadingAvatar.value = false;
  }
}

function clearContactOtpTimer(): void {
  if (contactOtpTimer !== null) {
    window.clearInterval(contactOtpTimer);
    contactOtpTimer = null;
  }
}

function startContactOtpCountdown(): void {
  clearContactOtpTimer();
  contactOtpCountdown.value = 60;
  contactOtpTimer = window.setInterval(() => {
    if (contactOtpCountdown.value <= 1) {
      contactOtpCountdown.value = 0;
      clearContactOtpTimer();
    } else {
      contactOtpCountdown.value -= 1;
    }
  }, 1000);
}

function switchContactType(type: 'PHONE' | 'EMAIL'): void {
  void hapticLight();
  contactForm.contactType = type;
  contactForm.otpCode = '';
}

async function handleSendContactOtp(): Promise<void> {
  if (sendingContactOtp.value || contactOtpCountdown.value > 0) return;
  const target = contactForm.contactValue.trim();
  if (!target) {
    showToast(
      contactForm.contactType === 'PHONE'
        ? t('profile.contactPhonePlaceholder')
        : t('profile.contactEmailPlaceholder'),
    );
    return;
  }
  void hapticLight();
  sendingContactOtp.value = true;
  try {
    await authApi.sendMemberOtp({
      scene: 'BIND_CONTACT',
      target,
      channelType: contactForm.contactType === 'EMAIL' ? 'EMAIL' : 'SMS',
    });
    showSuccessToast(t('login.otpSentSuccess'));
    startContactOtpCountdown();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    sendingContactOtp.value = false;
  }
}

async function handleBindContact(): Promise<void> {
  if (savingContact.value) return;
  savingContact.value = true;
  try {
    const otp = contactForm.otpCode.trim();
    const payload =
      contactForm.contactType === 'PHONE'
        ? { phone: contactForm.contactValue, otpCode: otp, phoneOtpCode: otp }
        : { email: contactForm.contactValue, otpCode: otp, emailOtpCode: otp };
    await authApi.bindContact(payload);
    await authStore.fetchProfile();
    contactForm.contactValue = '';
    contactForm.otpCode = '';
    showSuccessToast(t('profile.contactSaveSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    savingContact.value = false;
  }
}

function validatePwdLength(val: string): boolean {
  return val.length >= 6 && val.length <= 32;
}

function validateConfirmNewPwd(val: string): boolean {
  return val === pwdForm.newPassword;
}

async function handleChangePassword(): Promise<void> {
  if (savingPassword.value) return;
  savingPassword.value = true;
  try {
    await authApi.changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    });
    pwdForm.oldPassword = '';
    pwdForm.newPassword = '';
    pwdForm.confirmPassword = '';
    showSuccessToast(t('profile.pwdSaveSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    savingPassword.value = false;
  }
}

async function handleSetupTotp(): Promise<void> {
  if (loadingTotpSetup.value) return;
  loadingTotpSetup.value = true;
  try {
    const res = await authApi.setupTotp();
    totpSecret.value = res.secret || '';
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingTotpSetup.value = false;
  }
}

async function copyTotpSecret(): Promise<void> {
  if (!totpSecret.value) return;
  void hapticLight();
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(totpSecret.value);
    } else {
      const textarea = document.createElement('textarea');
      textarea.value = totpSecret.value;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand('copy');
      document.body.removeChild(textarea);
    }
    showSuccessToast(t('common.copySuccess'));
  } catch {
    showToast(t('common.copyFail'));
  }
}

async function handleEnableTotp(): Promise<void> {
  if (submittingTotp.value) return;
  submittingTotp.value = true;
  try {
    await authApi.enableTotp({ code: totpCode.value });
    totpCode.value = '';
    totpSecret.value = '';
    await authStore.fetchProfile();
    showSuccessToast(t('profile.totpEnableSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    submittingTotp.value = false;
  }
}

async function handleDisableTotp(): Promise<void> {
  if (submittingTotp.value) return;
  submittingTotp.value = true;
  try {
    await authApi.disableTotp({ code: totpCode.value });
    totpCode.value = '';
    await authStore.fetchProfile();
    showSuccessToast(t('profile.totpDisableSuccess'));
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    submittingTotp.value = false;
  }
}
const customerServiceVisible = ref(false);
const hasApkDownloadUrl = computed(() => {
  const url = apkDownloadUrl.value.trim();
  return Boolean(url);
});

function goPage(path: string): void {
  void hapticLight();
  void router.push(path);
}

function openCustomerServicePopup(): void {
  void hapticLight();
  customerServiceVisible.value = true;
}

async function onApkDownloadClick(): Promise<void> {
  void hapticLight();
  const target = apkDownloadUrl.value.trim();
  if (!target) {
    handleMissingApkUrl();
    return;
  }
  showToast('正在打开 Android App 下载链接...');
  await openExternalUrl(target);
}

function handleMissingApkUrl(): void {
  void hapticLight();
  showToast('暂未配置 Android App 下载地址');
}

async function loadAll(): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const [, walletData] = await Promise.all([
      authStore.fetchProfile(),
      financeApi.getWallet(),
      refreshPublicConfig(),
      complianceApi
        .getKycStatus()
        .then((res) => {
          if (epochSnapshot === authStore.sessionEpoch && res?.status) {
            kycStatus.value = res.status;
          }
        })
        .catch(() => {
          if (epochSnapshot === authStore.sessionEpoch && authStore.profile?.kycStatus) {
            kycStatus.value = authStore.profile.kycStatus;
          }
        }),
    ]);
    if (epochSnapshot !== authStore.sessionEpoch) return;
    wallet.value = walletData;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载个人中心数据失败';
    showToast(message);
  } finally {
    loading.value = false;
  }
}

async function handleLogout(): Promise<void> {
  try {
    await showConfirmDialog({
      title: t('profile.logoutConfirmTitle'),
      message: t('profile.logoutConfirmMsg'),
      confirmButtonText: t('profile.logoutConfirmOk'),
      cancelButtonText: t('common.cancel'),
    });
    authStore.logout();
    showSuccessToast(t('profile.logoutSuccess'));
    await router.replace('/login');
  } catch {
    // 用户取消
  }
}

async function onPullRefresh(): Promise<void> {
  void hapticLight();
  try {
    await loadAll();
  } finally {
    refreshing.value = false;
  }
}

/* ---------- 帮助中心 ---------- */
const showHelpPopup = ref(false);
const helpCategory = ref<HelpArticleCategory>('GUIDE');
const helpArticles = ref<HelpArticleItem[]>([]);
const loadingHelp = ref(false);

const filteredHelpArticles = computed(() =>
  helpArticles.value.filter(
    (item) => !item.category || String(item.category).toUpperCase() === helpCategory.value,
  ),
);

async function fetchHelpArticles(category?: HelpArticleCategory): Promise<void> {
  if (loadingHelp.value) return;
  loadingHelp.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const res = await opsApi.getHelpArticles(category);
    if (epoch !== authStore.sessionEpoch) return;
    helpArticles.value = Array.isArray(res) ? res : (res.list ?? res.records ?? []);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingHelp.value = false;
  }
}

function openHelpPopup(): void {
  void hapticLight();
  showHelpPopup.value = true;
  void fetchHelpArticles(helpCategory.value);
}

function onHelpCategoryChange(name: string | number): void {
  const cat = String(name) as HelpArticleCategory;
  helpCategory.value = cat;
  void fetchHelpArticles(cat);
}

/* ---------- 意见反馈 ---------- */
const showFeedbackPopup = ref(false);
const feedbacks = ref<FeedbackItem[]>([]);
const loadingFeedbacks = ref(false);
const submittingFeedback = ref(false);
const feedbackForm = reactive({
  title: '',
  content: '',
});

function isFeedbackReplied(fb: FeedbackItem): boolean {
  return fb.status === 'REPLIED' || fb.status === 1 || Boolean(fb.replyContent || fb.reply);
}

async function fetchFeedbacks(): Promise<void> {
  if (loadingFeedbacks.value) return;
  loadingFeedbacks.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const res = await opsApi.getFeedbacks();
    if (epoch !== authStore.sessionEpoch) return;
    feedbacks.value = Array.isArray(res) ? res : (res.list ?? res.records ?? []);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    loadingFeedbacks.value = false;
  }
}

function openFeedbackPopup(): void {
  void hapticLight();
  showFeedbackPopup.value = true;
  void fetchFeedbacks();
}

async function handleSubmitFeedback(): Promise<void> {
  if (submittingFeedback.value) return;
  submittingFeedback.value = true;
  try {
    await opsApi.submitFeedback({
      title: feedbackForm.title,
      content: feedbackForm.content,
    });
    showSuccessToast(t('profile.feedbackSubmitSuccess'));
    feedbackForm.title = '';
    feedbackForm.content = '';
    await fetchFeedbacks();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    submittingFeedback.value = false;
  }
}

onMounted(async () => {
  const targetTab = String(route.query.securityTab || '');
  if (
    targetTab === 'avatar' ||
    targetTab === 'contact' ||
    targetTab === 'password' ||
    targetTab === 'totp'
  ) {
    openSecurityPopup(targetTab);
  }
  try {
    await loadAll();
  } finally {
    initialLoading.value = false;
  }
});

onUnmounted(() => {
  clearContactOtpTimer();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px calc(var(--tabbar-height) + 24px);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.kingkong-card {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px 8px;
  padding: 14px 10px;
}

.kingkong-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  border: none;
  background: transparent;
  color: var(--text-primary);
  cursor: pointer;
  padding: 4px 2px;
}

.kingkong-icon {
  width: 40px;
  height: 40px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(212, 175, 55, 0.12);
  border: 1px solid rgba(212, 175, 55, 0.22);
  color: var(--gold-light);
  font-size: 20px;
}

.kingkong-icon.is-accent {
  background: rgba(46, 189, 133, 0.14);
  border-color: rgba(46, 189, 133, 0.35);
  color: #2ebd85;
}

.kingkong-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--text-primary);
  text-align: center;
}

.menu-section-title {
  margin-top: 2px;
  padding-left: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-muted);
  letter-spacing: 0.4px;
}

.profile-card {
  display: flex;
  align-items: center;
  gap: 14px;
}

.avatar-box {
  width: 52px;
  height: 52px;
  border-radius: 16px;
  background: var(--gold-gradient);
  color: #161106;
  font-size: 26px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.profile-info {
  flex: 1;
  min-width: 0;
}

.profile-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 700;
  color: var(--gold-light);
  margin-bottom: 4px;
}

.profile-account {
  font-size: 12px;
  color: var(--text-secondary);
}

.profile-time {
  margin-top: 2px;
  font-size: 11px;
  color: var(--text-muted);
}

.menu-group {
  margin: 0 !important;
  border-radius: 14px;
  overflow: hidden;
  border: 1px solid var(--border-gold);
}

.cell-link-anchor {
  display: block;
  text-decoration: none;
  color: inherit;
}

.logout-wrap {
  margin-top: 8px;
}

.avatar-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 16px;
}

.security-popup {
  padding: 18px 16px 26px;
}

.security-popup__title {
  font-size: 17px;
  font-weight: 700;
  margin-bottom: 12px;
}

.security-tabs {
  margin-top: 4px;
}

.sec-panel {
  padding: 14px 2px 4px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sec-tip {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.avatar-presets {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 8px;
}

.avatar-preset-btn {
  height: 44px;
  border-radius: 12px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--gold-light);
  font-size: 20px;
  cursor: pointer;
}

.avatar-preset-btn.is-active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.2);
}

.sec-field {
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  overflow: hidden;
}

.sec-submit {
  margin-top: 4px;
  font-weight: 700;
}

.contact-status-card {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

.contact-status-row,
.totp-status-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.totp-status-row {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  font-size: 13px;
}

.contact-type-row {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
  margin-bottom: 10px;
}

.type-pill {
  padding: 8px 0;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.type-pill.is-active {
  border-color: var(--gold-primary);
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.16);
}

.totp-secret-box {
  padding: 12px;
  border-radius: 10px;
  background: rgba(212, 175, 55, 0.08);
  border: 1px solid var(--border-gold);
}

.totp-secret-label {
  font-size: 11px;
  color: var(--text-muted);
  margin-bottom: 6px;
}

.totp-secret-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.totp-secret-code {
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
  word-break: break-all;
}

.copy-secret-btn {
  flex-shrink: 0;
  padding: 5px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.18);
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.loading-box {
  padding: 24px 0;
  display: flex;
  justify-content: center;
}

.help-panel {
  max-height: 60vh;
  overflow-y: auto;
}

.help-article-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.help-article-card {
  padding: 12px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid var(--border-subtle);
}

.help-article-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
  margin-bottom: 6px;
}

.help-article-content {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
  white-space: pre-wrap;
}

.feedback-popup {
  max-height: 80vh;
  overflow-y: auto;
}

.feedback-history-head {
  margin: 18px 0 10px;
  padding-top: 14px;
  border-top: 1px solid var(--border-subtle);
  font-size: 13px;
  font-weight: 700;
  color: var(--gold-light);
}

.feedback-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.feedback-card {
  padding: 12px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid var(--border-subtle);
}

.feedback-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.feedback-card__title {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.feedback-card__content {
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
  white-space: pre-wrap;
}

.feedback-card__reply {
  margin-top: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  background: rgba(46, 189, 133, 0.08);
  border: 1px solid rgba(46, 189, 133, 0.25);
  font-size: 12px;
  color: var(--text-primary);
  line-height: 1.5;
}

.reply-label {
  color: var(--status-success);
  font-weight: 600;
}

.feedback-card__time {
  margin-top: 6px;
  font-size: 11px;
  color: var(--text-muted);
}

.hidden-file-input {
  display: none;
}

.avatar-upload-row {
  margin-top: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.avatar-upload-preview {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  object-fit: cover;
  border: 1px solid var(--border-gold);
}
</style>
