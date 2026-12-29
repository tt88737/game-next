<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  Connection,
  CopyDocument,
  Delete,
  Download,
  Edit,
  Plus,
  Refresh,
  Search,
  Star
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import Decimal from 'decimal.js'
import {
  checkOpsDomainHealth,
  deleteOpsAppDownload,
  deleteOpsDomain,
  fetchOpsAppDownloads,
  fetchOpsDomains,
  fetchPromoFunnelReport,
  saveOpsAppDownload,
  saveOpsDomain,
  setPrimaryOpsDomain
} from '@/api/ops'
import TrendChartCard from '@/components/TrendChartCard.vue'
import type {
  OpsAppDownloadRecord,
  OpsDomainPoolRecord,
  PageResult,
  PromoFunnelRecord
} from '@/types/api'
import { exportToCsv } from '@/utils/csv'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

type TabKey = 'domains' | 'apk' | 'funnel'

const activeTab = ref<TabKey>('domains')

function unwrapList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function formatDate(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function defaultRange(): [string, string] {
  const end = new Date()
  const start = new Date()
  start.setDate(end.getDate() - 29)
  return [formatDate(start), formatDate(end)]
}

async function copyText(text: string, label = '链接'): Promise<void> {
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(`${label}已复制到剪贴板`)
  } catch {
    const input = document.createElement('textarea')
    input.value = text
    document.body.appendChild(input)
    input.select()
    document.execCommand('copy')
    document.body.removeChild(input)
    ElMessage.success(`${label}已复制到剪贴板`)
  }
}

// ==================== Tab 1: 多域名防封池 ====================
const domainLoading = ref(false)
const domainRows = ref<OpsDomainPoolRecord[]>([])
const checkingMap = reactive<Record<string, boolean>>({})
const domainQuery = reactive({
  domainType: '',
  status: '',
  keyword: ''
})

const domainDialogVisible = ref(false)
const domainSubmitting = ref(false)
const domainIsEdit = ref(false)
const domainFormRef = ref<FormInstance>()

const domainForm = reactive({
  id: null as string | number | null,
  domainUrl: '',
  domainType: 'H5_MAIN',
  channelCode: '',
  status: 'STANDBY',
  isPrimary: 0,
  remark: ''
})

const domainRules: FormRules = {
  domainUrl: [
    { required: true, message: '请输入完整域名地址', trigger: 'blur' },
    {
      pattern: /^https?:\/\/.+/,
      message: '域名地址需以 http:// 或 https:// 开头',
      trigger: 'blur'
    }
  ],
  domainType: [{ required: true, message: '请选择域名类型', trigger: 'change' }],
  status: [{ required: true, message: '请选择域名状态', trigger: 'change' }]
}

function domainTypeLabel(type: string): string {
  const map: Record<string, string> = {
    H5_MAIN: 'H5 主入口',
    LANDING: '投放落地页',
    DOWNLOAD: 'APK 下载域',
    API: 'API 接口域'
  }
  return map[type] || type
}

function domainStatusMeta(status: string): { text: string; type: 'success' | 'warning' | 'danger' | 'info' } {
  if (status === 'ACTIVE') return { text: '启用中', type: 'success' }
  if (status === 'STANDBY') return { text: '备用', type: 'warning' }
  if (status === 'BLOCKED') return { text: '已封禁', type: 'danger' }
  return { text: status || '-', type: 'info' }
}

async function loadDomains(): Promise<void> {
  domainLoading.value = true
  try {
    domainRows.value = unwrapList(
      await fetchOpsDomains({
        domainType: domainQuery.domainType || undefined,
        status: domainQuery.status || undefined,
        keyword: domainQuery.keyword.trim() || undefined
      })
    )
  } finally {
    domainLoading.value = false
  }
}

function resetDomainQuery(): void {
  domainQuery.domainType = ''
  domainQuery.status = ''
  domainQuery.keyword = ''
  void loadDomains()
}

function openCreateDomain(): void {
  domainIsEdit.value = false
  domainForm.id = null
  domainForm.domainUrl = 'https://'
  domainForm.domainType = 'H5_MAIN'
  domainForm.channelCode = ''
  domainForm.status = 'STANDBY'
  domainForm.isPrimary = 0
  domainForm.remark = ''
  domainDialogVisible.value = true
  domainFormRef.value?.clearValidate()
}

