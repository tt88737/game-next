<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Check,
  CircleCheckFilled,
  Refresh,
  Setting,
  Upload,
  WarningFilled
} from '@element-plus/icons-vue'
import { ElMessage, type UploadRequestOptions } from 'element-plus'
import {
  getSiteConfig,
  getSiteSetupChecklist,
  saveSiteConfig,
  uploadAdminImage,
  type CurrencyPosition,
  type RegisterMode,
  type SiteConfigBundle,
  type SiteHomeSectionConfig,
  type SiteSetupChecklist,
  type StorageProviderType,
  type ThemePreset,
  type WithdrawTypeCode
} from '@/api/siteConfig'
import { fetchComplianceConfig, saveComplianceConfig } from '@/api/system'
import { useAuthStore } from '@/stores/auth'
import { useSiteBrandStore } from '@/stores/siteBrand'
import type { ComplianceConfig } from '@/types/api'
import { formatDateTimeInSiteTz, getTimezoneBadge } from '@/utils/datetime'

const router = useRouter()
const authStore = useAuthStore()
const siteBrandStore = useSiteBrandStore()

const loading = ref(false)
const saving = ref(false)
const activeTab = ref('brand')
const checklistExpanded = ref(true)
const checklist = ref<SiteSetupChecklist | null>(null)
const uploadingField = ref<string | null>(null)

const rechargeChipsText = ref('100,500,1000,5000,10000')
const betChipsText = ref('1,10,100,1000')

const canEdit = computed(() => authStore.hasPermission('system:site-config:edit'))
const canEditCompliance = computed(
  () =>
    authStore.hasPermission('system:config:edit') ||
    authStore.hasPermission('system:site-config:edit')
)

const complianceLoading = ref(false)
const complianceSaving = ref(false)
const complianceForm = reactive<ComplianceConfig>({
  adminRequire2faHighRisk: false,
  requireAgeTerms: false,
  enableCookieBanner: true,
  enableResponsibleGaming: true,
  requireKycForWithdraw: false
})

const form = reactive<SiteConfigBundle>({
  brand: {
    siteName: 'Game Next',
    brandTagline: '尊享娱乐平台',
    siteLogoUrl: '',
    siteFaviconUrl: '/icons/icon-192.png',
    copyright: '© 2026 Game Next. All Rights Reserved.',
    pwaAppName: 'Game Next',
    pwaShortName: 'GameNext',
    pwaThemeColor: '#08090c',
    pwaBgColor: '#08090c',
    pwaIcon192Url: '/icons/icon-192.png',
    pwaIcon512Url: '/icons/icon-512.png'
  },
  currency: {
    code: 'CNY',
    symbol: '¥',
    decimals: 2,
    position: 'PREFIX',
    quickRechargeAmounts: [100, 500, 1000, 5000, 10000],
    quickBetAmounts: [1, 10, 100, 1000],
    usdtExchangeRate: 7.25,
    usdtRateUpdatedAt: ''
  },
  theme: {
    preset: 'black-gold',
    tokens: {
      primaryColor: '',
      accentColor: '',
      cardRadius: 14
    }
  },
  features: {
    enableLottery: true,
    enableThirdGames: true,
    enableSafe: true,
    enableMall: true,
    enableChampionship: true,
    enableAgentApply: true,
    enablePwaBanner: true,
    enableLiveChat: true,
    registerMode: 'ALL',
    requireInviteCode: false,
    enabledWithdrawTypes: ['BANK_CARD', 'UPI', 'PIX', 'USDT_TRC20']
  },
  serviceUrl: 'https://t.me/gamenext_support',
  apkDownloadUrl: '/download/game-next.apk',
  minWithdrawAmount: 100,
  withdrawFeeRate: 0,
  safeDailyRate: 0.001,
  checkinMinRecharge: 100,
  lotteryFeeRate: 0.02
})

interface ThemePresetMeta {
  code: ThemePreset
  name: string
  desc: string
  isLight: boolean
  bg: string
  card: string
  primary: string
  accent: string
  text: string
  muted: string
}

const THEME_PRESETS: ThemePresetMeta[] = [
  {
    code: 'black-gold',
    name: '黑金奢华',
    desc: '经典暗黑黑金 · 适合亚洲/综合站',
    isLight: false,
    bg: '#0d0f14',
    card: '#151821',
    primary: '#d4af37',
    accent: '#f4dc8f',
    text: '#f6efe0',
    muted: '#a89f8c'
  },
  {
    code: 'emerald-light',
    name: '翡翠清爽浅色',
    desc: '亮白清新翡翠绿 · 适合印度/大众市场',
    isLight: true,
    bg: '#f4f7f5',
    card: '#ffffff',
    primary: '#059669',
    accent: '#10b981',
    text: '#111827',
    muted: '#6b7280'
  },
  {
    code: 'royal-blue',
    name: '皇家深蓝',
    desc: '午夜电光蓝 · 适合巴西/欧美体育风',
    isLight: false,
    bg: '#070d1f',
    card: '#111c36',
    primary: '#3b82f6',
    accent: '#38bdf8',
    text: '#f1f5f9',
    muted: '#94a3b8'
  },
  {
    code: 'crimson-vip',
    name: '红金庆典',
    desc: '酒红鎏金大气 · 适合越南/东南亚庆典站',
    isLight: false,
    bg: '#14070a',
    card: '#220e14',
    primary: '#e11d48',
    accent: '#f59e0b',
    text: '#fff1f2',
    muted: '#fda4af'
  }
]

interface CurrencyPreset {
  code: string
  label: string
  symbol: string
  decimals: number
  position: CurrencyPosition
  recharge: string
  bet: string
}

const CURRENCY_PRESETS: CurrencyPreset[] = [
  { code: 'CNY', label: '人民币 CNY', symbol: '¥', decimals: 2, position: 'PREFIX', recharge: '100,500,1000,5000,10000', bet: '1,10,100,1000' },
  { code: 'INR', label: '印度卢比 INR', symbol: '₹', decimals: 2, position: 'PREFIX', recharge: '100,500,1000,3000,10000', bet: '10,50,100,500,1000' },
  { code: 'BRL', label: '巴西雷亚尔 BRL', symbol: 'R$', decimals: 2, position: 'PREFIX', recharge: '20,50,100,500,1000', bet: '1,5,10,50,100' },
  { code: 'VND', label: '越南盾 VND', symbol: '₫', decimals: 0, position: 'SUFFIX', recharge: '50000,100000,500000,1000000,5000000', bet: '10000,50000,100000,500000' },
  { code: 'THB', label: '泰铢 THB', symbol: '฿', decimals: 2, position: 'PREFIX', recharge: '100,300,500,1000,5000', bet: '10,50,100,500' },
  { code: 'PHP', label: '菲律宾比索 PHP', symbol: '₱', decimals: 2, position: 'PREFIX', recharge: '100,300,500,1000,5000', bet: '10,50,100,500' },
  { code: 'USD', label: '美元 USD', symbol: '$', decimals: 2, position: 'PREFIX', recharge: '10,50,100,500,1000', bet: '1,5,10,50,100' },
  { code: 'USDT', label: 'USDT', symbol: 'USDT ', decimals: 2, position: 'PREFIX', recharge: '10,50,100,500,1000', bet: '1,5,10,50,100' }
]

