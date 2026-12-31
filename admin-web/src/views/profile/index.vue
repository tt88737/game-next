<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { CopyDocument, Key, Lock, Refresh, User } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules, type InputInstance } from 'element-plus'
import {
  changeAdminPassword,
  enableMyAdminTotp,
  fetchAdminProfile,
  setupMyAdminTotp,
  updateAdminProfile,
  updateMyAdminTotpStatus
} from '@/api/auth'
import QrCodeSvg from '@/components/QrCodeSvg.vue'
import { useAuthStore } from '@/stores/auth'
import type { AdminProfileRecord } from '@/types/api'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const authStore = useAuthStore()

const loading = ref(false)
const profile = ref<AdminProfileRecord | null>(null)
const totpCardRef = ref<HTMLElement | null>(null)
const totpHighlighted = ref(false)

// 基本资料表单
const profileFormRef = ref<FormInstance>()
const profileSaving = ref(false)
const profileForm = reactive({
  nickname: ''
})
const profileRules: FormRules = {
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    { min: 1, max: 32, message: '昵称长度不能超过 32 个字符', trigger: 'blur' }
  ]
}

// 修改密码表单
const pwdFormRef = ref<FormInstance>()
const pwdSaving = ref(false)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
const pwdRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '新密码长度需在 6 到 32 位之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

// Google 二步验证状态与绑定弹窗
const totpStatusLoading = ref(false)
const totpDialogVisible = ref(false)
const totpSetupLoading = ref(false)
const totpEnableSubmitting = ref(false)
const totpCodeInputRef = ref<InputInstance>()
const totpBindState = reactive({
  secret: '',
  otpauthUrl: '',
  code: ''
})

const isTotpBound = computed(() => Boolean(profile.value?.totpBound))
const isTotpEnabled = computed(() => Boolean(profile.value?.totpEnabled))
const show2faWarningBanner = computed(() => Boolean(profile.value?.highRiskRoleWithout2fa))
const is2faForceRequired = computed(() => Boolean(profile.value?.require2faHighRisk))
const twoFaWarningTitle = computed(() => {
  const statusText = isTotpBound.value
    ? '您已绑定 Google 2FA 但尚未启用'
    : '您当前账号尚未绑定 Google 2FA'
  if (is2faForceRequired.value) {
    return `高危安全强制要求：${statusText}，系统已开启强制 2FA，请立即完成设置`
  }
  return `安全加固提醒：${statusText}，您拥有高危管理角色，强烈建议立即开启二步验证`
})
const displayRoles = computed(() => {
  const roles = profile.value?.roles
  if (Array.isArray(roles) && roles.length > 0) {
    return roles
  }
  return authStore.userInfo?.roles || []
})

async function loadProfile(): Promise<void> {
  loading.value = true
  try {
    const data = await fetchAdminProfile()
    profile.value = data
    profileForm.nickname = data.nickname || ''
    if (data.nickname) {
      authStore.syncNickname(data.nickname)
    }
  } finally {
    loading.value = false
  }
}

async function handleSaveProfile(): Promise<void> {
  const valid = await profileFormRef.value?.validate().catch(() => false)
  if (!valid) return

  const nextNickname = profileForm.nickname.trim()
  profileSaving.value = true
  try {
    await updateAdminProfile({ nickname: nextNickname })
    authStore.syncNickname(nextNickname)
    if (profile.value) {
      profile.value.nickname = nextNickname
    }
    ElMessage.success('基本资料已更新')
  } finally {
    profileSaving.value = false
  }
}

async function handleChangePassword(): Promise<void> {
  const valid = await pwdFormRef.value?.validate().catch(() => false)
  if (!valid) return

  pwdSaving.value = true
  try {
    await changeAdminPassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码修改成功')
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirmPassword = ''
    pwdFormRef.value?.clearValidate()
  } finally {
    pwdSaving.value = false
  }
}

async function handleToggleTotpStatus(nextVal: string | number | boolean): Promise<void> {
  if (!isTotpBound.value) {
    ElMessage.warning('请先绑定 Google 二步验证后再切换开关')
    return
  }
  const enabled = Boolean(nextVal)
  totpStatusLoading.value = true
  try {
    await updateMyAdminTotpStatus(enabled)
    if (profile.value) {
      profile.value.totpEnabled = enabled
    }
    ElMessage.success(`已${enabled ? '启用' : '停用'} Google 二步验证`)
  } catch {
    if (profile.value) {
      profile.value.totpEnabled = !enabled
    }
  } finally {
    totpStatusLoading.value = false
  }
}

async function openBindTotpDialog(): Promise<void> {
  totpBindState.secret = ''
  totpBindState.otpauthUrl = ''
  totpBindState.code = ''
  totpDialogVisible.value = true
  totpSetupLoading.value = true
  try {
    const res = await setupMyAdminTotp()
    totpBindState.secret = res.secret || res.totpSecret || ''
    totpBindState.otpauthUrl = res.otpauthUrl || ''
    await nextTick()
    totpCodeInputRef.value?.focus()
  } catch {
    totpDialogVisible.value = false
  } finally {
    totpSetupLoading.value = false
  }
}

