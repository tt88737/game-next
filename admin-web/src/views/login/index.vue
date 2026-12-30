<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CopyDocument, Key, Lock, User } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules, type InputInstance } from 'element-plus'
import QrCodeSvg from '@/components/QrCodeSvg.vue'
import { useAuthStore } from '@/stores/auth'
import { useSiteBrandStore } from '@/stores/siteBrand'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const siteBrandStore = useSiteBrandStore()

onMounted(() => {
  void siteBrandStore.loadPublicBrand()
})

const formRef = ref<FormInstance>()
const totpInputRef = ref<InputInstance>()
const bindCodeInputRef = ref<InputInstance>()
const loading = ref(false)
const needTotpCode = ref(false)

const form = reactive({
  username: '',
  password: '',
  totpCode: ''
})

// 强制绑定 2FA 弹窗状态
const bindDialogVisible = ref(false)
const bindSubmitting = ref(false)
const bindDialog = reactive({
  bindToken: '',
  totpSecret: '',
  otpauthUrl: '',
  totpCode: ''
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入管理员账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入登录密码', trigger: 'blur' }],
  totpCode: [
    {
      validator: (_rule, value: string, callback) => {
        if (!needTotpCode.value) {
          callback()
          return
        }
        const trimmed = (value || '').trim()
        if (!/^\d{6}$/.test(trimmed)) {
          callback(new Error('请输入 6 位 Google 动态验证码'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

async function completeLoginSuccess(): Promise<void> {
  await authStore.loadMenus()
  ElMessage.success('登录成功')
  const redirect = (route.query.redirect as string) || '/dashboard'
  await router.replace(redirect)
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    const res = await authStore.login({
      username: form.username.trim(),
      password: form.password,
      totpCode: needTotpCode.value ? form.totpCode.trim() : undefined
    })

    if (res.needTotpBind) {
      bindDialog.bindToken = res.bindToken || ''
      bindDialog.totpSecret = res.totpSecret || ''
      bindDialog.otpauthUrl = res.otpauthUrl || ''
      bindDialog.totpCode = ''
      bindDialogVisible.value = true
      await nextTick()
      bindCodeInputRef.value?.focus()
      return
    }

    if (res.needTotpCode) {
      needTotpCode.value = true
      form.totpCode = ''
      ElMessage.info('请输入 Google Authenticator 中的 6 位动态验证码')
      await nextTick()
      totpInputRef.value?.focus()
      return
    }

    await completeLoginSuccess()
  } finally {
    loading.value = false
  }
}

async function copyBindSecret(): Promise<void> {
  const secret = bindDialog.totpSecret.trim()
  if (!secret) return
  try {
    await navigator.clipboard.writeText(secret)
    ElMessage.success('密钥已复制到剪贴板')
  } catch {
    ElMessage.info(`请手动复制密钥：${secret}`)
  }
}

async function handleBindAndLogin(): Promise<void> {
  const code = bindDialog.totpCode.trim()
  if (!/^\d{6}$/.test(code)) {
    ElMessage.warning('请输入 6 位数字动态验证码')
    return
  }
  if (!bindDialog.bindToken) {
    ElMessage.error('绑定会话已失效，请重新登录获取')
    bindDialogVisible.value = false
    return
  }
  bindSubmitting.value = true
  try {
    await authStore.bindAndLogin(
      {
        bindToken: bindDialog.bindToken,
        totpCode: code
      },
      form.username.trim()
    )
    bindDialogVisible.value = false
    await completeLoginSuccess()
  } finally {
    bindSubmitting.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-header">
        <img
          v-if="siteBrandStore.siteLogoUrl"
          :src="siteBrandStore.siteLogoUrl"
          alt="logo"
          class="mx-auto mb-3 h-12 w-12 rounded-xl object-cover shadow"
        />
        <div v-else class="login-logo">{{ siteBrandStore.badgeText }}</div>
        <h1 class="login-title">{{ siteBrandStore.siteName }} 运营管理后台</h1>
        <p class="login-subtitle">{{ siteBrandStore.brandTagline }}</p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        size="large"
        @keyup.enter="handleSubmit"
      >
        <el-form-item prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入管理员账号"
            :prefix-icon="User"
            autocomplete="username"
          />
        </el-form-item>

        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="请输入登录密码"
            :prefix-icon="Lock"
            autocomplete="current-password"
          />
        </el-form-item>

        <el-form-item v-if="needTotpCode" prop="totpCode">
          <el-input
            ref="totpInputRef"
            v-model="form.totpCode"
            maxlength="6"
            placeholder="请输入 Google 6 位动态验证码"
            :prefix-icon="Key"
            autocomplete="one-time-code"
            clearable
            @input="form.totpCode = form.totpCode.replace(/\D/g, '')"
          />
        </el-form-item>

        <el-form-item>
          <el-button
            type="primary"
            class="login-btn"
            :loading="loading"
            @click="handleSubmit"
          >
            {{ needTotpCode ? '验证并登录' : '登 录' }}
          </el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 强制绑定 Google 2FA 弹窗 -->
    <el-dialog
      v-model="bindDialogVisible"
      title="后台已开启谷歌二步登录，请先完成绑定"
      width="440px"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="请使用 Google Authenticator 扫描下方二维码（或复制密钥手动添加），并输入 6 位动态验证码完成绑定登录。"
        style="margin-bottom: 16px"
      />
      <div class="bind-qr-box">
        <QrCodeSvg :value="bindDialog.otpauthUrl" :size="180" />
      </div>
      <div class="bind-secret-row">
        <span class="bind-secret-label">Base32 密钥：</span>
        <el-tag type="warning" effect="plain" class="bind-secret-code">
          {{ bindDialog.totpSecret || '-' }}
        </el-tag>
        <el-button
          type="primary"
          link
          :icon="CopyDocument"
          :disabled="!bindDialog.totpSecret"
          @click="copyBindSecret"
        >
          复制密钥
        </el-button>
      </div>
      <el-form label-width="100px" style="margin-top: 16px" @submit.prevent="handleBindAndLogin">
        <el-form-item label="6 位动态码" required>
          <el-input
            ref="bindCodeInputRef"
            v-model="bindDialog.totpCode"
            maxlength="6"
            placeholder="请输入 6 位数字验证码"
            clearable
            @input="bindDialog.totpCode = bindDialog.totpCode.replace(/\D/g, '')"
            @keyup.enter="handleBindAndLogin"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="bindSubmitting" @click="handleBindAndLogin">
          验证并完成登录
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: radial-gradient(circle at top, #1e293b 0%, #0f172a 65%);
  padding: 20px;
}

.login-card {
  width: 100%;
  max-width: 400px;
  background-color: #ffffff;
  border-radius: 12px;
  padding: 36px 32px 24px;
  box-shadow: 0 20px 40px rgba(0, 0, 0, 0.35);
}

.login-header {
  text-align: center;
  margin-bottom: 28px;
}

.login-logo {
  width: 48px;
  height: 48px;
  margin: 0 auto 12px;
  border-radius: 12px;
  background: linear-gradient(135deg, #f59e0b, #d97706);
  color: #0f172a;
  font-weight: 800;
  font-size: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.login-title {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 700;
  color: #0f172a;
}

.login-subtitle {
  margin: 0;
  font-size: 13px;
  color: #64748b;
}

.login-btn {
  width: 100%;
  font-weight: 600;
}

.bind-qr-box {
  display: flex;
  justify-content: center;
  margin-bottom: 14px;
}

.bind-secret-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  flex-wrap: wrap;
}

.bind-secret-label {
  font-size: 13px;
  color: #475569;
}

.bind-secret-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  letter-spacing: 0.5px;
}
</style>
