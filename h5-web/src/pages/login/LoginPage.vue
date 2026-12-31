<template>
  <div class="login-page">
    <div class="lang-switch-bar">
      <button type="button" class="lang-pill tap-press" @click="handleToggleLocale">
        <van-icon name="exchange" />
        <span>{{ currentLocaleShortLabel }}</span>
      </button>
    </div>

    <div class="brand-header">
      <img
        v-if="brand.siteLogoUrl"
        :src="brand.siteLogoUrl"
        :alt="siteName"
        style="width:52px;height:52px;border-radius:14px;object-fit:cover;margin:0 auto 10px;display:block;box-shadow:0 4px 16px rgba(0,0,0,0.3)"
      />
      <div v-else class="brand-badge">{{ t('login.badge') }}</div>
      <h1 class="brand-title gold-text">{{ siteName }} {{ t('login.titleSuffix') }}</h1>
      <p class="brand-subtitle">{{ brand.brandTagline || t('login.subtitle') }}</p>
    </div>

    <div class="auth-card gold-card">
      <van-tabs v-model:active="activeTab" shrink animated class="auth-tabs">
        <van-tab :title="t('login.tabLogin')" name="login" />
        <van-tab :title="t('login.tabRegister')" name="register" />
      </van-tabs>

      <van-form class="auth-form" @submit="handleSubmit">
        <van-cell-group inset class="form-group">
          <van-field
            :model-value="selectedAreaCodeText"
            name="areaCode"
            is-link
            readonly
            :label="t('login.areaCodeLabel')"
            :placeholder="t('login.areaCodePlaceholder')"
            @click="showAreaCodePopup = true"
          />

          <van-field
            v-model.trim="form.account"
            name="account"
            :label="t('login.accountLabel')"
            :placeholder="accountPlaceholder"
            clearable
            autocomplete="username"
            :rules="[
              { required: true, message: t('login.accountRequired') },
              { validator: validateAccount, message: accountRuleMessage },
            ]"
          />

          <van-field
            v-if="activeTab === 'register'"
            v-model.trim="form.nickname"
            name="nickname"
            :label="t('login.nicknameLabel')"
            :placeholder="t('login.nicknamePlaceholder')"
            clearable
            maxlength="20"
          />

          <van-field
            v-if="activeTab === 'register'"
            v-model.trim="form.inviteCode"
            name="inviteCode"
            :required="features.requireInviteCode"
            :label="t('login.inviteCodeLabel')"
            :placeholder="features.requireInviteCode ? t('login.inviteCodeRequiredPlaceholder') : t('login.inviteCodePlaceholder')"
            :rules="features.requireInviteCode ? [{ required: true, message: t('login.inviteCodeRequiredMsg') }] : []"
            clearable
            maxlength="16"
          />

          <van-field
            v-model="form.password"
            :type="showPassword ? 'text' : 'password'"
            name="password"
            :label="t('login.passwordLabel')"
            :placeholder="t('login.passwordPlaceholder')"
            autocomplete="current-password"
            :right-icon="showPassword ? 'eye-o' : 'closed-eye'"
            :rules="[
              { required: true, message: t('login.passwordRequired') },
              { validator: validatePasswordLength, message: t('login.passwordLength') },
            ]"
            @click-right-icon="showPassword = !showPassword"
          />

          <van-field
            v-if="activeTab === 'register'"
            v-model="form.confirmPassword"
            :type="showPassword ? 'text' : 'password'"
            name="confirmPassword"
            :label="t('login.confirmPasswordLabel')"
            :placeholder="t('login.confirmPasswordPlaceholder')"
            autocomplete="new-password"
            :rules="[
              { required: true, message: t('login.confirmPasswordRequired') },
              { validator: validateConfirmPassword, message: t('login.confirmPasswordMismatch') },
            ]"
          />
        </van-cell-group>

        <div
          v-if="activeTab === 'register' && compliance.requireAgeTerms"
          class="age-terms-row"
        >
          <van-checkbox v-model="acceptTerms" icon-size="16px">
            <span class="age-terms-text">
              {{ t('compliance.ageTermsPrefix') }}
              <button
                type="button"
                class="age-terms-link"
                @click.stop="openLegalDoc('TERMS')"
              >
                {{ t('compliance.docTerms') }}
              </button>
              {{ t('compliance.ageTermsAnd') }}
              <button
                type="button"
                class="age-terms-link"
                @click.stop="openLegalDoc('PRIVACY')"
              >
                {{ t('compliance.docPrivacy') }}
              </button>
            </span>
          </van-checkbox>
        </div>

        <div class="submit-wrap">
          <van-button
            round
            block
            type="primary"
            native-type="submit"
            :loading="submitting"
            :disabled="submitting"
            :loading-text="t('login.verifying')"
          >
            {{ activeTab === 'login' ? t('login.loginBtn') : t('login.registerBtn') }}
          </van-button>
        </div>

        <div v-if="activeTab === 'login'" class="forgot-link-row">
          <button type="button" class="forgot-link-btn tap-press" @click="openForgotPopup">
            {{ t('login.forgotPasswordLink') }}
          </button>
        </div>
      </van-form>
    </div>

    <div class="login-footer">
      <span>{{ t('login.footerText') }}</span>
    </div>

    <van-popup
      v-model:show="showAreaCodePopup"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '60vh' }"
    >
      <div class="area-popup">
        <div class="area-popup__title gold-text">{{ t('login.areaCodeTitle') }}</div>
        <div class="area-list">
          <button
            v-for="item in areaCodes"
            :key="String(item.id)"
            type="button"
            class="area-item tap-press"
            :class="{ 'is-active': item.dialCode === form.areaCode }"
            @click="selectAreaCode(item.dialCode)"
          >
            <div class="area-item__left">
              <span class="area-dial mono-num">{{ item.dialCode }}</span>
              <span class="area-country">{{ item.countryName }}</span>
            </div>
            <van-icon v-if="item.dialCode === form.areaCode" name="success" class="area-check" />
          </button>
        </div>
      </div>
    </van-popup>

    <!-- 忘记密码弹窗 -->
    <van-popup
      v-model:show="showForgotPopup"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '80vh' }"
    >
      <div class="forgot-popup">
        <div class="area-popup__title gold-text">{{ t('login.forgotTitle') }}</div>
        <div class="forgot-desc">{{ t('login.forgotDesc') }}</div>
        <van-form @submit="handleForgotSubmit">
          <van-cell-group inset class="form-group">
            <van-field
              v-model.trim="forgotForm.account"
              name="forgotAccount"
              :label="t('login.accountLabel')"
              :placeholder="t('login.accountPlaceholder')"
              clearable
              :rules="[
                { required: true, message: t('login.accountRequired') },
                { pattern: /^[a-zA-Z0-9_]{4,20}$/, message: t('login.accountPattern') },
              ]"
            />
            <van-field
              v-model.trim="forgotForm.contactValue"
              name="forgotContact"
              :label="t('login.forgotContactLabel')"
              :placeholder="t('login.forgotContactPlaceholder')"
              clearable
              :rules="[{ required: true, message: t('login.forgotContactRequired') }]"
            />
            <van-field
              v-model.trim="forgotForm.otpCode"
              name="forgotOtpCode"
              type="digit"
              maxlength="6"
              :label="t('login.forgotOtpLabel')"
              :placeholder="t('login.forgotOtpPlaceholder')"
              clearable
              :rules="[{ required: true, message: t('login.forgotOtpRequired') }]"
            >
              <template #button>
                <van-button
                  size="small"
                  type="primary"
                  plain
                  round
                  :loading="sendingForgotOtp"
                  :disabled="sendingForgotOtp || forgotOtpCountdown > 0"
                  @click="handleSendForgotOtp"
                >
                  {{
                    forgotOtpCountdown > 0
                      ? t('login.resendOtpBtn', { seconds: forgotOtpCountdown })
                      : t('login.sendOtpBtn')
                  }}
                </van-button>
              </template>
            </van-field>
            <van-field
              v-model="forgotForm.newPassword"
              type="password"
              name="forgotNewPassword"
              :label="t('login.forgotNewPwdLabel')"
              :placeholder="t('login.forgotNewPwdPlaceholder')"
              :rules="[
                { required: true, message: t('login.passwordRequired') },
                { validator: validatePasswordLength, message: t('login.passwordLength') },
              ]"
            />
            <van-field
              v-model="forgotForm.confirmPassword"
              type="password"
              name="forgotConfirmPassword"
              :label="t('login.forgotConfirmPwdLabel')"
              :placeholder="t('login.confirmPasswordPlaceholder')"
              :rules="[
                { required: true, message: t('login.confirmPasswordRequired') },
                { validator: validateForgotConfirmPassword, message: t('login.confirmPasswordMismatch') },
              ]"
            />
          </van-cell-group>
          <div class="submit-wrap">
            <van-button
              round
              block
              type="primary"
              native-type="submit"
              :loading="submittingForgot"
              :disabled="submittingForgot"
            >
              {{ t('login.forgotSubmitBtn') }}
            </van-button>
          </div>
        </van-form>
      </div>
    </van-popup>

    <legal-doc-popup v-model:show="showLegalPopup" :doc-type="legalDocType" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { authApi } from '@/api/auth';