const WITHDRAW_OPTIONS: { code: WithdrawTypeCode; label: string }[] = [
  { code: 'BANK_CARD', label: '银行卡转账' },
  { code: 'UPI', label: 'UPI (印度)' },
  { code: 'PIX', label: 'PIX (巴西)' },
  { code: 'GCASH', label: 'GCash (菲律宾)' },
  { code: 'PAYMAYA', label: 'PayMaya (菲律宾)' },
  { code: 'USDT_TRC20', label: 'USDT (TRC20)' }
]

const REGISTER_MODE_OPTIONS: { code: RegisterMode; label: string }[] = [
  { code: 'ALL', label: '不限（账号/手机/邮箱均可）' },
  { code: 'PHONE_ONLY', label: '仅允许手机号注册' },
  { code: 'EMAIL_ONLY', label: '仅允许邮箱注册' },
  { code: 'USERNAME_ONLY', label: '仅普通账号注册' }
]

const activePresetMeta = computed<ThemePresetMeta>(() => {
  return THEME_PRESETS.find((p) => p.code === form.theme.preset) || THEME_PRESETS[0]
})

const previewPrimary = computed(
  () => form.theme.tokens.primaryColor?.trim() || activePresetMeta.value.primary
)
const previewAccent = computed(
  () => form.theme.tokens.accentColor?.trim() || activePresetMeta.value.accent
)
const previewRadius = computed(() => `${form.theme.tokens.cardRadius ?? 14}px`)

function formatPreviewMoney(val: number): string {
  const decimals = Math.max(0, Math.min(2, Number(form.currency.decimals ?? 2)))
  const numStr = val.toLocaleString('en-US', {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals
  })
  return form.currency.position === 'SUFFIX'
    ? `${numStr} ${form.currency.symbol}`
    : `${form.currency.symbol}${numStr}`
}

function parseAmountChips(text: string): number[] {
  return text
    .split(',')
    .map((s) => Number(s.trim()))
    .filter((n) => Number.isFinite(n) && n > 0)
    .slice(0, 10)
}

const DEFAULT_HOME_LAYOUT: SiteHomeSectionConfig[] = [
  { key: 'banner', title: '轮播图', visible: true, sortOrder: 1 },
  { key: 'notice', title: '跑马灯公告', visible: true, sortOrder: 2 },
  { key: 'jackpot', title: '实时累计奖池', visible: true, sortOrder: 3 },
  { key: 'wallet', title: '资产余额卡', visible: true, sortOrder: 4 },
  { key: 'quickGrid', title: '首充特惠与快捷入口', visible: true, sortOrder: 5 },
  { key: 'lottery', title: '自研极速彩票', visible: true, sortOrder: 6 },
  { key: 'thirdGames', title: '三方热门游戏', visible: true, sortOrder: 7 },
  { key: 'partners', title: '合作品牌徽标', visible: true, sortOrder: 8 }
]

const LANG_OPTIONS = [
  { code: 'zh-CN', label: '简体中文 (zh-CN)' },
  { code: 'en-US', label: 'English (en-US)' },
  { code: 'pt-BR', label: 'Português (pt-BR)' },
  { code: 'vi-VN', label: 'Tiếng Việt (vi-VN)' },
  { code: 'hi-IN', label: 'हिन्दी (hi-IN)' }
]

const ALLOWED_LANG_CODES = new Set(LANG_OPTIONS.map((item) => item.code))

const TIMEZONE_OPTIONS = [
  { value: 'Asia/Shanghai', label: 'UTC+8 北京/新加坡 (Asia/Shanghai)' },
  { value: 'Asia/Kolkata', label: 'UTC+5:30 印度新德里 (Asia/Kolkata)' },
  { value: 'Asia/Ho_Chi_Minh', label: 'UTC+7 越南/泰国 (Asia/Ho_Chi_Minh)' },
  { value: 'Asia/Manila', label: 'UTC+8 菲律宾马尼拉 (Asia/Manila)' },
  { value: 'America/Sao_Paulo', label: 'UTC-3 巴西圣保罗 (America/Sao_Paulo)' },
  { value: 'UTC', label: 'UTC 标准时间' }
]

const localeForm = reactive({
  defaultLang: 'zh-CN',
  enabledLangs: ['zh-CN', 'en-US'] as string[],
  timezone: 'Asia/Shanghai',
  h5BaseUrl: ''
})

const storageForm = reactive({
  provider: 'LOCAL' as StorageProviderType,
  s3Endpoint: '',
  s3Bucket: '',
  s3Region: 'auto',
  s3AccessKey: '',
  s3SecretKey: '',
  s3SecretKeyMasked: '',
  hasSecretKey: false,
  cdnBaseUrl: ''
})

const homeLayoutList = ref<SiteHomeSectionConfig[]>(DEFAULT_HOME_LAYOUT.map((i) => ({ ...i })))

function moveSection(index: number, delta: number): void {
  const target = index + delta
  if (target < 0 || target >= homeLayoutList.value.length) return
  const arr = [...homeLayoutList.value]
  const [moved] = arr.splice(index, 1)
  arr.splice(target, 0, moved)
  arr.forEach((item, idx) => {
    item.sortOrder = idx + 1
  })
  homeLayoutList.value = arr
}

function resetHomeLayout(): void {
  homeLayoutList.value = DEFAULT_HOME_LAYOUT.map((i) => ({ ...i }))
  ElMessage.info('已恢复默认 8 楼层顺序（记得点击保存）')
}