function openEditDomain(row: OpsDomainPoolRecord): void {
  domainIsEdit.value = true
  domainForm.id = row.id
  domainForm.domainUrl = row.domainUrl
  domainForm.domainType = row.domainType || 'H5_MAIN'
  domainForm.channelCode = row.channelCode || ''
  domainForm.status = row.status || 'STANDBY'
  domainForm.isPrimary = Number(row.isPrimary ?? 0)
  domainForm.remark = row.remark || ''
  domainDialogVisible.value = true
  domainFormRef.value?.clearValidate()
}

async function submitDomainForm(): Promise<void> {
  if (!domainFormRef.value) return
  const valid = await domainFormRef.value.validate().catch(() => false)
  if (!valid) return
  domainSubmitting.value = true
  try {
    await saveOpsDomain({
      id: domainIsEdit.value && domainForm.id !== null ? domainForm.id : undefined,
      domainUrl: domainForm.domainUrl.trim(),
      domainType: domainForm.domainType,
      channelCode: domainForm.channelCode.trim(),
      status: domainForm.status,
      isPrimary: domainForm.isPrimary,
      remark: domainForm.remark.trim()
    })
    ElMessage.success(domainIsEdit.value ? '域名配置已更新' : '新域名已加入防封池')
    domainDialogVisible.value = false
    await loadDomains()
  } finally {
    domainSubmitting.value = false
  }
}

async function handleSetPrimary(row: OpsDomainPoolRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认将「${row.domainUrl}」设为 ${domainTypeLabel(row.domainType)} 的主域名吗？同类型原主域名将自动切为备用。`,
      '设为主域名确认',
      {
        confirmButtonText: '确认切换',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await setPrimaryOpsDomain(row.id)
    ElMessage.success('已切换为主域名')
    await loadDomains()
  } catch (err) {
    if (err !== 'cancel') return
  }
}

async function handleCheckHealth(row: OpsDomainPoolRecord): Promise<void> {
  const key = String(row.id)
  checkingMap[key] = true
  try {
    const res = await checkOpsDomainHealth(row.id)
    const ok = res?.lastCheckOk === 1 || res?.lastCheckOk === true || res?.ok === true
    if (ok) {
      ElMessage.success(`域名连通正常${res?.latencyMs !== undefined ? `（${res.latencyMs}ms）` : ''}`)
    } else {
      ElMessage.warning(res?.message || '域名健康检测异常，建议尽快切至备用域名')
    }
    await loadDomains()
  } finally {
    checkingMap[key] = false
  }
}

async function handleDeleteDomain(row: OpsDomainPoolRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除域名「${row.domainUrl}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deleteOpsDomain(row.id)
    ElMessage.success('域名已删除')
    await loadDomains()
  } catch (err) {
    if (err !== 'cancel') return
  }
}

// ==================== Tab 2: 渠道 APK 分包 ====================
const apkLoading = ref(false)
const apkLoaded = ref(false)
const apkRows = ref<OpsAppDownloadRecord[]>([])
const apkQuery = reactive({
  channelCode: '',
  platform: '',
  status: '' as number | ''
})

const apkDialogVisible = ref(false)
const apkSubmitting = ref(false)
const apkIsEdit = ref(false)
const apkFormRef = ref<FormInstance>()

const apkForm = reactive({
  id: null as string | number | null,
  channelCode: 'default',
  platform: 'ANDROID',
  versionName: '1.0.0',
  downloadUrl: '',
  forceUpdate: 0,
  releaseNotes: '',
  status: 1
})

const apkRules: FormRules = {
  channelCode: [{ required: true, message: '请输入渠道编码', trigger: 'blur' }],
  platform: [{ required: true, message: '请选择目标平台', trigger: 'change' }],
  versionName: [{ required: true, message: '请输入版本号', trigger: 'blur' }],
  downloadUrl: [
    { required: true, message: '请输入安装包下载地址', trigger: 'blur' },
    {
      pattern: /^https?:\/\/.+/,
      message: '下载地址需以 http:// 或 https:// 开头',
      trigger: 'blur'
    }
  ]
}

const totalDownloads = computed(() =>
  apkRows.value.reduce((acc, row) => acc + Number(row.downloadCount ?? 0), 0)
)

async function loadApks(): Promise<void> {
  apkLoading.value = true
  try {
    apkRows.value = unwrapList(
      await fetchOpsAppDownloads({
        channelCode: apkQuery.channelCode.trim() || undefined,
        platform: apkQuery.platform || undefined,
        status: apkQuery.status === '' ? undefined : apkQuery.status
      })
    )
    apkLoaded.value = true
  } finally {
    apkLoading.value = false
  }
}

function resetApkQuery(): void {
  apkQuery.channelCode = ''
  apkQuery.platform = ''
  apkQuery.status = ''
  void loadApks()
}

function openCreateApk(): void {
  apkIsEdit.value = false
  apkForm.id = null
  apkForm.channelCode = ''
  apkForm.platform = 'ANDROID'
  apkForm.versionName = '1.0.0'
  apkForm.downloadUrl = 'https://'
  apkForm.forceUpdate = 0
  apkForm.releaseNotes = ''
  apkForm.status = 1
  apkDialogVisible.value = true
  apkFormRef.value?.clearValidate()
}

function openEditApk(row: OpsAppDownloadRecord): void {
  apkIsEdit.value = true
  apkForm.id = row.id
  apkForm.channelCode = row.channelCode
  apkForm.platform = row.platform || 'ANDROID'
  apkForm.versionName = row.versionName
  apkForm.downloadUrl = row.downloadUrl
  apkForm.forceUpdate = Number(row.forceUpdate ?? 0)
  apkForm.releaseNotes = row.releaseNotes || ''
  apkForm.status = Number(row.status ?? 1)
  apkDialogVisible.value = true
  apkFormRef.value?.clearValidate()
}

async function submitApkForm(): Promise<void> {
  if (!apkFormRef.value) return
  const valid = await apkFormRef.value.validate().catch(() => false)
  if (!valid) return
  apkSubmitting.value = true
  try {
    await saveOpsAppDownload({
      id: apkIsEdit.value && apkForm.id !== null ? apkForm.id : undefined,
      channelCode: apkForm.channelCode.trim(),
      platform: apkForm.platform,
      versionName: apkForm.versionName.trim(),
      downloadUrl: apkForm.downloadUrl.trim(),
      forceUpdate: apkForm.forceUpdate,
      releaseNotes: apkForm.releaseNotes.trim(),
      status: apkForm.status
    })
    ElMessage.success(apkIsEdit.value ? '渠道 APK 分包已更新' : '渠道 APK 分包已新增')
    apkDialogVisible.value = false
    await loadApks()
  } finally {
    apkSubmitting.value = false
  }
}

async function handleDeleteApk(row: OpsAppDownloadRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除渠道「${row.channelCode}」的 ${row.platform} v${row.versionName} 分包配置吗？`,
      '删除确认',
      {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await deleteOpsAppDownload(row.id)
    ElMessage.success('渠道分包配置已删除')
    await loadApks()
  } catch (err) {
    if (err !== 'cancel') return
  }
}

