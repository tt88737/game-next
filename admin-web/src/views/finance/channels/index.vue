<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Document, Edit, Plus, Refresh, RefreshRight, Search, Setting } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  createFinanceChannel,
  fetchFinanceChannels,
  fetchPayChannelCircuitConfig,
  fetchPaymentProfiles,
  resetFinanceChannelCircuit,
  updateFinanceChannel,
  updatePayChannelCircuitConfig
} from '@/api/finance'
import { formatRatePercent } from '@/api/growth'
import { usePendingTodosStore } from '@/stores/pendingTodos'
import type {
  FinanceBizScene,
  FinanceChannelType,
  FinanceGatewayCode,
  FinancePayChannelRecord,
  PageResult,
  PayChannelCircuitConfig,
  PaymentProfileRecord
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const CHANNEL_TYPE_OPTIONS: Array<{ label: string; value: FinanceChannelType; tagType: '' | 'success' | 'warning' }> = [
  { label: '银行卡（BANK）', value: 'BANK', tagType: '' },
  { label: 'USDT 数字货币', value: 'USDT', tagType: 'success' },
  { label: '极速通道（FAST）', value: 'FAST', tagType: 'warning' }
]

const BIZ_SCENE_OPTIONS: Array<{ label: string; value: FinanceBizScene }> = [
  { label: '仅充值 (RECHARGE)', value: 'RECHARGE' },
  { label: '仅代付 (WITHDRAW)', value: 'WITHDRAW' },
  { label: '充提通用 (BOTH)', value: 'BOTH' }
]

const CORE_GATEWAY_CODE_OPTIONS: Array<{ label: string; value: FinanceGatewayCode }> = [
  { label: '模拟沙箱网关 (MOCK)', value: 'MOCK' },
  { label: '标准 HMAC 网关 (HMAC_STANDARD)', value: 'HMAC_STANDARD' },
  { label: '旧版协议统一配置引擎 (LEGACY_CONFIG)', value: 'LEGACY_CONFIG' }
]

const FALLBACK_PAYMENT_PROFILE_CODES: string[] = [
  'AG_PAY',
  'CECO_PAY',
  'CLOUDS_PAY',
  'EASY_PAY',
  'FINJA_PAY',
  'GAAY_PAY',
  'GLOBAL_PAY',
  'HAPPY_PAY',
  'HK_PAY',
  'H_PAY',
  'HP_PAY',
  'INRU_PAY',
  'MAGIC_PAY',
  'OS_PAY',
  'OX_PAY',
  'RS_PAY',
  'RUPEE_LINK_PAY',
  'SEVEN77_PAY',
  'SEVEN_DAY_PAY',
  'SUPER_PAY',
  'TB_PAY',
  'THREE_C_PAY',
  'T_PAY',
  'TY_PAY',
  'U_PAY',
  'UU_PAY',
  'VV_PAY',
  'YAYA_PAY'
]

const FALLBACK_PAYMENT_PROFILES: PaymentProfileRecord[] = FALLBACK_PAYMENT_PROFILE_CODES.map(
  (code) => ({
    profileCode: code,
    displayName: code,
    contentType: 'JSON',
    signMode: 'MD5_ASCII_UPPER',
    signKeyParam: 'key',
    rechargePath: '/pay/create',
    withdrawPath: '/payout/create',
    queryPath: '/order/query',
    successCode: '0'
  })
)

const router = useRouter()
const pendingTodosStore = usePendingTodosStore()
const loading = ref(false)
const rawList = ref<FinancePayChannelRecord[]>([])
const paymentProfiles = ref<PaymentProfileRecord[]>([...FALLBACK_PAYMENT_PROFILES])
const profilesLoaded = ref(false)

// 1h 成功率自动熔断与 TG 告警配置
const circuitDialogVisible = ref(false)
const circuitConfigLoading = ref(false)
const circuitConfigSaving = ref(false)
const circuitConfig = reactive<PayChannelCircuitConfig>({
  enabled: true,
  minRate: 60,
  minSamples: 10,
  cooldownMinutes: 30,
  tgAlertEnabled: true,
  tgChatId: ''
})
const circuitForm = reactive<PayChannelCircuitConfig>({
  enabled: true,
  minRate: 60,
  minSamples: 10,
  cooldownMinutes: 30,
  tgAlertEnabled: true,
  tgChatId: ''
})

const query = reactive({
  keyword: '',
  channelType: '' as FinanceChannelType | '',
  status: '' as number | ''
})

const tableData = computed(() => {
  const kw = query.keyword.trim().toLowerCase()
  return rawList.value.filter((item) => {
    if (query.channelType && item.channelType !== query.channelType) return false
    if (query.status !== '' && item.status !== query.status) return false
    if (kw) {
      const code = (item.channelCode || '').toLowerCase()
      const name = (item.channelName || '').toLowerCase()
      const accName = (item.accountName || '').toLowerCase()
      const accNo = (item.accountNo || '').toLowerCase()
      if (!code.includes(kw) && !name.includes(kw) && !accName.includes(kw) && !accNo.includes(kw)) {
        return false
      }
    }
    return true
  })
})

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const resettingId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  id: '' as string | number,
  channelCode: '',
  channelName: '',
  channelType: 'BANK' as FinanceChannelType,
  bizScene: 'RECHARGE' as string,
  gatewayCode: 'MOCK' as string,
  merchantId: '',
  apiBaseUrl: '',
  gatewayConfigJson: '{}',
  notifyUrl: '',
  ipWhitelist: '',
  feeRate: 0,
  accountName: '',
  accountNo: '',
  minAmount: 100,
  maxAmount: 50000,
  bonusRate: 0,
  bonusTiersJson: '[]',
  weight: 100,
  failThreshold: 5,
  sortOrder: 0,
  status: 1,
  remark: ''
})