import { complianceApi } from '@/api/compliance';
import type { LegalDocType } from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';
import LegalDocPopup from '@/shared/ui/LegalDocPopup.vue';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const { siteName, brand, features, compliance, areaCodes, refreshPublicConfig } = usePublicConfig();
const { locale, toggleLocale, currentLocaleShortLabel, t } = useI18n();

const activeTab = ref<'login' | 'register'>('login');
const showPassword = ref(false);
const submitting = ref(false);
const showAreaCodePopup = ref(false);
const showForgotPopup = ref(false);
const acceptTerms = ref(false);
const showLegalPopup = ref(false);
const legalDocType = ref<LegalDocType>('TERMS');
const legalVersions = reactive({
  termsVersion: '',
  privacyVersion: '',
});
const submittingForgot = ref(false);
const sendingForgotOtp = ref(false);
const forgotOtpCountdown = ref(0);
let forgotOtpTimer: number | null = null;

const forgotForm = reactive({
  account: '',
  contactValue: '',
  otpCode: '',
  newPassword: '',
  confirmPassword: '',
});

const form = reactive({
  areaCode: '+86',
  account: '',
  nickname: '',
  inviteCode: typeof route.query.inviteCode === 'string' ? route.query.inviteCode.trim() : '',
  password: '',
  confirmPassword: '',
});