// ==================== Tab 3: 推广效果转化漏斗 ====================
const funnelLoading = ref(false)
const funnelLoaded = ref(false)
const funnelRows = ref<PromoFunnelRecord[]>([])
const funnelDateRange = ref<[string, string]>(defaultRange())
const funnelChannelCode = ref('')

const funnelSummary = computed(() => {
  let downloads = 0
  let registers = 0
  let firstDeposits = 0
  let repeatDeposits = 0
  let netProfit = new Decimal(0)
  for (const row of funnelRows.value) {
    downloads += Number(row.downloadCount ?? 0)
    registers += Number(row.registerCount ?? 0)
    firstDeposits += Number(row.firstDepositCount ?? row.firstRechargeCount ?? 0)
    repeatDeposits += Number(row.repeatDepositCount ?? row.repeatRechargeCount ?? 0)
    netProfit = netProfit.plus(row.netProfit ?? row.netProfitLoss ?? 0)
  }
  return {
    downloads,
    registers,
    firstDeposits,
    repeatDeposits,
    netProfit: netProfit.toFixed(2),
    netProfitRaw: netProfit
  }
})

const funnelChart = computed(() => ({
  categories: funnelRows.value.map((r) => r.channelName || r.channelCode || '-'),
  series: [
    {
      name: '下载量',
      color: '#2563eb',
      data: funnelRows.value.map((r) => Number(r.downloadCount ?? 0))
    },
    {
      name: '注册人数',
      color: '#10b981',
      data: funnelRows.value.map((r) => Number(r.registerCount ?? 0))
    },
    {
      name: '首充人数',
      color: '#f59e0b',
      data: funnelRows.value.map((r) => Number(r.firstDepositCount ?? r.firstRechargeCount ?? 0))
    },
    {
      name: '复充人数',
      color: '#8b5cf6',
      data: funnelRows.value.map((r) => Number(r.repeatDepositCount ?? r.repeatRechargeCount ?? 0))
    }
  ]
}))