const rules: FormRules = {
  channelCode: [{ required: true, message: '请输入通道编码（如 BANK_ICBC）', trigger: 'blur' }],
  channelName: [{ required: true, message: '请输入通道名称', trigger: 'blur' }],
  channelType: [{ required: true, message: '请选择通道类型', trigger: 'change' }],
  accountName: [{ required: true, message: '请输入收款户名', trigger: 'blur' }],
  accountNo: [{ required: true, message: '请输入收款账号/地址', trigger: 'blur' }],
  minAmount: [
    { required: true, message: '请输入最低充值限额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 1) {
          callback(new Error('最低充值限额必须大于等于 1'))
          return
        }
        if (!Number.isNaN(Number(form.maxAmount)) && Number(value) > Number(form.maxAmount)) {
          callback(new Error('最低限额不能大于最高限额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  maxAmount: [
    { required: true, message: '请输入最高充值限额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 1) {
          callback(new Error('最高充值限额必须大于等于 1'))
          return
        }
        if (!Number.isNaN(Number(form.minAmount)) && Number(value) < Number(form.minAmount)) {
          callback(new Error('最高限额不能小于最低限额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  bonusRate: [
    { required: true, message: '请输入赠送比例', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        const num = Number(value)
        if (Number.isNaN(num) || num < 0 || num > 1) {
          callback(new Error('赠送比例必须在 0 ~ 1 之间（如 0.015 表示 1.5%）'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  feeRate: [
    {
      validator: (_rule, value: number, callback) => {
        if (value === undefined || value === null || String(value) === '') {
          callback()
          return
        }
        const num = Number(value)
        if (Number.isNaN(num) || num < 0 || num > 1) {
          callback(new Error('手续费率必须在 0 ~ 1 之间（如 0.01 表示 1%）'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  gatewayConfigJson: [
    {
      validator: (_rule, value: string, callback) => {
        const trimmed = (value || '').trim()
        if (!trimmed) {
          callback()
          return
        }
        try {
          JSON.parse(trimmed)
          callback()
        } catch {
          callback(new Error('网关配置必须为合法的 JSON 格式'))
        }
      },
      trigger: 'blur'
    }
  ],
  bonusTiersJson: [
    {
      validator: (_rule, value: string, callback) => {
        const trimmed = (value || '').trim()
        if (!trimmed) {
          callback()
          return
        }
        try {
          const parsed = JSON.parse(trimmed)
          if (!Array.isArray(parsed)) {
            callback(new Error('阶梯加赠规则必须为 JSON 数组'))
            return
          }
          for (const tier of parsed) {
            if (
              !tier ||
              typeof tier !== 'object' ||
              Number.isNaN(Number(tier.minAmount)) ||
              Number(tier.minAmount) <= 0 ||
              Number.isNaN(Number(tier.bonusRate)) ||
              Number(tier.bonusRate) < 0 ||
              Number(tier.bonusRate) > 1
            ) {
              callback(new Error('每项需包含 minAmount(>0) 与 bonusRate(0~1)'))
              return
            }
          }
          callback()
        } catch {
          callback(new Error('阶梯加赠规则必须为合法的 JSON 格式'))
        }
      },
      trigger: 'blur'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function extractList(
  res: FinancePayChannelRecord[] | PageResult<FinancePayChannelRecord>
): FinancePayChannelRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function channelTypeMeta(type: FinanceChannelType) {
  return (
    CHANNEL_TYPE_OPTIONS.find((item) => item.value === type) ?? {
      label: type,
      value: type,
      tagType: '' as const
    }
  )
}

function bizSceneLabel(code?: string): string {
  const c = (code || 'RECHARGE').toUpperCase()
  if (c === 'RECHARGE') return '仅充值'
  if (c === 'WITHDRAW') return '仅代付'
  if (c === 'BOTH') return '充提通用'
  return code || '-'
}

function gatewayLabel(code?: string): string {
  const c = (code || 'MOCK').toUpperCase()
  if (c === 'OFFLINE') return '线下通道'
  if (c === 'MOCK') return '模拟网关'
  if (c === 'HMAC_STANDARD') return '标准HMAC'
  if (c === 'LEGACY_CONFIG') return '旧版协议引擎'
  return code || '-'
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

function isCircuitOpen(row: FinancePayChannelRecord): boolean {
  if (row.circuitOpen === true) return true
  if (!row.circuitOpenUntil) return false
  const ts = new Date(row.circuitOpenUntil.replace(' ', 'T')).getTime()
  return !Number.isNaN(ts) && ts > Date.now()
}

function formatSuccessRate(rate: number | string | null | undefined): {
  text: string
  type: 'success' | 'warning' | 'danger' | 'info'
} {
  if (rate === null || rate === undefined || rate === '') {
    return { text: '-', type: 'info' }
  }
  const pct = Number(rate)
  if (Number.isNaN(pct)) return { text: '-', type: 'info' }
  const text = `${pct.toFixed(1)}%`
  if (pct >= 90) return { text, type: 'success' }
  if (pct >= 70) return { text, type: 'warning' }
  return { text, type: 'danger' }
}

function formatSuccessRate1h(rate: number | string | null | undefined): {
  text: string
  type: 'success' | 'warning' | 'danger' | 'info'
  belowThreshold: boolean
} {
  if (rate === null || rate === undefined || rate === '') {
    return { text: '-', type: 'info', belowThreshold: false }
  }
  const pct = Number(rate)
  if (Number.isNaN(pct)) return { text: '-', type: 'info', belowThreshold: false }
  const minRate = Number(circuitConfig.minRate ?? 60)
  const belowThreshold = Number.isFinite(minRate) && pct < minRate
  const text = `${pct.toFixed(1)}%`
  if (belowThreshold) return { text, type: 'danger', belowThreshold: true }
  if (pct >= 90) return { text, type: 'success', belowThreshold: false }
  return { text, type: 'warning', belowThreshold: false }
}

async function loadCircuitConfig(): Promise<void> {
  circuitConfigLoading.value = true
  try {
    const res = await fetchPayChannelCircuitConfig()
    if (res) {
      circuitConfig.enabled = Boolean(res.enabled)
      circuitConfig.minRate = Number(res.minRate ?? 60)
      circuitConfig.minSamples = Number(res.minSamples ?? 10)
      circuitConfig.cooldownMinutes = Number(res.cooldownMinutes ?? 30)
      circuitConfig.tgAlertEnabled = Boolean(res.tgAlertEnabled)
      circuitConfig.tgChatId = res.tgChatId || ''
    }
  } catch {
    // 忽略初始拉取异常，保持默认阈值显示
  } finally {
    circuitConfigLoading.value = false
  }
}

function openCircuitConfigDialog(): void {
  circuitForm.enabled = circuitConfig.enabled
  circuitForm.minRate = Number(circuitConfig.minRate ?? 60)
  circuitForm.minSamples = Number(circuitConfig.minSamples ?? 10)
  circuitForm.cooldownMinutes = Number(circuitConfig.cooldownMinutes ?? 30)
  circuitForm.tgAlertEnabled = circuitConfig.tgAlertEnabled
  circuitForm.tgChatId = circuitConfig.tgChatId || ''
  circuitDialogVisible.value = true
}

async function saveCircuitConfig(): Promise<void> {
  circuitConfigSaving.value = true
  try {
    await updatePayChannelCircuitConfig({
      enabled: circuitForm.enabled,
      minRate: Number(circuitForm.minRate),
      minSamples: Number(circuitForm.minSamples),
      cooldownMinutes: Number(circuitForm.cooldownMinutes),
      tgAlertEnabled: circuitForm.tgAlertEnabled,
      tgChatId: (circuitForm.tgChatId || '').trim()
    })
    ElMessage.success('1h 熔断与告警配置已保存')
    circuitDialogVisible.value = false
    await loadCircuitConfig()
  } finally {
    circuitConfigSaving.value = false
  }
}

function hasBonusTiers(jsonStr?: string | null): boolean {
  if (!jsonStr) return false
  try {
    const parsed = JSON.parse(jsonStr)
    return Array.isArray(parsed) && parsed.length > 0
  } catch {
    return false
  }
}

async function handleResetCircuit(row: FinancePayChannelRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认立即恢复通道「${row.channelName}（${row.channelCode}）」的熔断状态并清零连续失败计数吗？`,
      '恢复通道熔断',
      { type: 'warning', confirmButtonText: '确认恢复', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  resettingId.value = row.id
  try {
    await resetFinanceChannelCircuit(row.id)
    ElMessage.success('通道熔断已恢复')
    await loadChannels()
    void pendingTodosStore.refreshOnce()
  } finally {
    resettingId.value = null
  }
}

async function loadChannels(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchFinanceChannels({
      keyword: query.keyword.trim() || undefined,
      channelType: query.channelType || undefined,
      status: query.status === '' ? undefined : query.status
    })
    rawList.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadChannels()
}

function handleReset(): void {
  query.keyword = ''
  query.channelType = ''
  query.status = ''
  void loadChannels()
}

function openCreateDialog(): void {
  dialogMode.value = 'create'
  form.id = ''
  form.channelCode = ''
  form.channelName = ''
  form.channelType = 'BANK'
  form.bizScene = 'RECHARGE'
  form.gatewayCode = 'MOCK'
  form.merchantId = ''
  form.apiBaseUrl = ''
  form.gatewayConfigJson = '{}'
  form.notifyUrl = ''
  form.ipWhitelist = ''
  form.feeRate = 0
  form.accountName = ''
  form.accountNo = ''
  form.minAmount = 100
  form.maxAmount = 50000
  form.bonusRate = 0
  form.bonusTiersJson = '[]'
  form.weight = 100
  form.failThreshold = 5
  form.sortOrder = 0
  form.status = 1
  form.remark = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: FinancePayChannelRecord): void {
  dialogMode.value = 'edit'
  form.id = row.id
  form.channelCode = row.channelCode
  form.channelName = row.channelName
  form.channelType = row.channelType || 'BANK'
  form.bizScene = row.bizScene || 'RECHARGE'
  form.gatewayCode = row.gatewayCode || 'MOCK'
  form.merchantId = row.merchantId || ''
  form.apiBaseUrl = row.apiBaseUrl || ''
  const rawGatewayConfig = row.gatewayConfigJson || '{}'
  try {
    form.gatewayConfigJson = JSON.stringify(JSON.parse(rawGatewayConfig), null, 2)
  } catch {
    form.gatewayConfigJson = rawGatewayConfig
  }
  form.notifyUrl = row.notifyUrl || ''
  form.ipWhitelist = row.ipWhitelist || ''
  form.feeRate = Number(row.feeRate ?? 0)
  form.accountName = row.accountName || ''
  form.accountNo = row.accountNo || ''
  form.minAmount = Number(row.minAmount ?? 100)
  form.maxAmount = Number(row.maxAmount ?? 50000)
  form.bonusRate = Number(row.bonusRate ?? 0)
  const rawBonusTiers = row.bonusTiersJson || '[]'
  try {
    form.bonusTiersJson = JSON.stringify(JSON.parse(rawBonusTiers), null, 2)
  } catch {
    form.bonusTiersJson = rawBonusTiers
  }
  form.weight = Number(row.weight ?? 100)
  form.failThreshold = Number(row.failThreshold ?? 5)
  form.sortOrder = Number(row.sortOrder ?? 0)
  form.status = row.status ?? 1
  form.remark = row.remark || ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function getProfileLabel(profile: PaymentProfileRecord): string {
  const code = profile.profileCode || profile.code || ''
  const name = profile.displayName || profile.profileName || profile.name || ''
  if (name && name.toUpperCase() !== code.toUpperCase()) {
    return `${name} (${code})`
  }
  return code
}

const selectedPaymentProfile = computed<PaymentProfileRecord | null>(() => {
  const current = (form.gatewayCode || '').trim().toUpperCase()
  if (!current) return null
  return (
    paymentProfiles.value.find(
      (item) => (item.profileCode || item.code || '').toUpperCase() === current
    ) ?? null
  )
})

async function loadPaymentProfiles(): Promise<void> {
  try {
    const res = await fetchPaymentProfiles()
    const list = Array.isArray(res) ? res : extractPageList(res)
    if (list.length > 0) {
      const normalized = list
        .map((item) => ({
          ...item,
          profileCode: (item.profileCode || item.code || '').trim().toUpperCase()
        }))
        .filter((item) => Boolean(item.profileCode))
      if (normalized.length > 0) {
        paymentProfiles.value = normalized
      }
    }
    profilesLoaded.value = true
  } catch {
    // 接口未就绪或网络异常时静默保留内置 28 家预置支付商兜底列表
  }
}

function buildProfileTemplateObject(profile: PaymentProfileRecord): Record<string, unknown> {
  const signMode = profile.signMode || 'MD5_ASCII_UPPER'
  const isRsa = signMode.toUpperCase().includes('RSA')
  const baseTemplate: Record<string, unknown> = {
    profileCode: profile.profileCode,
    contentType: profile.contentType || 'JSON',
    signMode,
    signKeyParam: profile.signKeyParam || 'key',
    rechargePath: profile.rechargePath || '/pay/create',
    withdrawPath: profile.withdrawPath || '/payout/create',
    queryPath: profile.queryPath || '/order/query',
    successCode: profile.successCode ?? '0',
    ...(isRsa
      ? { privateKey: '', publicKey: '' }
      : { secretKey: '', publicKey: '' }),
    payType: '',
    fieldMapping:
      profile.fieldMapping && Object.keys(profile.fieldMapping).length > 0
        ? profile.fieldMapping
        : {
            merchantId: 'mchId',
            orderNo: 'orderNo',
            amount: 'amount',
            notifyUrl: 'notifyUrl',
            sign: profile.signParam || 'sign'
          }
  }
  if (profile.sampleConfig && typeof profile.sampleConfig === 'object') {
    return {
      ...baseTemplate,
      ...profile.sampleConfig,
      profileCode: profile.profileCode
    }
  }
  return baseTemplate
}

function applySelectedGatewayTemplate(): void {
  const gateway = (form.gatewayCode || '').trim().toUpperCase()
  const profile = selectedPaymentProfile.value

  if (profile) {
    const tpl = buildProfileTemplateObject(profile)
    form.gatewayConfigJson = JSON.stringify(tpl, null, 2)
    if (profile.defaultApiBaseUrl && !form.apiBaseUrl.trim()) {
      form.apiBaseUrl = profile.defaultApiBaseUrl
    }
    ElMessage.success(`已套用「${getProfileLabel(profile)}」标准配置模板，请补充商户密钥`)
    return
  }

  if (gateway === 'LEGACY_CONFIG') {
    form.gatewayConfigJson = JSON.stringify(
      {
        profileCode: '',
        contentType: 'JSON',
        signMode: 'MD5_ASCII_UPPER',
        signKeyParam: 'key',
        rechargePath: '/pay/create',
        withdrawPath: '/payout/create',
        queryPath: '/order/query',
        successCode: '0',
        secretKey: '',
        publicKey: '',
        payType: '',
        fieldMapping: {
          merchantId: 'mchId',
          orderNo: 'orderNo',
          amount: 'amount',
          notifyUrl: 'notifyUrl',
          sign: 'sign'
        }
      },
      null,
      2
    )
    ElMessage.success('已套用「LEGACY_CONFIG」通用旧版协议配置模板')
    return
  }

  if (gateway === 'HMAC_STANDARD') {
    form.gatewayConfigJson = JSON.stringify(
      {
        appKey: '',
        secretKey: '',
        publicKey: ''
      },
      null,
      2
    )
    ElMessage.success('已套用「HMAC_STANDARD」标准配置模板')
    return
  }

  form.gatewayConfigJson = '{}'
  ElMessage.success(`已重置「${gateway || 'MOCK'}」网关配置模板`)
}

function fillBonusTiersTemplate(): void {
  form.bonusTiersJson = JSON.stringify(
    [
      { minAmount: 500, bonusRate: 0.02 },
      { minAmount: 2000, bonusRate: 0.03 }
    ],
    null,
    2
  )
}

function clearBonusTiers(): void {
  form.bonusTiersJson = '[]'
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const payload = {
      channelCode: form.channelCode.trim().toUpperCase(),
      channelName: form.channelName.trim(),
      channelType: form.channelType,
      bizScene: form.bizScene || 'RECHARGE',
      gatewayCode: form.gatewayCode.trim() || 'MOCK',
      merchantId: form.merchantId.trim() || undefined,
      apiBaseUrl: form.apiBaseUrl.trim() || undefined,
      gatewayConfigJson: form.gatewayConfigJson.trim() || '{}',
      notifyUrl: form.notifyUrl.trim() || undefined,
      ipWhitelist: form.ipWhitelist.trim() || undefined,
      feeRate: Number(form.feeRate ?? 0),
      accountName: form.accountName.trim(),
      accountNo: form.accountNo.trim(),
      minAmount: Number(form.minAmount),
      maxAmount: Number(form.maxAmount),
      bonusRate: Number(form.bonusRate),
      bonusTiersJson: form.bonusTiersJson.trim() || '[]',
      weight: Number(form.weight ?? 100),
      failThreshold: Number(form.failThreshold ?? 0),
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status,
      remark: form.remark.trim() || undefined
    }
    if (dialogMode.value === 'create') {
      await createFinanceChannel(payload)
      ElMessage.success('支付通道新增成功')
    } else {
      await updateFinanceChannel(form.id, payload)
      ElMessage.success('支付通道配置已保存')
    }
    dialogVisible.value = false
    await loadChannels()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadChannels()
  void loadPaymentProfiles()
  void loadCircuitConfig()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.keyword"
        placeholder="通道编码 / 名称 / 户名 / 账号"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.channelType"
        placeholder="通道类型"
        clearable
        style="width: 170px"
        @change="handleSearch"
      >
        <el-option
          v-for="item in CHANNEL_TYPE_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select
        v-model="query.status"
        placeholder="全部状态"
        clearable
        style="width: 130px"
        @change="handleSearch"
      >
        <el-option label="启用" :value="1" />
        <el-option label="停用" :value="0" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button v-perm="'finance:channel:save'" type="success" :icon="Plus" @click="openCreateDialog">
        新增通道
      </el-button>
      <el-button :icon="Document" @click="router.push('/finance/notify-logs')">
        三方回调日志
      </el-button>
      <el-button
        v-perm="'finance:channel:save'"
        type="warning"
        plain
        :icon="Setting"
        @click="openCircuitConfigDialog"
      >
        1h 熔断与告警配置
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="sortOrder" label="排序" width="60" align="center" />
      <el-table-column label="权重" width="90" align="center">
        <template #default="{ row }">
          <div class="flex flex-col items-center gap-0.5">
            <span>{{ row.weight ?? 100 }}</span>
            <el-tooltip
              v-if="row.degradedFromWeight !== null && row.degradedFromWeight !== undefined"
              :content="`原权重 ${row.degradedFromWeight}，触发熔断已自动降权至 ${row.weight ?? 1}，恢复熔断后自动还原`"
              placement="top"
            >
              <el-tag size="small" type="danger" effect="plain">
                原:{{ row.degradedFromWeight }}
              </el-tag>
            </el-tooltip>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="通道名称 / 编码" min-width="155" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="font-medium">{{ row.channelName }}</div>
          <el-tag size="small" effect="plain">{{ row.channelCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="类型 / 场景" width="135" align="center">
        <template #default="{ row }">
          <div class="flex flex-col items-center gap-1">
            <el-tag :type="channelTypeMeta(row.channelType).tagType" size="small">
              {{ channelTypeMeta(row.channelType).label }}
            </el-tag>
            <span class="rate-sub">{{ bizSceneLabel(row.bizScene) }} · {{ gatewayLabel(row.gatewayCode) }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="收款账户" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          <div>{{ row.accountName || '-' }}</div>
          <div class="rate-sub">{{ row.accountNo || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="充值限额" width="145" align="right">
        <template #default="{ row }">
          {{ formatAmount(row.minAmount, 0) }} ~ {{ formatAmount(row.maxAmount, 0) }}
        </template>
      </el-table-column>
      <el-table-column label="加赠 / 费率" width="125" align="right">
        <template #default="{ row }">
          <div class="flex items-center justify-end gap-1">
            <span>{{ formatRatePercent(row.bonusRate) }}</span>
            <el-tag v-if="hasBonusTiers(row.bonusTiersJson)" size="small" type="warning" effect="plain">
              阶梯
            </el-tag>
          </div>
          <div class="rate-sub">费率 {{ formatRatePercent(row.feeRate || 0) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="近1h / 24h成功率" width="135" align="center">
        <template #default="{ row }">
          <div class="flex flex-col items-center gap-1">
            <el-tooltip
              :content="`近1h阈值: ${circuitConfig.minRate}%${row.lastAlertAt ? ' | 上次告警: ' + formatDateTime(row.lastAlertAt) : ''}`"
              placement="top"
            >
              <el-tag
                :type="formatSuccessRate1h(row.successRate1h).type"
                :effect="formatSuccessRate1h(row.successRate1h).belowThreshold ? 'dark' : 'plain'"
                size="small"
              >
                1h: {{ formatSuccessRate1h(row.successRate1h).text }}
              </el-tag>
            </el-tooltip>
            <el-tag :type="formatSuccessRate(row.successRate24h).type" size="small" effect="plain">
              24h: {{ formatSuccessRate(row.successRate24h).text }}
            </el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="熔断状态" width="105" align="center">
        <template #default="{ row }">
          <el-tooltip
            v-if="isCircuitOpen(row)"
            :content="`连续失败: ${row.consecutiveFails ?? 0} 次 | 熔断至: ${formatDateTime(row.circuitOpenUntil)}`"
            placement="top"
          >
            <el-tag type="danger" size="small">熔断中</el-tag>
          </el-tooltip>
          <el-tooltip
            v-else
            :content="`熔断阈值: ${row.failThreshold ?? 0}（0为不熔断） | 当前连败: ${row.consecutiveFails ?? 0}`"
            placement="top"
          >
            <el-tag type="success" size="small" effect="plain">正常</el-tag>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="75" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right" align="center">
        <template #default="{ row }">
          <el-button
            v-perm="'finance:channel:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEditDialog(row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="isCircuitOpen(row)"
            v-perm="'finance:channel:save'"
            type="warning"
            link
            :icon="RefreshRight"
            :loading="resettingId === row.id"
            @click="handleResetCircuit(row)"
          >
            恢复熔断
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增支付通道' : '编辑支付通道'"
      width="680px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="115px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="通道编码" prop="channelCode">
              <el-input
                v-model="form.channelCode"
                :disabled="dialogMode === 'edit'"
                placeholder="如 BANK_ICBC / USDT_TRC20"
                clearable
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="通道名称" prop="channelName">
              <el-input v-model="form.channelName" placeholder="如 工商银行专享 / USDT-TRC20" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="通道类型" prop="channelType">
              <el-select v-model="form.channelType" style="width: 100%">
                <el-option
                  v-for="item in CHANNEL_TYPE_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="业务场景" prop="bizScene">
              <el-select v-model="form.bizScene" style="width: 100%">
                <el-option
                  v-for="item in BIZ_SCENE_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="网关编码" prop="gatewayCode">
              <el-select
                v-model="form.gatewayCode"
                filterable
                allow-create
                placeholder="选择基础引擎或 28 家预置支付商"
                style="width: 100%"
              >
                <el-option-group label="基础网关引擎">
                  <el-option
                    v-for="item in CORE_GATEWAY_CODE_OPTIONS"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  />
                </el-option-group>
                <el-option-group :label="`预置三方支付商 (${paymentProfiles.length} 家)`">
                  <el-option
                    v-for="profile in paymentProfiles"
                    :key="profile.profileCode"
                    :label="getProfileLabel(profile)"
                    :value="profile.profileCode"
                  >
                    <div class="flex items-center justify-between gap-2">
                      <span>{{ getProfileLabel(profile) }}</span>
                      <span class="text-xs text-slate-400">
                        {{ profile.contentType || 'JSON' }} · {{ profile.signMode || 'MD5' }}
                      </span>
                    </div>
                  </el-option>
                </el-option-group>
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="商户号" prop="merchantId">
              <el-input v-model="form.merchantId" placeholder="三方网关商户号（可选）" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="网关 API 地址" prop="apiBaseUrl">
          <el-input v-model="form.apiBaseUrl" placeholder="如 https://pay.example.com（可选）" clearable />
        </el-form-item>
        <el-form-item label="回调通知 URL" prop="notifyUrl">
          <el-input v-model="form.notifyUrl" placeholder="如 https://api.site.com/api/v1/public/finance/notify/CODE" clearable />
        </el-form-item>
        <el-form-item label="回调 IP 白名单" prop="ipWhitelist">
          <el-input v-model="form.ipWhitelist" placeholder="多个 IP 用英文逗号分隔（可选）" clearable />
        </el-form-item>
        <el-form-item label="网关配置 JSON" prop="gatewayConfigJson">
          <div class="w-full">
            <div class="mb-1.5 flex flex-wrap items-center justify-between gap-2">
              <el-button type="primary" size="small" plain @click="applySelectedGatewayTemplate">
                一键套用该支付商标准配置模板
              </el-button>
              <div v-if="selectedPaymentProfile" class="flex flex-wrap items-center gap-1.5 text-xs">
                <el-tag size="small" type="info" effect="plain">
                  {{ selectedPaymentProfile.contentType || 'JSON' }}
                </el-tag>
                <el-tag size="small" type="warning" effect="plain">
                  {{ selectedPaymentProfile.signMode || 'MD5_ASCII_UPPER' }}
                </el-tag>
                <span v-if="selectedPaymentProfile.rechargePath" class="text-slate-500">
                  下单: {{ selectedPaymentProfile.rechargePath }}
                </span>
              </div>
            </div>
            <el-input
              v-model="form.gatewayConfigJson"
              type="textarea"
              :rows="6"
              placeholder='例如：{"profileCode":"AG_PAY","contentType":"JSON","signMode":"MD5_ASCII_UPPER","secretKey":""}'
            />
            <div class="field-hint">
              提示：选择 28 家预置支付商后点击上方按钮可一键生成协议与示例字段结构（密钥留空由运营填写）；密钥字段已脱敏掩码回显，编辑保存时保持掩码不变或留空将保留原密钥不覆盖。
            </div>
          </div>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="收款户名" prop="accountName">
              <el-input v-model="form.accountName" placeholder="如 平台收款专户 / TRC20 Wallet" clearable />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="收款账号" prop="accountNo">
              <el-input v-model="form.accountNo" placeholder="银行卡号、极速账号或 USDT 地址" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="最低限额" prop="minAmount">
              <el-input-number
                v-model="form.minAmount"
                :min="1"
                :precision="2"
                :step="10"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="最高限额" prop="maxAmount">
              <el-input-number
                v-model="form.maxAmount"
                :min="1"
                :precision="2"
                :step="100"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="赠送比例" prop="bonusRate">
              <el-input-number
                v-model="form.bonusRate"
                :min="0"
                :max="1"
                :precision="4"
                :step="0.005"
                style="width: 100%"
              />
              <div class="field-hint">
                小数格式（0 ~ 1），当前换算：{{ formatRatePercent(form.bonusRate) }}
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="通道手续费率" prop="feeRate">
              <el-input-number
                v-model="form.feeRate"
                :min="0"
                :max="1"
                :precision="4"
                :step="0.001"
                style="width: 100%"
              />
              <div class="field-hint">
                小数格式（0 ~ 1），当前换算：{{ formatRatePercent(form.feeRate) }}
              </div>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="调度权重" prop="weight">
              <el-input-number v-model="form.weight" :min="0" :max="9999" style="width: 100%" />
              <div class="field-hint">数值越大，轮询/加权调度优先级越高</div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="连续失败熔断阈值" prop="failThreshold">
              <el-input-number v-model="form.failThreshold" :min="0" :max="1000" style="width: 100%" />
              <div class="field-hint">连续拉单/回调失败达阈值自动熔断，0 表示不熔断</div>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="金额阶梯加赠 JSON" prop="bonusTiersJson">
          <div class="w-full">
            <div class="mb-1.5 flex items-center gap-2">
              <el-button size="small" plain @click="fillBonusTiersTemplate">
                填充：满500赠2% / 满2000赠3%
              </el-button>
              <el-button size="small" plain @click="clearBonusTiers">清空</el-button>
            </div>
            <el-input
              v-model="form.bonusTiersJson"
              type="textarea"
              :rows="3"
              placeholder='例如：[{"minAmount":500,"bonusRate":0.02},{"minAmount":2000,"bonusRate":0.03}]'
            />
            <div class="field-hint">
              按充值金额命中最高阶梯比例赠送彩金；为空数组 [] 时按上方基础赠送比例计算。
            </div>
          </div>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="排序" prop="sortOrder">
              <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio :value="1">启用</el-radio>
                <el-radio :value="0">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            placeholder="通道说明或风控提示（可选）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">
          {{ dialogMode === 'create' ? '确认新增' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="circuitDialogVisible"
      title="1h 成功率自动熔断与 Telegram 告警配置"
      width="500px"
      destroy-on-close
    >
      <div v-loading="circuitConfigLoading">
        <el-alert
          type="warning"
          :closable="false"
          show-icon
          style="margin-bottom: 14px"
          title="后台每 5 分钟巡检一次各支付通道近 1 小时订单成功率。达到最小样本量且低于阈值时自动降权至 1 并触发熔断与告警；恢复熔断后还原原权重。"
        />
        <el-form label-width="150px">
          <el-form-item label="开启 1h 自动熔断">
            <el-switch v-model="circuitForm.enabled" active-text="开启" inactive-text="关闭" />
          </el-form-item>
          <el-form-item label="成功率熔断阈值(%)">
            <el-input-number
              v-model="circuitForm.minRate"
              :min="1"
              :max="100"
              :precision="2"
              :step="5"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="最小统计样本量">
            <el-input-number
              v-model="circuitForm.minSamples"
              :min="1"
              :max="10000"
              :step="5"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="告警冷却时间(分钟)">
            <el-input-number
              v-model="circuitForm.cooldownMinutes"
              :min="1"
              :max="1440"
              :step="5"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="开启 TG 告警通知">
            <el-switch v-model="circuitForm.tgAlertEnabled" active-text="开启" inactive-text="关闭" />
          </el-form-item>
          <el-form-item label="TG 告警群 Chat ID">
            <el-input
              v-model="circuitForm.tgChatId"
              placeholder="可选，如 -1001234567890（未配置时自动降级日志记录）"
              clearable
            />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="circuitDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="circuitConfigSaving" @click="saveCircuitConfig">
          保存配置
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.rate-sub {
  color: #6b7280;
  font-size: 12px;
}

.field-hint {
  margin-top: 4px;
  font-size: 12px;
  color: #6b7280;
  line-height: 1.4;
}
</style>