function applyBundle(data: SiteConfigBundle): void {
  Object.assign(form.brand, data.brand)
  Object.assign(form.currency, data.currency)
  form.currency.usdtExchangeRate =
    data.currency.usdtExchangeRate !== undefined && data.currency.usdtExchangeRate !== null
      ? Number(data.currency.usdtExchangeRate)
      : 7.25
  form.currency.usdtRateUpdatedAt = data.currency.usdtRateUpdatedAt || ''
  form.theme.preset = data.theme.preset || 'black-gold'
  form.theme.tokens = {
    primaryColor: data.theme.tokens?.primaryColor || '',
    accentColor: data.theme.tokens?.accentColor || '',
    cardRadius: data.theme.tokens?.cardRadius ?? 14
  }
  Object.assign(form.features, data.features)
  if (data.locale) {
    localeForm.defaultLang = ALLOWED_LANG_CODES.has(data.locale.defaultLang)
      ? data.locale.defaultLang
      : 'zh-CN'
    const filteredLangs = Array.isArray(data.locale.enabledLangs)
      ? data.locale.enabledLangs.filter((code) => ALLOWED_LANG_CODES.has(code))
      : []
    localeForm.enabledLangs = filteredLangs.length > 0 ? filteredLangs : ['zh-CN', 'en-US']
    localeForm.timezone = data.locale.timezone || 'Asia/Shanghai'
    localeForm.h5BaseUrl = data.locale.h5BaseUrl || ''
  }
  if (data.storage) {
    storageForm.provider = (data.storage.provider === 'S3' ? 'S3' : 'LOCAL')
    storageForm.s3Endpoint = data.storage.s3Endpoint || ''
    storageForm.s3Bucket = data.storage.s3Bucket || ''
    storageForm.s3Region = data.storage.s3Region || 'auto'
    storageForm.s3AccessKey = data.storage.s3AccessKey || ''
    storageForm.s3SecretKey = ''
    storageForm.s3SecretKeyMasked = data.storage.s3SecretKeyMasked || ''
    storageForm.hasSecretKey = Boolean(data.storage.hasSecretKey)
    storageForm.cdnBaseUrl = data.storage.cdnBaseUrl || ''
  }
  if (Array.isArray(data.homeLayout) && data.homeLayout.length > 0) {
    homeLayoutList.value = data.homeLayout
      .map((item, idx) => ({ ...item, sortOrder: item.sortOrder ?? idx + 1 }))
      .sort((a, b) => a.sortOrder - b.sortOrder)
  } else {
    homeLayoutList.value = DEFAULT_HOME_LAYOUT.map((i) => ({ ...i }))
  }
  form.serviceUrl = data.serviceUrl || ''
  form.apkDownloadUrl = data.apkDownloadUrl || ''
  form.minWithdrawAmount = Number(data.minWithdrawAmount ?? 100)
  form.withdrawFeeRate = Number(data.withdrawFeeRate ?? 0)
  form.safeDailyRate = Number(data.safeDailyRate ?? 0.001)
  form.checkinMinRecharge = Number(data.checkinMinRecharge ?? 100)
  form.lotteryFeeRate = Number(data.lotteryFeeRate ?? 0.02)
  rechargeChipsText.value = (data.currency.quickRechargeAmounts || [100, 500, 1000]).join(',')
  betChipsText.value = (data.currency.quickBetAmounts || [1, 10, 100]).join(',')
  siteBrandStore.applyFromBundle(data)
}

function applyCurrencyPreset(preset: CurrencyPreset): void {
  form.currency.code = preset.code
  form.currency.symbol = preset.symbol
  form.currency.decimals = preset.decimals
  form.currency.position = preset.position
  rechargeChipsText.value = preset.recharge
  betChipsText.value = preset.bet
  ElMessage.success(`已切换币种预设：${preset.label}（记得点击保存）`)
}

function resetThemeTokens(): void {
  form.theme.tokens.primaryColor = ''
  form.theme.tokens.accentColor = ''
  form.theme.tokens.cardRadius = 14
}

async function handleImageUpload(
  options: UploadRequestOptions,
  targetKey: 'siteLogoUrl' | 'siteFaviconUrl' | 'pwaIcon192Url' | 'pwaIcon512Url'
): Promise<void> {
  uploadingField.value = targetKey
  try {
    const res = await uploadAdminImage(options.file as File)
    form.brand[targetKey] = res.url
    ElMessage.success('上传成功，请点击底部“保存全部配置”生效')
  } finally {
    uploadingField.value = null
  }
}

async function loadCompliance(): Promise<void> {
  complianceLoading.value = true
  try {
    const cfg = await fetchComplianceConfig()
    if (cfg) {
      complianceForm.adminRequire2faHighRisk = Boolean(cfg.adminRequire2faHighRisk)
      complianceForm.requireAgeTerms = Boolean(cfg.requireAgeTerms)
      complianceForm.enableCookieBanner = Boolean(cfg.enableCookieBanner)
      complianceForm.enableResponsibleGaming = Boolean(cfg.enableResponsibleGaming)
      complianceForm.requireKycForWithdraw = Boolean(cfg.requireKycForWithdraw)
    }
  } catch {
    // 静默忽略，避免阻塞主配置中心
  } finally {
    complianceLoading.value = false
  }
}

async function handleSaveCompliance(): Promise<void> {
  complianceSaving.value = true
  try {
    const payload: ComplianceConfig = {
      adminRequire2faHighRisk: Boolean(complianceForm.adminRequire2faHighRisk),
      requireAgeTerms: Boolean(complianceForm.requireAgeTerms),
      enableCookieBanner: Boolean(complianceForm.enableCookieBanner),
      enableResponsibleGaming: Boolean(complianceForm.enableResponsibleGaming),
      requireKycForWithdraw: Boolean(complianceForm.requireKycForWithdraw)
    }
    const saved = await saveComplianceConfig(payload)
    if (saved) {
      complianceForm.adminRequire2faHighRisk = Boolean(saved.adminRequire2faHighRisk)
      complianceForm.requireAgeTerms = Boolean(saved.requireAgeTerms)
      complianceForm.enableCookieBanner = Boolean(saved.enableCookieBanner)
      complianceForm.enableResponsibleGaming = Boolean(saved.enableResponsibleGaming)
      complianceForm.requireKycForWithdraw = Boolean(saved.requireKycForWithdraw)
    }
    ElMessage.success('安全与合规开关已保存生效')
  } finally {
    complianceSaving.value = false
  }
}

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    const [cfg, cl] = await Promise.all([
      getSiteConfig(),
      getSiteSetupChecklist(),
      loadCompliance()
    ])
    applyBundle(cfg)
    checklist.value = cl
  } finally {
    loading.value = false
  }
}

async function handleSave(): Promise<void> {
  const rechargeAmounts = parseAmountChips(rechargeChipsText.value)
  const betAmounts = parseAmountChips(betChipsText.value)
  if (rechargeAmounts.length === 0 || betAmounts.length === 0) {
    ElMessage.warning('快捷筹码至少需要填写 1 个大于 0 的数字（英文逗号分隔）')
    activeTab.value = 'currency'
    return
  }
  if (!form.features.enabledWithdrawTypes.length) {
    ElMessage.warning('请至少保留 1 种提现方式')
    activeTab.value = 'features'
    return
  }

  const rate = Number(form.currency.usdtExchangeRate)
  if (form.currency.usdtExchangeRate !== undefined && (!Number.isFinite(rate) || rate < 0.0001 || rate > 1000000)) {
    ElMessage.warning('USDT 参考汇率须在 0.0001 ~ 1000000 之间')
    activeTab.value = 'currency'
    return
  }

  const normalizedLangs = localeForm.enabledLangs.filter((code) => ALLOWED_LANG_CODES.has(code))
  if (!normalizedLangs.length) {
    ElMessage.warning('请至少启用 1 种语言')
    activeTab.value = 'locale-storage'
    return
  }
  localeForm.enabledLangs = normalizedLangs
  if (!localeForm.enabledLangs.includes(localeForm.defaultLang)) {
    localeForm.defaultLang = localeForm.enabledLangs[0]
  }

  const payload: SiteConfigBundle = {
    brand: { ...form.brand },
    currency: {
      ...form.currency,
      usdtExchangeRate: Number.isFinite(rate) && rate > 0 ? rate : undefined,
      quickRechargeAmounts: rechargeAmounts,
      quickBetAmounts: betAmounts
    },
    theme: {
      preset: form.theme.preset,
      tokens: {
        primaryColor: form.theme.tokens.primaryColor?.trim() || null,
        accentColor: form.theme.tokens.accentColor?.trim() || null,
        cardRadius: form.theme.tokens.cardRadius ?? 14
      }
    },
    features: {
      ...form.features,
      enabledWithdrawTypes: [...form.features.enabledWithdrawTypes]
    },
    locale: {
      defaultLang: localeForm.defaultLang,
      enabledLangs: [...localeForm.enabledLangs],
      timezone: localeForm.timezone,
      h5BaseUrl: localeForm.h5BaseUrl.trim()
    },
    storage: {
      provider: storageForm.provider,
      s3Endpoint: storageForm.s3Endpoint.trim(),
      s3Bucket: storageForm.s3Bucket.trim(),
      s3Region: storageForm.s3Region.trim() || 'auto',
      s3AccessKey: storageForm.s3AccessKey.trim(),
      s3SecretKey: storageForm.s3SecretKey.trim() || undefined,
      cdnBaseUrl: storageForm.cdnBaseUrl.trim()
    },
    homeLayout: homeLayoutList.value.map((item, idx) => ({
      key: item.key,
      title: item.title,
      visible: item.visible,
      sortOrder: idx + 1
    })),
    serviceUrl: form.serviceUrl,
    apkDownloadUrl: form.apkDownloadUrl,
    minWithdrawAmount: form.minWithdrawAmount,
    withdrawFeeRate: form.withdrawFeeRate,
    safeDailyRate: form.safeDailyRate,
    checkinMinRecharge: form.checkinMinRecharge,
    lotteryFeeRate: form.lotteryFeeRate
  }

  saving.value = true
  try {
    const saved = await saveSiteConfig(payload)
    applyBundle(saved)
    checklist.value = await getSiteSetupChecklist()
    ElMessage.success('站点白标配置已保存，C 端与管理端将立即生效')
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void loadAll()
})
</script>