function calcRate(num: number, denom: number): string {
  if (denom <= 0) return '0.00%'
  return `${((num / denom) * 100).toFixed(2)}%`
}

async function loadFunnel(): Promise<void> {
  funnelLoading.value = true
  try {
    const [startDate, endDate] = funnelDateRange.value || ['', '']
    funnelRows.value = unwrapList(
      await fetchPromoFunnelReport({
        startDate: startDate || undefined,
        endDate: endDate || undefined,
        channelCode: funnelChannelCode.value.trim() || undefined
      })
    )
    funnelLoaded.value = true
  } finally {
    funnelLoading.value = false
  }
}

function resetFunnel(): void {
  funnelDateRange.value = defaultRange()
  funnelChannelCode.value = ''
  void loadFunnel()
}

function handleExportFunnelCsv(): void {
  if (funnelRows.value.length === 0) {
    ElMessage.warning('暂无可导出的转化漏斗数据')
    return
  }
  exportToCsv(
    `promo-funnel-${funnelDateRange.value?.[0] || 'all'}_${funnelDateRange.value?.[1] || 'all'}.csv`,
    [
      '渠道编码',
      '渠道名称',
      '下载量',
      '注册人数',
      '下载->注册率',
      '首充人数',
      '注册->首充率',
      '复充人数',
      '首充->复充率',
      '充值总额',
      '净盈亏'
    ],
    funnelRows.value.map((r) => {
      const dl = Number(r.downloadCount ?? 0)
      const reg = Number(r.registerCount ?? 0)
      const fd = Number(r.firstDepositCount ?? r.firstRechargeCount ?? 0)
      const rd = Number(r.repeatDepositCount ?? r.repeatRechargeCount ?? 0)
      return [
        r.channelCode,
        r.channelName || '-',
        dl,
        reg,
        calcRate(reg, dl),
        fd,
        calcRate(fd, reg),
        rd,
        calcRate(rd, fd),
        formatAmount(r.rechargeAmount ?? r.totalRecharge),
        formatAmount(r.netProfit ?? r.netProfitLoss)
      ]
    })
  )
  ElMessage.success('推广效果转化漏斗 CSV 导出成功')
}

watch(activeTab, (tab) => {
  if (tab === 'apk' && !apkLoaded.value) void loadApks()
  if (tab === 'funnel' && !funnelLoaded.value) void loadFunnel()
})