const selectedAreaCodeText = computed(() => {
  const matched = areaCodes.value.find((item) => item.dialCode === form.areaCode);
  if (matched) {
    return `${matched.dialCode}  ${matched.countryName}`;
  }
  return form.areaCode || '+86';
});

const accountPlaceholder = computed(() => {
  if (activeTab.value === 'register') {
    if (features.value.registerMode === 'PHONE_ONLY') return '请输入手机号（7-15位数字）';
    if (features.value.registerMode === 'EMAIL_ONLY') return '请输入邮箱地址';
    if (features.value.registerMode === 'USERNAME_ONLY') return '请输入字母开头的账号（4-20位）';
  }
  return t('login.accountPlaceholder');
});

const accountRuleMessage = computed(() => {
  if (activeTab.value === 'register') {
    if (features.value.registerMode === 'PHONE_ONLY') return '当前站点仅支持手机号注册';
    if (features.value.registerMode === 'EMAIL_ONLY') return '当前站点仅支持邮箱注册';
    if (features.value.registerMode === 'USERNAME_ONLY') return '当前站点仅支持字母开头的普通账号注册';
  }
  return t('login.accountPattern');
});

function validateAccount(value: string): boolean {
  const trimmed = (value || '').trim();
  if (activeTab.value === 'register') {
    if (features.value.registerMode === 'PHONE_ONLY') return /^\+?[0-9]{7,15}$/.test(trimmed);
    if (features.value.registerMode === 'EMAIL_ONLY') return /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(trimmed);
    if (features.value.registerMode === 'USERNAME_ONLY') return /^[a-zA-Z][a-zA-Z0-9_]{3,19}$/.test(trimmed);
  }
  return /^[a-zA-Z0-9_]{4,20}$/.test(trimmed) || /^\+?[0-9]{7,15}$/.test(trimmed) || /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(trimmed);
}