<template>
  <div v-loading="loading" class="site-config-page space-y-4 pb-20">
    <!-- 顶部新站开站自检进度清单 -->
    <div v-if="checklist" class="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <div class="flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-3">
          <div class="flex h-10 w-10 items-center justify-center rounded-lg bg-amber-50 text-amber-600">
            <el-icon :size="20"><Setting /></el-icon>
          </div>
          <div>
            <div class="text-[15px] font-semibold text-slate-800">
              新站开站自检清单（已完成 {{ checklist.completedCount }}/{{ checklist.totalCount }} 项）
            </div>
            <div class="text-xs text-slate-500">
              一客一库白标交付检查：配置好以下事项后即可面向客户正式开站
            </div>
          </div>
        </div>
        <div class="flex items-center gap-3">
          <div class="w-44">
            <el-progress
              :percentage="checklist.progressPercent"
              :stroke-width="10"
              :color="checklist.progressPercent >= 100 ? '#10b981' : '#f59e0b'"
            />
          </div>
          <el-button link type="primary" @click="checklistExpanded = !checklistExpanded">
            {{ checklistExpanded ? '收起清单' : '展开清单' }}
          </el-button>
        </div>
      </div>

      <div v-show="checklistExpanded" class="mt-4 grid grid-cols-1 gap-2.5 md:grid-cols-2 lg:grid-cols-3">
        <div
          v-for="item in checklist.items"
          :key="item.code"
          class="flex items-start justify-between gap-2 rounded-lg border px-3 py-2.5 transition-colors"
          :class="
            item.completed
              ? 'border-emerald-200 bg-emerald-50/50'
              : 'border-amber-200 bg-amber-50/50'
          "
        >
          <div class="flex items-start gap-2 min-w-0">
            <el-icon
              class="mt-0.5 shrink-0"
              :class="item.completed ? 'text-emerald-600' : 'text-amber-500'"
            >
              <CircleCheckFilled v-if="item.completed" />
              <WarningFilled v-else />
            </el-icon>
            <div class="min-w-0">
              <div class="truncate text-sm font-medium text-slate-800">{{ item.title }}</div>
              <div class="mt-0.5 text-xs text-slate-500">{{ item.hint }}</div>
            </div>
          </div>
          <el-button
            v-if="item.route !== '/system/site-config'"
            link
            type="primary"
            size="small"
            @click="router.push(item.route)"
          >
            去配置
          </el-button>
        </div>
      </div>
    </div>

    <!-- 主体：左配置表单 + 右 H5 实时手机预览 -->
    <div class="grid grid-cols-1 gap-4 xl:grid-cols-[1fr_360px]">
      <div class="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
        <el-tabs v-model="activeTab">
          <!-- Tab 1: 品牌与 PWA -->
          <el-tab-pane label="品牌与 PWA 视觉" name="brand">
            <el-form label-width="140px" class="max-w-2xl pt-2">
              <el-form-item label="站点品牌名称" required>
                <el-input v-model="form.brand.siteName" maxlength="64" placeholder="如：RoyalWin India" />
              </el-form-item>
              <el-form-item label="品牌副标题/标语">
                <el-input v-model="form.brand.brandTagline" maxlength="120" placeholder="如：安全合规 · 极速出款" />
              </el-form-item>
              <el-form-item label="站点主 Logo">
                <div class="flex w-full items-center gap-2">
                  <el-input v-model="form.brand.siteLogoUrl" placeholder="输入 URL 或点击右侧上传（留空用默认徽标）" />
                  <el-upload
                    :show-file-list="false"
                    :disabled="!canEdit"
                    accept="image/png,image/jpeg,image/webp,image/gif"
                    :http-request="(opt) => handleImageUpload(opt, 'siteLogoUrl')"
                  >
                    <el-button :icon="Upload" :disabled="!canEdit" :loading="uploadingField === 'siteLogoUrl'">上传</el-button>
                  </el-upload>
                </div>
              </el-form-item>
              <el-form-item label="Favicon 图标">
                <div class="flex w-full items-center gap-2">
                  <el-input v-model="form.brand.siteFaviconUrl" placeholder="/icons/icon-192.png（支持 png/ico）" />
                  <el-upload
                    :show-file-list="false"
                    :disabled="!canEdit"
                    accept="image/png,image/x-icon,.ico"
                    :http-request="(opt) => handleImageUpload(opt, 'siteFaviconUrl')"
                  >
                    <el-button :icon="Upload" :disabled="!canEdit" :loading="uploadingField === 'siteFaviconUrl'">上传</el-button>
                  </el-upload>
                </div>
              </el-form-item>
              <el-form-item label="页脚版权声明">
                <el-input v-model="form.brand.copyright" maxlength="200" />
              </el-form-item>

              <el-divider content-position="left">PWA 桌面安装与 Manifest</el-divider>

              <el-form-item label="PWA 应用全称">
                <el-input v-model="form.brand.pwaAppName" maxlength="64" placeholder="桌面安装弹窗显示名称" />
              </el-form-item>
              <el-form-item label="PWA 图标短名称">
                <el-input v-model="form.brand.pwaShortName" maxlength="24" placeholder="桌面图标下方文字" />
              </el-form-item>
              <div class="grid grid-cols-1 gap-4 md:grid-cols-2">
                <el-form-item label="PWA 主题色">
                  <div class="flex items-center gap-2">
                    <el-color-picker v-model="form.brand.pwaThemeColor" />
                    <el-input v-model="form.brand.pwaThemeColor" style="width: 120px" />
                  </div>
                </el-form-item>
                <el-form-item label="PWA 启动背景色">
                  <div class="flex items-center gap-2">
                    <el-color-picker v-model="form.brand.pwaBgColor" />
                    <el-input v-model="form.brand.pwaBgColor" style="width: 120px" />
                  </div>
                </el-form-item>
              </div>
              <el-form-item label="PWA 192px 图标">
                <div class="flex w-full items-center gap-2">
                  <el-input v-model="form.brand.pwaIcon192Url" />
                  <el-upload
                    :show-file-list="false"
                    :disabled="!canEdit"
                    accept="image/png"
                    :http-request="(opt) => handleImageUpload(opt, 'pwaIcon192Url')"
                  >
                    <el-button :icon="Upload" :disabled="!canEdit" :loading="uploadingField === 'pwaIcon192Url'">上传</el-button>
                  </el-upload>
                </div>
              </el-form-item>
              <el-form-item label="PWA 512px 图标">
                <div class="flex w-full items-center gap-2">
                  <el-input v-model="form.brand.pwaIcon512Url" />
                  <el-upload
                    :show-file-list="false"
                    :disabled="!canEdit"
                    accept="image/png"
                    :http-request="(opt) => handleImageUpload(opt, 'pwaIcon512Url')"
                  >
                    <el-button :icon="Upload" :disabled="!canEdit" :loading="uploadingField === 'pwaIcon512Url'">上传</el-button>
                  </el-upload>
                </div>
              </el-form-item>

              <el-divider content-position="left">基础服务链接</el-divider>

              <el-form-item label="默认客服链接">
                <el-input v-model="form.serviceUrl" placeholder="https://t.me/..." />
              </el-form-item>
              <el-form-item label="APK 下载地址">
                <el-input v-model="form.apkDownloadUrl" placeholder="/download/game-next.apk" />
              </el-form-item>
            </el-form>
          </el-tab-pane>

          <!-- Tab 2: C 端皮肤与主题 -->
          <el-tab-pane label="C 端皮肤与主题" name="theme">
            <div class="pt-2 space-y-5">
              <div>
                <div class="mb-3 text-sm font-medium text-slate-700">选择预设视觉皮肤（保存后 C 端实时切换）</div>
                <div class="grid grid-cols-1 gap-3 md:grid-cols-2">
                  <button
                    v-for="preset in THEME_PRESETS"
                    :key="preset.code"
                    type="button"
                    class="relative rounded-xl border-2 p-3 text-left transition-all"
                    :class="
                      form.theme.preset === preset.code
                        ? 'border-amber-500 shadow-md ring-2 ring-amber-200'
                        : 'border-slate-200 hover:border-slate-300'
                    "
                    @click="form.theme.preset = preset.code"
                  >
                    <div class="flex items-center justify-between">
                      <div class="font-semibold text-slate-800">{{ preset.name }}</div>
                      <el-tag :type="preset.isLight ? 'info' : 'warning'" size="small">
                        {{ preset.isLight ? '浅色' : '深色' }}
                      </el-tag>
                    </div>
                    <div class="mt-1 text-xs text-slate-500">{{ preset.desc }}</div>
                    <div
                      class="mt-3 flex h-12 items-center gap-2 rounded-lg border border-black/10 px-3"
                      :style="{ background: preset.bg }"
                    >
                      <span class="h-6 w-6 rounded-full" :style="{ background: preset.primary }" />
                      <span class="h-6 w-6 rounded-full" :style="{ background: preset.accent }" />
                      <div class="ml-1 flex-1 rounded px-2 py-1 text-[11px] font-medium" :style="{ background: preset.card, color: preset.text }">
                        {{ form.brand.siteName || 'Game Next' }}
                      </div>
                    </div>
                  </button>
                </div>
              </div>

              <el-divider content-position="left">高级自定义 Token（留空则使用所选预设默认色）</el-divider>

              <el-form label-width="140px" class="max-w-xl">
                <el-form-item label="覆盖主品牌色">
                  <div class="flex items-center gap-2">
                    <el-color-picker v-model="form.theme.tokens.primaryColor" />
                    <el-input
                      v-model="form.theme.tokens.primaryColor"
                      placeholder="留空用预设，如 #d4af37"
                      style="width: 180px"
                    />
                  </div>
                </el-form-item>
                <el-form-item label="覆盖高亮强调色">
                  <div class="flex items-center gap-2">
                    <el-color-picker v-model="form.theme.tokens.accentColor" />
                    <el-input
                      v-model="form.theme.tokens.accentColor"
                      placeholder="留空用预设，如 #f4dc8f"
                      style="width: 180px"
                    />
                  </div>
                </el-form-item>
                <el-form-item label="卡片圆角 (px)">
                  <el-slider v-model="form.theme.tokens.cardRadius" :min="0" :max="28" show-input />
                </el-form-item>
                <el-form-item>
                  <el-button size="small" @click="resetThemeTokens">清除自定义覆盖，恢复预设配色</el-button>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>

          <!-- Tab 3: 全球币种与筹码 -->
          <el-tab-pane label="全球币种与筹码" name="currency">
            <div class="pt-2 space-y-4">
              <div>
                <div class="mb-2 text-sm font-medium text-slate-700">常用市场一键预设</div>
                <div class="flex flex-wrap gap-2">
                  <el-button
                    v-for="preset in CURRENCY_PRESETS"
                    :key="preset.code"
                    size="small"
                    :type="form.currency.code === preset.code ? 'primary' : 'default'"
                    @click="applyCurrencyPreset(preset)"
                  >
                    {{ preset.symbol }} {{ preset.label }}
                  </el-button>
                </div>
              </div>

              <el-form label-width="140px" class="max-w-2xl pt-2">
                <div class="grid grid-cols-1 gap-2 md:grid-cols-2">
                  <el-form-item label="币种代码 (ISO)">
                    <el-input v-model="form.currency.code" maxlength="10" placeholder="如 INR" />
                  </el-form-item>
                  <el-form-item label="货币显示符号">
                    <el-input v-model="form.currency.symbol" maxlength="8" placeholder="如 ₹" />
                  </el-form-item>
                </div>
                <div class="grid grid-cols-1 gap-2 md:grid-cols-2">
                  <el-form-item label="小数位数">
                    <el-radio-group v-model="form.currency.decimals">
                      <el-radio-button :value="0">0 位 (整数)</el-radio-button>
                      <el-radio-button :value="1">1 位</el-radio-button>
                      <el-radio-button :value="2">2 位小数</el-radio-button>
                    </el-radio-group>
                  </el-form-item>
                  <el-form-item label="符号位置">
                    <el-radio-group v-model="form.currency.position">
                      <el-radio-button value="PREFIX">前缀 (₹100)</el-radio-button>
                      <el-radio-button value="SUFFIX">后缀 (100 ₫)</el-radio-button>
                    </el-radio-group>
                  </el-form-item>
                </div>
                <el-form-item label="充值快捷筹码">
                  <el-input
                    v-model="rechargeChipsText"
                    placeholder="英文逗号分隔，如 100,500,1000,5000"
                  />
                </el-form-item>
                <el-form-item label="投注快捷筹码">
                  <el-input
                    v-model="betChipsText"
                    placeholder="英文逗号分隔，如 1,10,100,1000"
                  />
                </el-form-item>
                <el-divider content-position="left">USDT 动态参考汇率</el-divider>
                <div class="grid grid-cols-1 gap-2 md:grid-cols-2">
                  <el-form-item label="USDT 兑换本位币参考汇率" label-width="175px">
                    <div class="flex flex-col gap-1">
                      <el-input-number
                        v-model="form.currency.usdtExchangeRate"
                        :min="0.0001"
                        :max="1000000"
                        :precision="6"
                        :step="0.01"
                        controls-position="right"
                        style="width: 210px"
                      />
                      <span class="text-xs text-slate-500">
                        1 USDT ≈ {{ form.currency.usdtExchangeRate ?? '-' }} {{ form.currency.code }}
                      </span>
                    </div>
                  </el-form-item>
                  <el-form-item label="最后更新时间">
                    <div class="flex flex-wrap items-center gap-2 text-sm text-slate-600">
                      <span>
                        {{
                          form.currency.usdtRateUpdatedAt
                            ? formatDateTimeInSiteTz(form.currency.usdtRateUpdatedAt, localeForm.timezone)
                            : '尚未记录'
                        }}
                      </span>
                      <el-tag size="small" type="info" effect="plain">
                        {{ getTimezoneBadge(localeForm.timezone) }}
                      </el-tag>
                    </div>
                  </el-form-item>
                </div>
                <el-alert
                  type="info"
                  :closable="false"
                  show-icon
                  :title="`实时格式预览：余额 ${formatPreviewMoney(12888.5)} ｜ 单注 ${formatPreviewMoney(100)}`"
                />
              </el-form>
            </div>
          </el-tab-pane>

          <!-- Tab 4: 功能开关矩阵 -->
          <el-tab-pane label="功能开关矩阵" name="features">
            <div class="pt-2 space-y-5">
              <div>
                <div class="mb-3 text-sm font-medium text-slate-700">
                  C 端业务模块开关（关闭后 C 端隐藏入口且后端 API 返回 403 拦截）
                </div>
                <div class="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">自研极速彩票</div>
                      <div class="text-xs text-slate-400">WinGo / K3 / 5D / TRX 彩种与投注</div>
                    </div>
                    <el-switch v-model="form.features.enableLottery" />
                  </div>
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">三方游戏场馆</div>
                      <div class="text-xs text-slate-400">电子 / 真人 / 捕鱼 / 体育大厅</div>
                    </div>
                    <el-switch v-model="form.features.enableThirdGames" />
                  </div>
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">利息保险箱</div>
                      <div class="text-xs text-slate-400">余额存入计息与转出功能</div>
                    </div>
                    <el-switch v-model="form.features.enableSafe" />
                  </div>
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">积分商城与夺宝</div>
                      <div class="text-xs text-slate-400">实物兑换与幸运夺宝</div>
                    </div>
                    <el-switch v-model="form.features.enableMall" />
                  </div>
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">锦标赛活动</div>
                      <div class="text-xs text-slate-400">排行竞赛与奖金池</div>
                    </div>
                    <el-switch v-model="form.features.enableChampionship" />
                  </div>
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">代理推广中心</div>
                      <div class="text-xs text-slate-400">邀请返佣与合伙人入口</div>
                    </div>
                    <el-switch v-model="form.features.enableAgentApply" />
                  </div>
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">PWA 桌面安装横幅</div>
                      <div class="text-xs text-slate-400">首页与个人中心安装引导</div>
                    </div>
                    <el-switch v-model="form.features.enablePwaBanner" />
                  </div>
                  <div class="flex items-center justify-between rounded-lg border border-slate-200 px-3.5 py-2.5">
                    <div>
                      <div class="text-sm font-medium text-slate-800">在线客服入口</div>
                      <div class="text-xs text-slate-400">首页与我的页客服按钮</div>
                    </div>
                    <el-switch v-model="form.features.enableLiveChat" />
                  </div>
                </div>
              </div>

              <el-divider content-position="left">注册与提现策略</el-divider>

              <el-form label-width="140px" class="max-w-2xl">
                <el-form-item label="允许注册模式">
                  <el-select v-model="form.features.registerMode" class="w-full">
                    <el-option
                      v-for="opt in REGISTER_MODE_OPTIONS"
                      :key="opt.code"
                      :label="opt.label"
                      :value="opt.code"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="强制邀请码注册">
                  <el-switch
                    v-model="form.features.requireInviteCode"
                    active-text="必须填写邀请码"
                    inactive-text="选填"
                  />
                </el-form-item>
                <el-form-item label="启用提现方式">
                  <el-checkbox-group v-model="form.features.enabledWithdrawTypes">
                    <el-checkbox
                      v-for="wt in WITHDRAW_OPTIONS"
                      :key="wt.code"
                      :value="wt.code"
                    >
                      {{ wt.label }}
                    </el-checkbox>
                  </el-checkbox-group>
                </el-form-item>
              </el-form>
            </div>
          </el-tab-pane>

          <!-- Tab 5: 地区、语言与云存储 -->
          <el-tab-pane label="地区语言与云存储" name="locale-storage">
            <div class="pt-2 space-y-4">
              <el-form label-width="150px" class="max-w-2xl">
                <el-divider content-position="left">出海多语言与地区时区</el-divider>
                <el-form-item label="启用语种">
                  <el-checkbox-group v-model="localeForm.enabledLangs">
                    <el-checkbox v-for="l in LANG_OPTIONS" :key="l.code" :value="l.code">
                      {{ l.label }}
                    </el-checkbox>
                  </el-checkbox-group>
                </el-form-item>
                <el-form-item label="默认语言">
                  <el-select v-model="localeForm.defaultLang" style="width: 260px">
                    <el-option
                      v-for="code in localeForm.enabledLangs"
                      :key="code"
                      :label="LANG_OPTIONS.find((l) => l.code === code)?.label || code"
                      :value="code"
                    />
                  </el-select>
                </el-form-item>
                <el-form-item label="站点展示时区">
                  <div class="flex flex-wrap items-center gap-2">
                    <el-select v-model="localeForm.timezone" filterable style="width: 320px">
                      <el-option v-for="tz in TIMEZONE_OPTIONS" :key="tz.value" :label="tz.label" :value="tz.value" />
                    </el-select>
                    <el-tag size="small" type="primary" effect="plain">
                      {{ getTimezoneBadge(localeForm.timezone) }}
                    </el-tag>
                  </div>
                </el-form-item>
                <el-form-item label="H5 预览基准域名">
                  <el-input
                    v-model="localeForm.h5BaseUrl"
                    placeholder="如 https://h5.example.com（留空使用本地开发地址）"
                  />
                </el-form-item>

                <el-divider content-position="left">对象存储 SPI（支持本地 / S3 / R2 / OSS）</el-divider>
                <el-form-item label="存储模式">
                  <el-radio-group v-model="storageForm.provider">
                    <el-radio-button value="LOCAL">本地磁盘 (/uploads)</el-radio-button>
                    <el-radio-button value="S3">S3 兼容云存储 (R2/S3/OSS)</el-radio-button>
                  </el-radio-group>
                </el-form-item>

                <template v-if="storageForm.provider === 'S3'">
                  <el-form-item label="S3 端点 (Endpoint)">
                    <el-input
                      v-model="storageForm.s3Endpoint"
                      placeholder="https://<account>.r2.cloudflarestorage.com"
                    />
                  </el-form-item>
                  <div class="grid grid-cols-1 gap-2 md:grid-cols-2">
                    <el-form-item label="存储桶 (Bucket)">
                      <el-input v-model="storageForm.s3Bucket" placeholder="media-prod" />
                    </el-form-item>
                    <el-form-item label="区域 (Region)">
                      <el-input v-model="storageForm.s3Region" placeholder="auto" />
                    </el-form-item>
                  </div>
                  <el-form-item label="Access Key ID">
                    <el-input v-model="storageForm.s3AccessKey" placeholder="请输入 Access Key" />
                  </el-form-item>
                  <el-form-item label="Secret Access Key">
                    <el-input
                      v-model="storageForm.s3SecretKey"
                      type="password"
                      show-password
                      :placeholder="storageForm.hasSecretKey ? `已保存（${storageForm.s3SecretKeyMasked}），留空保留原密钥` : '请输入 Secret Key'"
                    />
                  </el-form-item>
                  <el-form-item label="CDN 对外加速域名">
                    <el-input v-model="storageForm.cdnBaseUrl" placeholder="https://cdn.example.com（选填）" />
                  </el-form-item>
                </template>
              </el-form>
            </div>
          </el-tab-pane>

          <!-- Tab 6: 首页积木楼层编排 -->
          <el-tab-pane label="首页楼层编排" name="layout">
            <div class="pt-2 space-y-3">
              <div class="flex items-center justify-between">
                <div class="text-sm text-slate-600">
                  自由控制 C 端首页 8 个楼层的显隐与展示顺序（右侧手机预览实时联动）
                </div>
                <el-button size="small" @click="resetHomeLayout">恢复默认顺序</el-button>
              </div>
              <div class="space-y-2">
                <div
                  v-for="(sec, idx) in homeLayoutList"
                  :key="sec.key"
                  class="flex items-center justify-between rounded-lg border border-slate-200 bg-slate-50/70 px-3.5 py-2.5"
                >
                  <div class="flex items-center gap-3">
                    <span class="flex h-6 w-6 items-center justify-center rounded-full bg-slate-800 text-xs font-bold text-white">
                      {{ idx + 1 }}
                    </span>
                    <div>
                      <div class="text-sm font-medium text-slate-800">{{ sec.title }}</div>
                      <div class="text-[11px] font-mono text-slate-400">{{ sec.key }}</div>
                    </div>
                  </div>
                  <div class="flex items-center gap-2">
                    <el-button size="small" :disabled="idx === 0" @click="moveSection(idx, -1)">上移</el-button>
                    <el-button size="small" :disabled="idx === homeLayoutList.length - 1" @click="moveSection(idx, 1)">下移</el-button>
                    <el-switch v-model="sec.visible" active-text="显" inactive-text="隐" inline-prompt />
                  </div>
                </div>
              </div>
            </div>
          </el-tab-pane>
          <!-- Tab 7: 安全与合规开关（Spec 53） -->
          <el-tab-pane label="安全与合规开关" name="compliance">
            <div v-loading="complianceLoading" class="pt-2 space-y-4">
              <el-alert
                type="warning"
                :closable="false"
                show-icon
                title="此区块独立存储于系统参数（GET/PUT /admin/system/compliance-config），修改后立即生效并写入审计快照。"
              />

              <div class="grid grid-cols-1 gap-3">
                <div class="flex items-center justify-between gap-4 rounded-lg border border-slate-200 px-4 py-3">
                  <div>
                    <div class="text-sm font-medium text-slate-800">
                      高危角色操作强制 Google 2FA
                      <el-tag size="small" type="danger" effect="plain" class="ml-1.5">
                        admin_require_2fa_high_risk
                      </el-tag>
                    </div>
                    <div class="mt-0.5 text-xs text-slate-500">
                      开启后，未启用 2FA 的高危管理员在仪表盘/个人中心显示红色强制警示，配置回滚必须校验 6 位动态码。
                    </div>
                  </div>
                  <el-switch
                    v-model="complianceForm.adminRequire2faHighRisk"
                    :disabled="!canEditCompliance"
                  />
                </div>

                <div class="flex items-center justify-between gap-4 rounded-lg border border-slate-200 px-4 py-3">
                  <div>
                    <div class="text-sm font-medium text-slate-800">
                      注册强制勾选 18+ 与法律协议
                      <el-tag size="small" type="info" effect="plain" class="ml-1.5">
                        compliance_require_age_terms
                      </el-tag>
                    </div>
                    <div class="mt-0.5 text-xs text-slate-500">
                      开启后，C 端新用户注册必须显式勾选已满 18 周岁并同意《服务条款》与《隐私政策》，否则服务端拦截。
                    </div>
                  </div>
                  <el-switch
                    v-model="complianceForm.requireAgeTerms"
                    :disabled="!canEditCompliance"
                  />
                </div>

                <div class="flex items-center justify-between gap-4 rounded-lg border border-slate-200 px-4 py-3">
                  <div>
                    <div class="text-sm font-medium text-slate-800">
                      显示 Cookie 隐私同意横幅
                      <el-tag size="small" type="info" effect="plain" class="ml-1.5">
                        compliance_enable_cookie_banner
                      </el-tag>
                    </div>
                    <div class="mt-0.5 text-xs text-slate-500">
                      控制 C 端首次访问时是否展示轻量 Cookie 偏好同意条，符合 GDPR / 海外基础合规披露要求。
                    </div>
                  </div>
                  <el-switch
                    v-model="complianceForm.enableCookieBanner"
                    :disabled="!canEditCompliance"
                  />
                </div>

                <div class="flex items-center justify-between gap-4 rounded-lg border border-slate-200 px-4 py-3">
                  <div>
                    <div class="text-sm font-medium text-slate-800">
                      启用负责任博彩限额与冷静期拦截
                      <el-tag size="small" type="warning" effect="plain" class="ml-1.5">
                        compliance_enable_responsible_gaming
                      </el-tag>
                    </div>
                    <div class="mt-0.5 text-xs text-slate-500">
                      开启后，服务端在充值、彩票投注及三方真实游戏启动/下注时强制执行充值限额、净亏损限额与冷静期/自我排除校验。
                    </div>
                  </div>
                  <el-switch
                    v-model="complianceForm.enableResponsibleGaming"
                    :disabled="!canEditCompliance"
                  />
                </div>

                <div class="flex items-center justify-between gap-4 rounded-lg border border-slate-200 px-4 py-3">
                  <div>
                    <div class="text-sm font-medium text-slate-800">
                      提现前强制完成 KYC 实名认证
                      <el-tag size="small" type="danger" effect="plain" class="ml-1.5">
                        compliance_require_kyc_for_withdraw
                      </el-tag>
                    </div>
                    <div class="mt-0.5 text-xs text-slate-500">
                      开启后，未通过 KYC 实名审核的会员发起提现申请时将被服务端拦截（错误码 40001）。
                    </div>
                  </div>
                  <el-switch
                    v-model="complianceForm.requireKycForWithdraw"
                    :disabled="!canEditCompliance"
                  />
                </div>
              </div>

              <div class="flex flex-wrap items-center justify-between gap-3 pt-2">
                <div class="flex items-center gap-2 text-xs text-slate-500">
                  <span>配套管理入口：</span>
                  <el-button link type="primary" size="small" @click="router.push('/ops/legal-docs')">
                    动态法律协议
                  </el-button>
                  <el-button link type="primary" size="small" @click="router.push('/member/kyc')">
                    KYC 实名审核
                  </el-button>
                  <el-button link type="primary" size="small" @click="router.push('/system/audit-logs')">
                    审计快照与回滚
                  </el-button>
                </div>
                <el-button
                  type="primary"
                  :icon="Check"
                  :loading="complianceSaving"
                  :disabled="!canEditCompliance"
                  @click="handleSaveCompliance"
                >
                  保存安全与合规开关
                </el-button>
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </div>

      <!-- 右侧 H5 实时预览手机壳 -->
      <div class="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
        <div class="mb-3 flex items-center justify-between">
          <span class="text-sm font-semibold text-slate-800">C 端效果实时预览</span>
          <el-tag size="small">{{ activePresetMeta.name }}</el-tag>
        </div>

        <div
          class="mx-auto w-[300px] overflow-hidden rounded-[26px] border-4 border-slate-800 p-3 shadow-lg transition-colors"
          :style="{
            background: activePresetMeta.bg,
            color: activePresetMeta.text
          }"
        >
          <!-- 模拟顶栏 -->
          <div class="flex items-center justify-between pb-3">
            <div class="flex items-center gap-2 min-w-0">
              <img
                v-if="form.brand.siteLogoUrl"
                :src="form.brand.siteLogoUrl"
                alt="logo"
                class="h-8 w-8 rounded-lg object-cover shrink-0"
              />
              <span
                v-else
                class="flex h-8 w-8 items-center justify-center rounded-lg text-sm font-bold shrink-0"
                :style="{ background: previewPrimary, color: activePresetMeta.isLight ? '#fff' : '#111' }"
              >
                ♛
              </span>
              <div class="min-w-0">
                <div class="truncate text-sm font-bold" :style="{ color: previewPrimary }">
                  {{ form.brand.siteName || 'Game Next' }}
                </div>
                <div class="truncate text-[10px]" :style="{ color: activePresetMeta.muted }">
                  {{ form.brand.brandTagline || '尊享娱乐平台' }}
                </div>
              </div>
            </div>
            <span
              v-if="form.features.enableLiveChat"
              class="rounded-full px-2 py-0.5 text-[10px]"
              :style="{ background: activePresetMeta.card, color: previewAccent, border: `1px solid ${previewPrimary}44` }"
            >
              客服
            </span>
          </div>

          <div class="mb-2 flex flex-wrap gap-1">
            <span
              v-for="sec in homeLayoutList.filter((s) => s.visible)"
              :key="sec.key"
              class="rounded px-1.5 py-0.5 text-[9px]"
              :style="{ background: activePresetMeta.card, color: activePresetMeta.muted, border: `1px solid ${previewPrimary}22` }"
            >
              {{ sec.title }}
            </span>
          </div>

          <!-- 模拟钱包卡 -->
          <div
            class="mb-3 p-3"
            :style="{
              background: activePresetMeta.card,
              borderRadius: previewRadius,
              border: `1px solid ${previewPrimary}33`
            }"
          >
            <div class="text-[11px]" :style="{ color: activePresetMeta.muted }">可用余额 ({{ form.currency.code }})</div>
            <div class="mt-1 text-xl font-bold font-mono" :style="{ color: activePresetMeta.text }">
              {{ formatPreviewMoney(12888.5) }}
            </div>
            <div class="mt-2.5 flex gap-2">
              <div
                class="flex-1 rounded-full py-1.5 text-center text-xs font-semibold"
                :style="{ background: previewPrimary, color: activePresetMeta.isLight ? '#fff' : '#111' }"
              >
                立即充值
              </div>
              <div
                class="flex-1 rounded-full py-1.5 text-center text-xs font-semibold"
                :style="{ border: `1px solid ${previewPrimary}`, color: previewPrimary }"
              >
                提现
              </div>
            </div>
          </div>

          <!-- 模拟功能入口网格 -->
          <div class="mb-3 grid grid-cols-2 gap-2">
            <div
              v-if="form.features.enableLottery"
              class="p-2.5 text-center text-xs font-medium"
              :style="{ background: activePresetMeta.card, borderRadius: previewRadius }"
            >
              自研极速彩票
            </div>
            <div
              v-if="form.features.enableThirdGames"
              class="p-2.5 text-center text-xs font-medium"
              :style="{ background: activePresetMeta.card, borderRadius: previewRadius }"
            >
              三方电子/真人
            </div>
            <div
              v-if="form.features.enableSafe"
              class="p-2.5 text-center text-xs font-medium"
              :style="{ background: activePresetMeta.card, borderRadius: previewRadius }"
            >
              利息保险箱
            </div>
            <div
              v-if="form.features.enableMall"
              class="p-2.5 text-center text-xs font-medium"
              :style="{ background: activePresetMeta.card, borderRadius: previewRadius }"
            >
              积分商城
            </div>
          </div>

          <!-- 模拟充值快捷筹码 -->
          <div class="flex flex-wrap gap-1.5">
            <span
              v-for="(chip, idx) in parseAmountChips(rechargeChipsText).slice(0, 4)"
              :key="idx"
              class="rounded px-2 py-0.5 text-[10px] font-mono"
              :style="{
                background: idx === 1 ? previewPrimary : activePresetMeta.card,
                color: idx === 1 ? (activePresetMeta.isLight ? '#fff' : '#111') : activePresetMeta.text
              }"
            >
              {{ formatPreviewMoney(chip) }}
            </span>
          </div>

          <div class="mt-3 text-center text-[9px]" :style="{ color: activePresetMeta.muted }">
            {{ form.brand.copyright }}
          </div>
        </div>
      </div>
    </div>

    <!-- 底部吸底操作栏 -->
    <div class="fixed bottom-0 left-0 right-0 z-20 flex items-center justify-end gap-3 border-t border-slate-200 bg-white/95 px-6 py-3 backdrop-blur">
      <el-button :icon="Refresh" @click="loadAll">恢复并刷新</el-button>
      <el-button
        v-if="activeTab === 'compliance'"
        type="primary"
        :icon="Check"
        :loading="complianceSaving"
        :disabled="!canEditCompliance"
        @click="handleSaveCompliance"
      >
        保存安全与合规开关
      </el-button>
      <el-button
        v-else
        type="primary"
        :icon="Check"
        :loading="saving"
        :disabled="!canEdit"
        @click="handleSave"
      >
        保存全部配置
      </el-button>
    </div>
  </div>
</template>