async function copyTotpSecret(): Promise<void> {
  const secret = totpBindState.secret.trim()
  if (!secret) return
  try {
    await navigator.clipboard.writeText(secret)
    ElMessage.success('Base32 密钥已复制到剪贴板')
  } catch {
    ElMessage.info(`请手动复制密钥：${secret}`)
  }
}

async function handleEnableMyTotp(): Promise<void> {
  const code = totpBindState.code.trim()
  if (!/^\d{6}$/.test(code)) {
    ElMessage.warning('请输入 6 位数字动态验证码')
    return
  }
  totpEnableSubmitting.value = true
  try {
    await enableMyAdminTotp(code)
    ElMessage.success('Google 二步验证已绑定并启用')
    totpDialogVisible.value = false
    await loadProfile()
  } finally {
    totpEnableSubmitting.value = false
  }
}

async function scrollToTotpAnchor(): Promise<void> {
  if (route.hash !== '#totp') {
    return
  }
  await nextTick()
  const el = document.getElementById('totp') || totpCardRef.value
  if (el) {
    el.scrollIntoView({ behavior: 'smooth', block: 'center' })
    totpHighlighted.value = true
  }
}

watch(
  () => route.hash,
  () => {
    void scrollToTotpAnchor()
  }
)

onMounted(async () => {
  await loadProfile()
  await scrollToTotpAnchor()
})
</script>