watch(
  areaCodes,
  (list) => {
    if (!list.length) return;
    const exists = list.some((item) => item.dialCode === form.areaCode);
    if (!exists) {
      const china = list.find((item) => item.dialCode === '+86');
      form.areaCode = china ? china.dialCode : list[0].dialCode;
    }
  },
  { immediate: true },
);

if (route.query.tab === 'register' || form.inviteCode) {
  activeTab.value = 'register';
}

function handleToggleLocale(): void {
  void hapticLight();
  toggleLocale();
  showToast(t('common.switchLangSuccess'));
}

function selectAreaCode(dialCode: string): void {
  void hapticLight();
  form.areaCode = dialCode;
  showAreaCodePopup.value = false;
}

function openLegalDoc(type: LegalDocType): void {
  void hapticLight();
  legalDocType.value = type;
  showLegalPopup.value = true;
}

async function loadLegalVersions(): Promise<void> {
  try {
    const docs = await complianceApi.getLegalDocs({ locale: locale.value });
    const terms = docs.find((d) => d.docType === 'TERMS');
    const privacy = docs.find((d) => d.docType === 'PRIVACY');
    legalVersions.termsVersion = terms?.version || '';
    legalVersions.privacyVersion = privacy?.version || '';
  } catch {
    // 静默降级，交由后端兜底校验
  }
}

function validatePasswordLength(val: string): boolean {
  return val.length >= 6 && val.length <= 32;
}

function validateConfirmPassword(val: string): boolean {
  return val === form.password;
}

function validateForgotConfirmPassword(val: string): boolean {
  return val === forgotForm.newPassword;
}

function clearForgotOtpTimer(): void {
  if (forgotOtpTimer !== null) {
    window.clearInterval(forgotOtpTimer);
    forgotOtpTimer = null;
  }
}

function startForgotOtpCountdown(): void {
  clearForgotOtpTimer();
  forgotOtpCountdown.value = 60;
  forgotOtpTimer = window.setInterval(() => {
    if (forgotOtpCountdown.value <= 1) {
      forgotOtpCountdown.value = 0;
      clearForgotOtpTimer();
    } else {
      forgotOtpCountdown.value -= 1;
    }
  }, 1000);
}

function openForgotPopup(): void {
  void hapticLight();
  forgotForm.account = form.account;
  forgotForm.contactValue = '';
  forgotForm.otpCode = '';
  forgotForm.newPassword = '';
  forgotForm.confirmPassword = '';
  showForgotPopup.value = true;
}

async function handleSendForgotOtp(): Promise<void> {
  if (sendingForgotOtp.value || forgotOtpCountdown.value > 0) return;
  const target = forgotForm.contactValue.trim();
  if (!target) {
    showToast(t('login.forgotContactRequired'));
    return;
  }
  void hapticLight();
  sendingForgotOtp.value = true;
  try {
    await authApi.sendAuthOtp({
      scene: 'FORGET_PWD',
      target,
      channelType: target.includes('@') ? 'EMAIL' : 'SMS',
      account: forgotForm.account.trim() || undefined,
    });
    showSuccessToast(t('login.otpSentSuccess'));
    startForgotOtpCountdown();
  } catch (error) {
    const message = error instanceof ApiError ? error.message : t('common.operationFailed');
    showToast(message);
  } finally {
    sendingForgotOtp.value = false;
  }
}