onMounted(() => {
  void loadDomains()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <!-- Tab 1: 多域名防封池 -->
      <el-tab-pane label="多域名防封池" name="domains">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-input
              v-model="domainQuery.keyword"
              placeholder="域名地址 / 渠道码"
              clearable
              style="width: 210px"
              @keyup.enter="loadDomains"
            />
            <el-select
              v-model="domainQuery.domainType"
              placeholder="域名类型"
              clearable
              style="width: 140px"
              @change="loadDomains"
            >
              <el-option label="H5 主入口" value="H5_MAIN" />
              <el-option label="投放落地页" value="LANDING" />
              <el-option label="APK 下载域" value="DOWNLOAD" />
              <el-option label="API 接口域" value="API" />
            </el-select>
            <el-select
              v-model="domainQuery.status"
              placeholder="状态"
              clearable
              style="width: 120px"
              @change="loadDomains"
            >
              <el-option label="启用中" value="ACTIVE" />
              <el-option label="备用" value="STANDBY" />
              <el-option label="已封禁" value="BLOCKED" />
            </el-select>
            <el-button type="primary" :icon="Search" :loading="domainLoading" @click="loadDomains">
              查询
            </el-button>
            <el-button :icon="Refresh" @click="resetDomainQuery">重置</el-button>
          </div>
          <el-button
            v-perm="'ops:promo:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateDomain"
          >
            新增域名
          </el-button>
        </div>

        <el-table v-loading="domainLoading" :data="domainRows" border stripe>
          <template #empty><el-empty description="暂无防封域名配置" /></template>
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column label="域名地址" min-width="230" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="flex items-center gap-2">
                <el-tag v-if="row.isPrimary === 1" type="warning" size="small" effect="dark">
                  主域名
                </el-tag>
                <span class="font-medium">{{ row.domainUrl }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="120" align="center">
            <template #default="{ row }">
              <el-tag type="info" effect="plain">{{ domainTypeLabel(row.domainType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="关联渠道" width="120">
            <template #default="{ row }">{{ row.channelCode || '通用' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="95" align="center">
            <template #default="{ row }">
              <el-tag :type="domainStatusMeta(row.status).type">
                {{ domainStatusMeta(row.status).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="健康检测" width="175" align="center">
            <template #default="{ row }">
              <div class="flex flex-col items-center gap-0.5">
                <el-tag
                  v-if="row.lastCheckOk === 1"
                  type="success"
                  size="small"
                  effect="plain"
                >
                  连通正常
                </el-tag>
                <el-tag
                  v-else-if="row.lastCheckOk === 0"
                  type="danger"
                  size="small"
                  effect="plain"
                >
                  检测异常
                </el-tag>
                <el-tag v-else type="info" size="small" effect="plain">未检测</el-tag>
                <span v-if="row.lastCheckTime" class="text-[11px] text-slate-400">
                  {{ formatDateTime(row.lastCheckTime) }}
                </span>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ row.remark || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="275" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.isPrimary !== 1"
                v-perm="'ops:promo:save'"
                link
                type="warning"
                :icon="Star"
                @click="handleSetPrimary(row)"
              >
                设为主域
              </el-button>
              <el-button
                v-perm="'ops:promo:save'"
                link
                type="success"
                :icon="Connection"
                :loading="Boolean(checkingMap[String(row.id)])"
                @click="handleCheckHealth(row)"
              >
                检测
              </el-button>
              <el-button
                v-perm="'ops:promo:save'"
                link
                type="primary"
                :icon="Edit"
                @click="openEditDomain(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'ops:promo:save'"
                link
                type="danger"
                :icon="Delete"
                @click="handleDeleteDomain(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 2: 渠道 APK 分包 -->
      <el-tab-pane label="渠道 APK 分包" name="apk">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-input
              v-model="apkQuery.channelCode"
              placeholder="渠道编码"
              clearable
              style="width: 180px"
              @keyup.enter="loadApks"
            />
            <el-select
              v-model="apkQuery.platform"
              placeholder="目标平台"
              clearable
              style="width: 130px"
              @change="loadApks"
            >
              <el-option label="Android APK" value="ANDROID" />
              <el-option label="iOS" value="IOS" />
              <el-option label="PWA" value="PWA" />
            </el-select>
            <el-select
              v-model="apkQuery.status"
              placeholder="状态"
              clearable
              style="width: 110px"
              @change="loadApks"
            >
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
            <el-button type="primary" :icon="Search" :loading="apkLoading" @click="loadApks">
              查询
            </el-button>
            <el-button :icon="Refresh" @click="resetApkQuery">重置</el-button>
          </div>
          <div class="flex items-center gap-3">
            <el-tag type="success" effect="plain">累计下载：{{ totalDownloads }} 次</el-tag>
            <el-button
              v-perm="'ops:promo:save'"
              type="primary"
              :icon="Plus"
              @click="openCreateApk"
            >
              新增分包
            </el-button>
          </div>
        </div>

        <el-table v-loading="apkLoading" :data="apkRows" border stripe>
          <template #empty><el-empty description="暂无渠道 APK 分包配置" /></template>
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column label="渠道编码" width="130">
            <template #default="{ row }">
              <el-tag type="info" effect="plain">{{ row.channelCode }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="平台" width="105" align="center">
            <template #default="{ row }">
              <el-tag :type="row.platform === 'ANDROID' ? 'success' : row.platform === 'IOS' ? 'primary' : 'warning'">
                {{ row.platform }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="versionName" label="版本号" width="100" align="center" />
          <el-table-column label="下载地址" min-width="240" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="flex items-center gap-1">
                <span class="truncate">{{ row.downloadUrl }}</span>
                <el-button
                  link
                  type="primary"
                  :icon="CopyDocument"
                  @click="copyText(row.downloadUrl, '下载地址')"
                />
              </div>
            </template>
          </el-table-column>
          <el-table-column label="累计下载量" width="120" align="right">
            <template #default="{ row }">
              <span class="font-bold text-blue-600 tabular-nums">
                {{ Number(row.downloadCount ?? 0).toLocaleString('zh-CN') }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="强更" width="80" align="center">
            <template #default="{ row }">
              <el-tag :type="row.forceUpdate === 1 ? 'danger' : 'info'" size="small">
                {{ row.forceUpdate === 1 ? '是' : '否' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="85" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'ops:promo:save'"
                link
                type="primary"
                :icon="Edit"
                @click="openEditApk(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'ops:promo:save'"
                link
                type="danger"
                :icon="Delete"
                @click="handleDeleteApk(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 3: 推广效果转化漏斗 -->
      <el-tab-pane label="推广效果转化漏斗" name="funnel">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-date-picker
              v-model="funnelDateRange"
              type="daterange"
              range-separator="至"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              value-format="YYYY-MM-DD"
              :clearable="false"
              style="width: 280px"
            />
            <el-input
              v-model="funnelChannelCode"
              placeholder="渠道编码（选填）"
              clearable
              style="width: 180px"
              @keyup.enter="loadFunnel"
            />
            <el-button type="primary" :icon="Search" :loading="funnelLoading" @click="loadFunnel">
              查询
            </el-button>
            <el-button :icon="Refresh" @click="resetFunnel">重置近30天</el-button>
          </div>
          <el-button
            type="success"
            :icon="Download"
            :disabled="funnelRows.length === 0"
            @click="handleExportFunnelCsv"
          >
            导出 CSV
          </el-button>
        </div>

        <div class="grid grid-cols-2 gap-3 lg:grid-cols-5" style="margin-bottom: 14px">
          <div class="kpi-box">
            <div class="kpi-label">累计下载量</div>
            <div class="kpi-val text-blue-600">{{ funnelSummary.downloads }}</div>
          </div>
          <div class="kpi-box">
            <div class="kpi-label">新增注册</div>
            <div class="kpi-val text-emerald-600">{{ funnelSummary.registers }}</div>
          </div>
          <div class="kpi-box">
            <div class="kpi-label">首充人数</div>
            <div class="kpi-val text-amber-600">{{ funnelSummary.firstDeposits }}</div>
          </div>
          <div class="kpi-box">
            <div class="kpi-label">复充人数</div>
            <div class="kpi-val text-indigo-600">{{ funnelSummary.repeatDeposits }}</div>
          </div>
          <div class="kpi-box">
            <div class="kpi-label">平台净盈亏</div>
            <div
              class="kpi-val"
              :class="funnelSummary.netProfitRaw.gte(0) ? 'amount-positive' : 'amount-negative'"
            >
              {{ funnelSummary.netProfit }}
            </div>
          </div>
        </div>

        <TrendChartCard
          title="各渠道推广转化漏斗对比"
          subtitle="直观对比下载 -> 注册 -> 首充 -> 复充全链路转化"
          type="bar"
          :loading="funnelLoading"
          :categories="funnelChart.categories"
          :series="funnelChart.series"
          :value-formatter="(v) => `${Math.round(v)} 人/次`"
          empty-text="当前区间暂无渠道推广转化数据"
        />

        <el-table v-loading="funnelLoading" :data="funnelRows" border stripe>
          <template #empty><el-empty description="暂无推广转化漏斗数据" /></template>
          <el-table-column label="渠道编码" width="130" fixed="left">
            <template #default="{ row }">
              <el-tag type="info" effect="plain">{{ row.channelCode }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="渠道名称" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ row.channelName || '-' }}</template>
          </el-table-column>
          <el-table-column label="下载量" width="100" align="right">
            <template #default="{ row }">{{ row.downloadCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="注册人数" width="100" align="right">
            <template #default="{ row }">{{ row.registerCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="下载->注册" width="110" align="right">
            <template #default="{ row }">
              {{ calcRate(Number(row.registerCount ?? 0), Number(row.downloadCount ?? 0)) }}
            </template>
          </el-table-column>
          <el-table-column label="首充人数" width="100" align="right">
            <template #default="{ row }">
              {{ row.firstDepositCount ?? row.firstRechargeCount ?? 0 }}
            </template>
          </el-table-column>
          <el-table-column label="注册->首充" width="110" align="right">
            <template #default="{ row }">
              {{
                calcRate(
                  Number(row.firstDepositCount ?? row.firstRechargeCount ?? 0),
                  Number(row.registerCount ?? 0)
                )
              }}
            </template>
          </el-table-column>
          <el-table-column label="复充人数" width="100" align="right">
            <template #default="{ row }">
              {{ row.repeatDepositCount ?? row.repeatRechargeCount ?? 0 }}
            </template>
          </el-table-column>
          <el-table-column label="充值总额" min-width="125" align="right">
            <template #default="{ row }">
              <span class="amount-positive">
                {{ formatAmount(row.rechargeAmount ?? row.totalRecharge) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="平台净盈亏" min-width="125" align="right">
            <template #default="{ row }">
              <span
                :class="Number(row.netProfit ?? row.netProfitLoss ?? 0) >= 0 ? 'amount-positive' : 'amount-negative'"
              >
                {{ formatAmount(row.netProfit ?? row.netProfitLoss) }}
              </span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 域名新增/编辑弹窗 -->
    <el-dialog
      v-model="domainDialogVisible"
      :title="domainIsEdit ? '编辑防封域名' : '新增防封域名'"
      width="540px"
      destroy-on-close
    >
      <el-form ref="domainFormRef" :model="domainForm" :rules="domainRules" label-width="100px">
        <el-form-item label="域名地址" prop="domainUrl">
          <el-input v-model="domainForm.domainUrl" placeholder="https://example.com" />
        </el-form-item>
        <el-form-item label="域名类型" prop="domainType">
          <el-select v-model="domainForm.domainType" style="width: 100%">
            <el-option label="H5 主入口 (H5_MAIN)" value="H5_MAIN" />
            <el-option label="投放落地页 (LANDING)" value="LANDING" />
            <el-option label="APK 下载域 (DOWNLOAD)" value="DOWNLOAD" />
            <el-option label="API 接口域 (API)" value="API" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联渠道">
          <el-input v-model="domainForm.channelCode" placeholder="留空表示全站通用" />
        </el-form-item>
        <el-form-item label="域名状态" prop="status">
          <el-radio-group v-model="domainForm.status">
            <el-radio value="ACTIVE">启用中</el-radio>
            <el-radio value="STANDBY">备用</el-radio>
            <el-radio value="BLOCKED">已封禁</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="设为主域">
          <el-switch v-model="domainForm.isPrimary" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="domainForm.remark" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="domainDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="domainSubmitting" @click="submitDomainForm">
          保存
        </el-button>
      </template>
    </el-dialog>

    <!-- APK 分包新增/编辑弹窗 -->
    <el-dialog
      v-model="apkDialogVisible"
      :title="apkIsEdit ? '编辑渠道 APK 分包' : '新增渠道 APK 分包'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="apkFormRef" :model="apkForm" :rules="apkRules" label-width="105px">
        <el-form-item label="渠道编码" prop="channelCode">
          <el-input v-model="apkForm.channelCode" placeholder="例如：default / fb_01" />
        </el-form-item>
        <el-form-item label="目标平台" prop="platform">
          <el-radio-group v-model="apkForm.platform">
            <el-radio value="ANDROID">Android</el-radio>
            <el-radio value="IOS">iOS</el-radio>
            <el-radio value="PWA">PWA</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="版本号" prop="versionName">
          <el-input v-model="apkForm.versionName" placeholder="例如：1.2.0" />
        </el-form-item>
        <el-form-item label="下载地址" prop="downloadUrl">
          <el-input v-model="apkForm.downloadUrl" placeholder="https://cdn.example.com/app.apk" />
        </el-form-item>
        <el-form-item label="强制更新">
          <el-switch v-model="apkForm.forceUpdate" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="更新说明">
          <el-input
            v-model="apkForm.releaseNotes"
            type="textarea"
            :rows="3"
            placeholder="请输入版本更新日志"
          />
        </el-form-item>
        <el-form-item label="启停状态">
          <el-radio-group v-model="apkForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="apkDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="apkSubmitting" @click="submitApkForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.kpi-box {
  padding: 12px 14px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  background-color: #f8fafc;
}

.kpi-label {
  font-size: 12px;
  color: #64748b;
}

.kpi-val {
  margin-top: 4px;
  font-size: 20px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
</style>