<template>
  <div v-loading="loading" class="profile-page space-y-5">
    <el-alert
      v-if="show2faWarningBanner"
      :type="is2faForceRequired ? 'error' : 'warning'"
      show-icon
      :closable="false"
      :title="twoFaWarningTitle"
      :description="
        isTotpBound
          ? '请在下方「Google 二步验证（2FA）」卡片打开「启用状态」开关即可生效。'
          : '请点击下方「绑定 2FA」按钮，使用 Google Authenticator 扫码并完成验证。'
      "
    />

    <!-- 顶部账号概览 -->
    <el-card shadow="never" class="profile-card">
      <template #header>
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2 font-semibold text-slate-800 dark:text-slate-100">
            <el-icon class="text-amber-500"><User /></el-icon>
            <span>账号概览</span>
          </div>
          <el-button :icon="Refresh" size="small" @click="loadProfile">刷新</el-button>
        </div>
      </template>

      <el-descriptions :column="3" border>
        <el-descriptions-item label="登录账号">
          <span class="font-medium text-slate-800 dark:text-slate-100">
            {{ profile?.username || authStore.userInfo?.username || '-' }}
          </span>
        </el-descriptions-item>
        <el-descriptions-item label="当前昵称">
          <span>{{ profile?.nickname || authStore.displayName }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="创建时间">
          <span>{{ formatDateTime(profile?.createTime) }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="所属角色" :span="3">
          <div v-if="displayRoles.length > 0" class="flex flex-wrap gap-1.5">
            <el-tag v-for="role in displayRoles" :key="role" type="warning" effect="plain" size="small">
              {{ role }}
            </el-tag>
          </div>
          <span v-else class="text-slate-400">暂无角色</span>
        </el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-row :gutter="20">
      <!-- 基本资料 -->
      <el-col :xs="24" :lg="12" class="mb-5 lg:mb-0">
        <el-card shadow="never" class="profile-card h-full">
          <template #header>
            <div class="flex items-center gap-2 font-semibold text-slate-800 dark:text-slate-100">
              <el-icon class="text-amber-500"><User /></el-icon>
              <span>基本资料</span>
            </div>
          </template>

          <el-form
            ref="profileFormRef"
            :model="profileForm"
            :rules="profileRules"
            label-width="96px"
            @submit.prevent="handleSaveProfile"
          >
            <el-form-item label="登录账号">
              <el-input :model-value="profile?.username || ''" disabled />
            </el-form-item>
            <el-form-item label="显示昵称" prop="nickname">
              <el-input
                v-model="profileForm.nickname"
                maxlength="32"
                show-word-limit
                placeholder="请输入显示昵称"
                clearable
              />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="profileSaving" @click="handleSaveProfile">
                保存昵称
              </el-button>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>

      <!-- 修改密码 -->
      <el-col :xs="24" :lg="12">
        <el-card shadow="never" class="profile-card h-full">
          <template #header>
            <div class="flex items-center gap-2 font-semibold text-slate-800 dark:text-slate-100">
              <el-icon class="text-amber-500"><Lock /></el-icon>
              <span>修改密码</span>
            </div>
          </template>

          <el-form
            ref="pwdFormRef"
            :model="pwdForm"
            :rules="pwdRules"
            label-width="96px"
            @submit.prevent="handleChangePassword"
          >
            <el-form-item label="原密码" prop="oldPassword">
              <el-input
                v-model="pwdForm.oldPassword"
                type="password"
                show-password
                placeholder="请输入当前登录密码"
              />
            </el-form-item>
            <el-form-item label="新密码" prop="newPassword">
              <el-input
                v-model="pwdForm.newPassword"
                type="password"
                show-password
                placeholder="请输入 6~32 位新密码"
              />
            </el-form-item>
            <el-form-item label="确认新密码" prop="confirmPassword">
              <el-input
                v-model="pwdForm.confirmPassword"
                type="password"
                show-password
                placeholder="请再次输入新密码"
              />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="pwdSaving" @click="handleChangePassword">
                确认修改密码
              </el-button>
            </el-form-item>
          </el-form>
        </el-card>
      </el-col>
    </el-row>

    <!-- Google 二步验证 -->
    <div id="totp" ref="totpCardRef" :class="{ 'totp-anchor-highlight': totpHighlighted }">
      <el-card shadow="never" class="profile-card">
      <template #header>
        <div class="flex items-center gap-2 font-semibold text-slate-800 dark:text-slate-100">
          <el-icon class="text-amber-500"><Key /></el-icon>
          <span>Google 二步验证（2FA）</span>
        </div>
      </template>

      <div class="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div class="space-y-2">
          <div class="flex flex-wrap items-center gap-2">
            <span class="text-sm text-slate-600 dark:text-slate-300">绑定状态：</span>
            <el-tag :type="isTotpBound ? 'success' : 'info'" size="small">
              {{ isTotpBound ? '已绑定' : '未绑定' }}
            </el-tag>
            <span class="ml-2 text-sm text-slate-600 dark:text-slate-300">当前开关：</span>
            <el-tag :type="isTotpEnabled ? 'success' : 'warning'" size="small">
              {{ isTotpEnabled ? '已启用' : '未启用' }}
            </el-tag>
          </div>
          <p class="text-xs text-slate-500 dark:text-slate-400">
            绑定 Google Authenticator 后，开启二步验证可在登录后台时提供动态验证码保护。
          </p>
        </div>

        <div class="flex flex-wrap items-center gap-4">
          <div class="flex items-center gap-2">
            <span class="text-sm text-slate-600 dark:text-slate-300">启用状态</span>
            <el-switch
              :model-value="isTotpEnabled"
              :loading="totpStatusLoading"
              :disabled="!isTotpBound"
              @change="handleToggleTotpStatus"
            />
          </div>

          <el-button type="primary" :icon="Key" @click="openBindTotpDialog">
            {{ isTotpBound ? '重新绑定 2FA' : '绑定 2FA' }}
          </el-button>
        </div>
      </div>
      </el-card>
    </div>

    <!-- 绑定 Google 二步验证弹窗 -->
    <el-dialog
      v-model="totpDialogVisible"
      title="绑定 Google 二步验证"
      width="440px"
      destroy-on-close
    >
      <div v-loading="totpSetupLoading" class="totp-bind-body">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="请使用 Google Authenticator 扫描下方二维码，或手动输入 Base32 密钥，然后填写 6 位动态验证码完成绑定。"
          style="margin-bottom: 16px"
        />
        <div class="totp-qr-box">
          <QrCodeSvg :value="totpBindState.otpauthUrl" :size="180" />
        </div>
        <div class="totp-secret-row">
          <span class="totp-secret-label">Base32 密钥：</span>
          <el-tag type="warning" effect="plain" class="totp-secret-code">
            {{ totpBindState.secret || '-' }}
          </el-tag>
          <el-button
            type="primary"
            link
            :icon="CopyDocument"
            :disabled="!totpBindState.secret"
            @click="copyTotpSecret"
          >
            一键复制
          </el-button>
        </div>
        <el-form label-width="100px" style="margin-top: 16px" @submit.prevent="handleEnableMyTotp">
          <el-form-item label="6 位动态码" required>
            <el-input
              ref="totpCodeInputRef"
              v-model="totpBindState.code"
              maxlength="6"
              placeholder="请输入 6 位数字验证码"
              clearable
              @input="totpBindState.code = totpBindState.code.replace(/\D/g, '')"
              @keyup.enter="handleEnableMyTotp"
            />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="totpDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="totpEnableSubmitting"
          :disabled="totpSetupLoading || !totpBindState.secret"
          @click="handleEnableMyTotp"
        >
          验证并启用
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.totp-bind-body {
  min-height: 220px;
}

.totp-qr-box {
  display: flex;
  justify-content: center;
  margin-bottom: 14px;
}

.totp-secret-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  flex-wrap: wrap;
}

.totp-secret-label {
  font-size: 13px;
  color: #475569;
}

.totp-secret-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  letter-spacing: 0.5px;
}

.totp-anchor-highlight {
  border-radius: 8px;
  box-shadow: 0 0 0 2px #f59e0b, 0 0 20px rgba(245, 158, 11, 0.25);
  transition: box-shadow 0.3s ease;
}
</style>