async function handleForgotSubmit(): Promise<void> {
  if (submittingForgot.value) return;
  submittingForgot.value = true;
  try {
    await authApi.forgetPassword({
      account: forgotForm.account,
      contact: forgotForm.contactValue,
      newPassword: forgotForm.newPassword,
      otpCode: forgotForm.otpCode,
    });
    showSuccessToast(t('login.forgotSuccess'));
    form.account = forgotForm.account;
    showForgotPopup.value = false;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : t('common.operationFailed');
    showToast(message);
  } finally {
    submittingForgot.value = false;
  }
}

async function handleSubmit(): Promise<void> {
  if (submitting.value) return;
  submitting.value = true;

  try {
    if (activeTab.value === 'login') {
      await authStore.login({
        account: form.account,
        password: form.password,
        areaCode: form.areaCode,
      });
      showSuccessToast(t('login.loginSuccess'));
    } else {
      if (compliance.value.requireAgeTerms && !acceptTerms.value) {
        showToast(t('compliance.acceptTermsRequired'));
        return;
      }
      await authStore.register({
        account: form.account,
        password: form.password,
        nickname: form.nickname || undefined,
        inviteCode: form.inviteCode || undefined,
        areaCode: form.areaCode,
        acceptTerms: compliance.value.requireAgeTerms ? acceptTerms.value : undefined,
        termsVersion: legalVersions.termsVersion || undefined,
        privacyVersion: legalVersions.privacyVersion || undefined,
        locale: locale.value,
      });
      showSuccessToast(t('login.registerSuccess'));
    }

    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/home';
    await router.replace(redirect.startsWith('/') && !redirect.startsWith('//') && !redirect.includes('\\') ? redirect : '/home');
  } catch (error) {
    const message = error instanceof ApiError ? error.message : t('common.operationFailed');
    showToast(message);
  } finally {
    submitting.value = false;
  }
}

onMounted(() => {
  void refreshPublicConfig().then(() => {
    if (compliance.value.requireAgeTerms) {
      void loadLegalVersions();
    }
  });
});

onUnmounted(() => {
  clearForgotOtpTimer();
});
</script>

<style scoped>
.login-page {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 28px 18px 36px;
}

.brand-header {
  text-align: center;
  margin-bottom: 24px;
}

.brand-badge {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.1);
  color: var(--gold-light);
  font-size: 10px;
  letter-spacing: 1.5px;
  margin-bottom: 10px;
}

.brand-title {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: 1px;
}

.brand-subtitle {
  margin: 6px 0 0;
  font-size: 12px;
  color: var(--text-secondary);
}

.auth-card {
  padding: 16px 12px 20px;
}

.auth-tabs {
  margin-bottom: 16px;
}

.form-group {
  margin: 0 !important;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
}

.submit-wrap {
  margin-top: 20px;
  padding: 0 4px;
}

.login-footer {
  margin-top: 24px;
  text-align: center;
  font-size: 12px;
  color: var(--text-muted);
}

.lang-switch-bar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 12px;
}

.lang-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.1);
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

.area-popup {
  padding: 18px 16px 24px;
}

.area-popup__title {
  font-size: 16px;
  font-weight: 700;
  margin-bottom: 14px;
}

.area-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.area-item {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: rgba(255, 255, 255, 0.03);
  color: var(--text-primary);
  text-align: left;
  cursor: pointer;
}

.area-item.is-active {
  border-color: var(--border-gold);
  background: rgba(212, 175, 55, 0.12);
}

.area-item__left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.area-dial {
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
  min-width: 44px;
}

.area-country {
  font-size: 14px;
}

.area-check {
  color: var(--gold-light);
  font-size: 16px;
}

.forgot-link-row {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
  padding: 0 4px;
}

.forgot-link-btn {
  background: transparent;
  border: none;
  color: var(--gold-light);
  font-size: 12px;
  cursor: pointer;
}

.forgot-popup {
  padding: 18px 16px 26px;
}

.forgot-desc {
  margin-bottom: 12px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.age-terms-row {
  margin-top: 14px;
  padding: 0 4px;
}

.age-terms-text {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.age-terms-link {
  border: none;
  background: transparent;
  padding: 0;
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  text-decoration: underline;
  cursor: pointer;
}
</style>
