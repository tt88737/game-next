<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Connection,
  Document,
  Download,
  Edit,
  Plus,
  Refresh,
  RefreshRight,
  Search
} from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import {
  createGameProvider,
  fetchGameProviders,
  pullProviderOrders,
  syncProviderGames,
  testProviderConnection,
  updateGameProvider
} from '@/api/game'
import type { GameProviderRecord, PageResult, ProviderActionResult } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

type ProviderActionType = 'sync' | 'pull' | 'test'

interface TransferExtForm {
  memberPrefix: string
  pullEnabled: boolean
  dryRun: boolean
  proxyHost: string
  proxyPort: number | undefined
  proxyUser: string
  proxyPass: string
}

const router = useRouter()
const loading = ref(false)
const tableData = ref<GameProviderRecord[]>([])
const actionLoadingMap = reactive<Record<string, ProviderActionType | null>>({})

const query = reactive({
  keyword: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()
const extConfigError = ref('')

const WALLET_MODE_OPTIONS = [
  { label: '无缝钱包 (SEAMLESS)', value: 'SEAMLESS' },
  { label: '转账钱包 (TRANSFER)', value: 'TRANSFER' }
] as const

const form = reactive({
  id: '' as string | number,
  providerCode: '',
  providerName: '',
  walletMode: 'SEAMLESS',
  apiGateway: '',
  merchantCode: '',
  appId: '',
  apiSecret: '',
  callbackSecret: '',
  ipWhitelist: '',
  feeRate: 0,
  sortOrder: 0,
  status: 1,
  remark: '',
  extConfig: ''
})

const transferExt = reactive<TransferExtForm>({
  memberPrefix: '',
  pullEnabled: false,
  dryRun: false,
  proxyHost: '',
  proxyPort: undefined,
  proxyUser: '',
  proxyPass: ''
})

function isPlainObject(val: unknown): val is Record<string, unknown> {
  return typeof val === 'object' && val !== null && !Array.isArray(val)
}

function parseExtConfigJson(raw: string): { ok: true; data: Record<string, unknown> } | { ok: false; error: string } {
  const trimmed = raw.trim()
  if (!trimmed) {
    return { ok: true, data: {} }
  }
  try {
    const parsed: unknown = JSON.parse(trimmed)
    if (!isPlainObject(parsed)) {
      return { ok: false, error: 'extConfig 必须是 JSON 对象（如 {"memberPrefix":"gn_"}）' }
    }
    return { ok: true, data: parsed }
  } catch {
    return { ok: false, error: 'extConfig JSON 格式不正确，请检查逗号、引号与括号' }
  }
}

function resetTransferExtForm(): void {
  transferExt.memberPrefix = ''
  transferExt.pullEnabled = false
  transferExt.dryRun = false
  transferExt.proxyHost = ''
  transferExt.proxyPort = undefined
  transferExt.proxyUser = ''
  transferExt.proxyPass = ''
}

function parseBooleanValue(val: unknown): boolean {
  if (typeof val === 'boolean') return val
  if (typeof val === 'string') return val.trim().toLowerCase() === 'true'
  return false
}

function parsePortValue(val: unknown): number | undefined {
  if (val === null || val === undefined || val === '') return undefined
  const num = Number(val)
  if (!Number.isInteger(num) || num < 1 || num > 65535) return undefined
  return num
}

function applyJsonToTransferExt(data: Record<string, unknown>): void {
  transferExt.memberPrefix = typeof data.memberPrefix === 'string' ? data.memberPrefix : ''
  transferExt.pullEnabled = parseBooleanValue(data.pullEnabled)
  transferExt.dryRun = parseBooleanValue(data.dryRun)
  transferExt.proxyHost = typeof data.proxyHost === 'string' ? data.proxyHost : ''
  transferExt.proxyPort = parsePortValue(data.proxyPort)
  transferExt.proxyUser = typeof data.proxyUser === 'string' ? data.proxyUser : ''
  transferExt.proxyPass = typeof data.proxyPass === 'string' ? data.proxyPass : ''
}

function handleExtConfigInput(val: string): void {
  const result = parseExtConfigJson(val)
  if (!result.ok) {
    extConfigError.value = result.error
    return
  }
  extConfigError.value = ''
  applyJsonToTransferExt(result.data)
}

function patchExtConfigKey(key: keyof TransferExtForm, value: string | number | boolean | undefined): void {
  const result = parseExtConfigJson(form.extConfig)
  if (!result.ok) {
    extConfigError.value = '当前扩展 JSON 语法有误，请先修复 JSON 后再使用快捷表单同步'
    return
  }
  extConfigError.value = ''
  const next: Record<string, unknown> = { ...result.data }
  if (typeof value === 'boolean') {
    next[key] = value
  } else if (typeof value === 'number') {
    if (Number.isInteger(value) && value >= 1 && value <= 65535) {
      next[key] = value
    } else {
      delete next[key]
    }
  } else if (typeof value === 'string') {
    const normalized = key === 'proxyPass' ? value : value.trim()
    if (normalized) {
      next[key] = normalized
    } else {
      delete next[key]
    }
  } else {
    delete next[key]
  }
  form.extConfig = Object.keys(next).length > 0 ? JSON.stringify(next, null, 2) : ''
  formRef.value?.clearValidate('extConfig')
}

function formatExtConfigJson(): void {
  const trimmed = form.extConfig.trim()
  if (!trimmed) {
    extConfigError.value = ''
    ElMessage.info('当前扩展 JSON 为空')
    return
  }
  const result = parseExtConfigJson(trimmed)
  if (!result.ok) {
    extConfigError.value = result.error
    ElMessage.warning(result.error)
    return
  }
  extConfigError.value = ''
  form.extConfig = JSON.stringify(result.data, null, 2)
  applyJsonToTransferExt(result.data)
  formRef.value?.clearValidate('extConfig')
}

const rules: FormRules = {
  providerCode: [{ required: true, message: '请输入厂商编码（如 PG / JILI）', trigger: 'blur' }],
  providerName: [{ required: true, message: '请输入厂商名称', trigger: 'blur' }],
  feeRate: [
    {
      validator: (_rule, value: number, callback) => {
        if (value === undefined || value === null || Number.isNaN(Number(value))) {
          callback(new Error('请输入费率'))
          return
        }
        if (Number(value) < 0 || Number(value) > 1) {
          callback(new Error('费率范围应为 0 ~ 1（如 0.1200）'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }],
  extConfig: [
    {
      validator: (_rule, value: string, callback) => {
        const result = parseExtConfigJson(value || '')
        if (!result.ok) {
          callback(new Error(result.error))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

function extractList(res: GameProviderRecord[] | PageResult<GameProviderRecord>): GameProviderRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

function isActionLoading(providerCode: string, action: ProviderActionType): boolean {
  return actionLoadingMap[providerCode] === action
}

function isOtherActionBusy(providerCode: string, action: ProviderActionType): boolean {
  const current = actionLoadingMap[providerCode]
  return Boolean(current && current !== action)
}

function formatLatencySuffix(res?: ProviderActionResult | null): string {
  if (!res || res.latencyMs === undefined || res.latencyMs === null) return ''
  return `（耗时 ${res.latencyMs}ms）`
}

async function handleSyncGames(row: GameProviderRecord): Promise<void> {
  const code = row.providerCode
  if (actionLoadingMap[code]) return
  actionLoadingMap[code] = 'sync'
  try {
    const res = await syncProviderGames(code)
    const latency = formatLatencySuffix(res)
    if (res?.ok === false) {
      ElMessage.error(`[${code}] 游戏目录同步失败${latency}${res.message ? `：${res.message}` : ''}`)
      return
    }
    const count = res?.syncedCount ?? res?.total ?? res?.updatedCount ?? res?.createdCount
    if (count !== undefined && count !== null) {
      ElMessage.success(
        `[${code}] 游戏目录同步完成，共同步 ${count} 款${latency}${res?.message ? `（${res.message}）` : ''}`
      )
    } else {
      ElMessage.success(`[${code}] ${res?.message || '游戏目录同步完成'}${latency}`)
    }
  } catch {
    // 全局 HTTP 拦截器已统一提示错误
  } finally {
    actionLoadingMap[code] = null
  }
}

async function handlePullOrders(row: GameProviderRecord): Promise<void> {
  const code = row.providerCode
  if (actionLoadingMap[code]) return
  actionLoadingMap[code] = 'pull'
  try {
    const res = await pullProviderOrders(code)
    const latency = formatLatencySuffix(res)
    if (res?.ok === false) {
      ElMessage.error(`[${code}] 注单拉取失败${latency}${res.message ? `：${res.message}` : ''}`)
      return
    }
    const count = res?.pulledCount ?? res?.syncedCount ?? res?.settledCount
    if (count !== undefined && count !== null) {
      ElMessage.success(
        `[${code}] 注单拉取完成，共拉取 ${count} 条${latency}${res?.message ? `（${res.message}）` : ''}`
      )
    } else {
      ElMessage.success(`[${code}] ${res?.message || '注单拉取完成'}${latency}`)
    }
  } catch {
    // 全局 HTTP 拦截器已统一提示错误
  } finally {
    actionLoadingMap[code] = null
  }
}

async function handleTestConnection(row: GameProviderRecord): Promise<void> {
  const code = row.providerCode
  if (actionLoadingMap[code]) return
  actionLoadingMap[code] = 'test'
  try {
    const res = await testProviderConnection(code)
    const latency = formatLatencySuffix(res)
    const isOk = res?.ok !== false && res?.connected !== false
    const detail = res?.message ? `：${res.message}` : ''
    if (isOk) {
      ElMessage.success(`[${code}] 连通性测试成功${latency}${detail}`)
    } else {
      ElMessage.error(`[${code}] 连通性测试未通过${latency}${detail}`)
    }
  } catch {
    // 全局 HTTP 拦截器已统一提示错误
  } finally {
    actionLoadingMap[code] = null
  }
}

async function loadProviders(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchGameProviders({
      keyword: query.keyword.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadProviders()
}

function handleReset(): void {
  query.keyword = ''
  query.status = ''
  void loadProviders()
}

function initExtConfigState(raw?: string | null): void {
  extConfigError.value = ''
  resetTransferExtForm()
  const trimmed = (raw || '').trim()
  if (!trimmed) {
    form.extConfig = ''
    return
  }
  const result = parseExtConfigJson(trimmed)
  if (result.ok) {
    form.extConfig = Object.keys(result.data).length > 0 ? JSON.stringify(result.data, null, 2) : ''
    applyJsonToTransferExt(result.data)
  } else {
    form.extConfig = trimmed
    extConfigError.value = result.error
  }
}

function openCreateDialog(): void {
  dialogMode.value = 'create'
  form.id = ''
  form.providerCode = ''
  form.providerName = ''
  form.walletMode = 'SEAMLESS'
  form.apiGateway = ''
  form.merchantCode = ''
  form.appId = ''
  form.apiSecret = ''
  form.callbackSecret = ''
  form.ipWhitelist = ''
  form.feeRate = 0
  form.sortOrder = 0
  form.status = 1
  form.remark = ''
  initExtConfigState('')
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: GameProviderRecord): void {
  dialogMode.value = 'edit'
  form.id = row.id
  form.providerCode = row.providerCode
  form.providerName = row.providerName
  form.walletMode = row.walletMode || 'SEAMLESS'
  form.apiGateway = row.apiGateway || ''
  form.merchantCode = row.merchantCode || ''
  form.appId = row.appId || ''
  form.apiSecret = row.apiSecret || ''
  form.callbackSecret = row.callbackSecret || ''
  form.ipWhitelist = row.ipWhitelist || ''
  form.feeRate = Number(row.feeRate ?? 0)
  form.sortOrder = row.sortOrder ?? 0
  form.status = row.status ?? 1
  form.remark = row.remark || ''
  initExtConfigState(row.extConfig)
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const payload = {
      providerCode: form.providerCode.trim().toUpperCase(),
      providerName: form.providerName.trim(),
      walletMode: form.walletMode || 'SEAMLESS',
      apiGateway: form.apiGateway.trim() || undefined,
      merchantCode: form.merchantCode.trim() || undefined,
      appId: form.appId.trim() || undefined,
      apiSecret: form.apiSecret.trim() || undefined,
      callbackSecret: form.callbackSecret.trim() || undefined,
      ipWhitelist: form.ipWhitelist.trim() || undefined,
      feeRate: Number(form.feeRate ?? 0),
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status,
      remark: form.remark.trim() || undefined,
      extConfig: form.extConfig.trim()
    }
    if (dialogMode.value === 'create') {
      await createGameProvider(payload)
      ElMessage.success('三方厂商创建成功')
    } else {
      await updateGameProvider(form.id, payload)
      ElMessage.success('三方厂商更新成功')
    }
    dialogVisible.value = false
    await loadProviders()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadProviders()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.keyword"
        placeholder="厂商编码 / 名称"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
        <el-option label="启用" :value="1" />
        <el-option label="停用" :value="0" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button v-perm="'game:provider:save'" type="success" :icon="Plus" @click="openCreateDialog">
        新增厂商
      </el-button>
      <el-button :icon="Document" @click="router.push('/game/third-error-logs')">
        三方故障日志
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="sortOrder" label="排序" width="80" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
      </el-table-column>
      <el-table-column prop="providerCode" label="厂商编码" width="130">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.providerCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="providerName" label="厂商名称" min-width="140" />
      <el-table-column label="钱包模式" width="120" align="center">
        <template #default="{ row }">
          <el-tag :type="row.walletMode === 'TRANSFER' ? 'warning' : 'primary'" size="small" effect="plain">
            {{ row.walletMode === 'TRANSFER' ? '转账钱包' : (row.walletMode === 'SEAMLESS' || !row.walletMode) ? '免转钱包' : row.walletMode }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="apiGateway" label="API 网关" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.apiGateway">{{ row.apiGateway }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="merchantCode" label="商户号" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.merchantCode">{{ row.merchantCode }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="appId" label="App ID" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.appId">{{ row.appId }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="ipWhitelist" label="IP 白名单" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.ipWhitelist">{{ row.ipWhitelist }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column label="抽成费率" width="110" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ row.feeRate ?? 0 }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.remark">{{ row.remark }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="170">
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime || row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="210" fixed="right" align="center">
        <template #default="{ row }">
          <div class="action-grid">
            <el-button
              v-perm="'game:provider:save'"
              type="primary"
              link
              size="small"
              :icon="Edit"
              @click="openEditDialog(row)"
            >
              编辑
            </el-button>
            <el-button
              v-perm="'game:provider:save'"
              type="success"
              link
              size="small"
              :icon="RefreshRight"
              :loading="isActionLoading(row.providerCode, 'sync')"
              :disabled="isOtherActionBusy(row.providerCode, 'sync')"
              @click="handleSyncGames(row)"
            >
              同步目录
            </el-button>
            <el-button
              v-perm="'game:provider:save'"
              type="warning"
              link
              size="small"
              :icon="Download"
              :loading="isActionLoading(row.providerCode, 'pull')"
              :disabled="isOtherActionBusy(row.providerCode, 'pull')"
              @click="handlePullOrders(row)"
            >
              拉取注单
            </el-button>
            <el-button
              v-perm="'game:provider:save'"
              type="info"
              link
              size="small"
              :icon="Connection"
              :loading="isActionLoading(row.providerCode, 'test')"
              :disabled="isOtherActionBusy(row.providerCode, 'test')"
              @click="handleTestConnection(row)"
            >
              测试连通性
            </el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增三方厂商' : '编辑三方厂商'"
      width="680px"
      top="5vh"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="106px" class="provider-dialog-form">
        <el-form-item label="厂商编码" prop="providerCode">
          <el-input
            v-model="form.providerCode"
            :disabled="dialogMode === 'edit'"
            placeholder="如 PG / JILI / SPRIBE"
            clearable
          />
        </el-form-item>
        <el-form-item label="厂商名称" prop="providerName">
          <el-input v-model="form.providerName" placeholder="如 PG Soft" clearable />
        </el-form-item>
        <el-form-item label="钱包模式" prop="walletMode">
          <el-select v-model="form.walletMode" style="width: 100%">
            <el-option
              v-for="item in WALLET_MODE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="API 网关" prop="apiGateway">
          <el-input v-model="form.apiGateway" placeholder="如 https://api.provider.com（可选）" clearable />
        </el-form-item>
        <el-form-item label="商户号" prop="merchantCode">
          <el-input v-model="form.merchantCode" placeholder="厂商分配的商户标识（可选）" clearable />
        </el-form-item>
        <el-form-item label="App ID" prop="appId">
          <el-input v-model="form.appId" placeholder="厂商分配的 App ID（可选）" clearable />
        </el-form-item>
        <el-form-item label="API Secret" prop="apiSecret">
          <el-input
            v-model="form.apiSecret"
            placeholder="出站请求密钥（编辑时保持掩码或留空不覆盖）"
            clearable
          />
        </el-form-item>
        <el-form-item label="回调验签密钥" prop="callbackSecret">
          <el-input
            v-model="form.callbackSecret"
            placeholder="Seamless 回调验签密钥（编辑时保持掩码或留空不覆盖）"
            clearable
          />
          <div class="mt-1 text-xs leading-5 text-slate-500">
            提示：密钥字段已脱敏掩码回显，编辑保存时保持掩码不变或留空将保留原密钥不覆盖。
          </div>
        </el-form-item>
        <el-form-item label="IP 白名单" prop="ipWhitelist">
          <el-input v-model="form.ipWhitelist" placeholder="回调 IP 白名单，多个用英文逗号分隔（可选）" clearable />
        </el-form-item>
        <el-form-item label="抽成费率" prop="feeRate">
          <el-input-number
            v-model="form.feeRate"
            :min="0"
            :max="1"
            :precision="4"
            :step="0.01"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            placeholder="厂商接入或结算说明（可选）"
          />
        </el-form-item>

        <el-divider content-position="left">Transfer 扩展配置（extConfig）</el-divider>

        <div class="ext-quick-panel">
          <div class="ext-panel-title">快捷表单（与下方 extConfig JSON 双向同步）</div>
          <el-row :gutter="12">
            <el-col :span="12">
              <div class="ext-field">
                <span class="ext-label">会员前缀</span>
                <el-input
                  v-model="transferExt.memberPrefix"
                  placeholder="如 gn_（可选）"
                  clearable
                  size="small"
                  @input="(v: string) => patchExtConfigKey('memberPrefix', v)"
                />
              </div>
            </el-col>
            <el-col :span="12">
              <div class="ext-switches">
                <div class="ext-switch-item">
                  <span class="ext-label">定时拉单</span>
                  <el-switch
                    v-model="transferExt.pullEnabled"
                    size="small"
                    @change="(v: string | number | boolean) => patchExtConfigKey('pullEnabled', Boolean(v))"
                  />
                </div>
                <div class="ext-switch-item">
                  <span class="ext-label" title="沙箱/测试环境下不实际执行真实转账">干跑模式</span>
                  <el-switch
                    v-model="transferExt.dryRun"
                    size="small"
                    @change="(v: string | number | boolean) => patchExtConfigKey('dryRun', Boolean(v))"
                  />
                </div>
              </div>
            </el-col>
          </el-row>

          <el-row :gutter="12" class="mt-3">
            <el-col :span="14">
              <div class="ext-field">
                <span class="ext-label">代理主机</span>
                <el-input
                  v-model="transferExt.proxyHost"
                  placeholder="可选 HTTP 代理主机，如 127.0.0.1"
                  clearable
                  size="small"
                  @input="(v: string) => patchExtConfigKey('proxyHost', v)"
                />
              </div>
            </el-col>
            <el-col :span="10">
              <div class="ext-field">
                <span class="ext-label">代理端口</span>
                <el-input-number
                  v-model="transferExt.proxyPort"
                  :min="1"
                  :max="65535"
                  :controls="false"
                  placeholder="如 7890"
                  size="small"
                  style="width: 100%"
                  @change="(v: number | undefined) => patchExtConfigKey('proxyPort', v)"
                />
              </div>
            </el-col>
          </el-row>

          <el-row :gutter="12" class="mt-3">
            <el-col :span="12">
              <div class="ext-field">
                <span class="ext-label">代理账号</span>
                <el-input
                  v-model="transferExt.proxyUser"
                  placeholder="可选"
                  clearable
                  size="small"
                  @input="(v: string) => patchExtConfigKey('proxyUser', v)"
                />
              </div>
            </el-col>
            <el-col :span="12">
              <div class="ext-field">
                <span class="ext-label">代理密码</span>
                <el-input
                  v-model="transferExt.proxyPass"
                  type="password"
                  show-password
                  placeholder="可选"
                  clearable
                  size="small"
                  @input="(v: string) => patchExtConfigKey('proxyPass', v)"
                />
              </div>
            </el-col>
          </el-row>
        </div>

        <el-form-item label="扩展 JSON" prop="extConfig" class="mt-3">
          <div class="w-full">
            <el-input
              v-model="form.extConfig"
              type="textarea"
              :rows="4"
              class="json-textarea"
              placeholder='示例：{"memberPrefix":"gn_","pullEnabled":true,"dryRun":false}'
              @input="handleExtConfigInput"
            />
            <div class="ext-json-footer">
              <span v-if="extConfigError" class="ext-error-text">{{ extConfigError }}</span>
              <span v-else class="ext-hint-text">支持保留厂商自定义扩展键；留空表示清空扩展配置。</span>
              <el-button type="primary" link size="small" @click="formatExtConfigJson">
                格式化 JSON
              </el-button>
            </div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">
          {{ dialogMode === 'create' ? '确认创建' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.muted-text {
  color: var(--el-text-color-secondary);
}

.action-grid {
  display: grid;
  grid-template-columns: repeat(2, auto);
  justify-content: center;
  align-items: center;
  column-gap: 10px;
  row-gap: 4px;
}

.action-grid :deep(.el-button + .el-button) {
  margin-left: 0;
}

.provider-dialog-form {
  max-height: 68vh;
  overflow-y: auto;
  padding-right: 8px;
}

.ext-quick-panel {
  margin-left: 24px;
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background-color: var(--el-fill-color-lighter);
}

.ext-panel-title {
  margin-bottom: 10px;
  font-size: 12px;
  font-weight: 500;
  color: var(--el-text-color-secondary);
}

.ext-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.ext-label {
  font-size: 12px;
  color: var(--el-text-color-regular);
  white-space: nowrap;
}

.ext-switches {
  display: flex;
  align-items: center;
  gap: 16px;
  height: 100%;
  padding-top: 18px;
}

.ext-switch-item {
  display: flex;
  align-items: center;
  gap: 6px;
}

.json-textarea :deep(.el-textarea__inner) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  line-height: 1.5;
}

.ext-json-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
}

.ext-hint-text {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.ext-error-text {
  font-size: 12px;
  color: var(--el-color-danger);
}
</style>
