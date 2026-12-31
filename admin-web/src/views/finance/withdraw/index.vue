<script setup lang="ts">
import { onActivated, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Check, Close, CopyDocument, Download, Lock, Refresh, Search, Setting, Unlock, View } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveWithdrawOrder,
  batchWithdrawAction,
  fetchAutoWithdrawConfig,
  fetchWithdrawPage,
  lockWithdrawOrder,
  rejectWithdrawOrder,
  unlockWithdrawOrder,
  updateAutoWithdrawConfig
} from '@/api/finance'
import BatchResultDialog from '@/components/BatchResultDialog.vue'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import { useAuthStore } from '@/stores/auth'
import { usePendingTodosStore } from '@/stores/pendingTodos'
import { useSiteBrandStore } from '@/stores/siteBrand'
import type { AutoWithdrawConfig, BatchActionResultVO, WithdrawOrder } from '@/types/api'
import { getTimezoneBadge } from '@/utils/datetime'
import { downloadCsvWithAuth } from '@/utils/download'
import {
  extractPageList,
  formatAmount,
  formatDateTime,
  parseBankSnapshot,
  type BankSnapshot
} from '@/utils/format'

defineOptions({ name: 'FinanceWithdraw' })

const route = useRoute()
const authStore = useAuthStore()
const pendingTodosStore = usePendingTodosStore()
const siteBrandStore = useSiteBrandStore()
const loading = ref(false)
const exporting = ref(false)
const batchLoading = ref(false)
const actionId = ref<string | number | null>(null)
const tableData = ref<WithdrawOrder[]>([])
const total = ref(0)
const selectedRows = ref<WithdrawOrder[]>([])
const batchResultVisible = ref(false)
const batchResult = ref<BatchActionResultVO | null>(null)

// 会员全景抽屉
const memberDrawerVisible = ref(false)
const drawerUserId = ref<string | number | null>(null)
const drawerAccount = ref('')

function openMemberDrawer(row: WithdrawOrder): void {
  drawerUserId.value = row.userId ?? null
  drawerAccount.value = row.memberAccount || ''
  memberDrawerVisible.value = true
}

async function copyText(text: string | undefined | null, label = '内容'): Promise<void> {
  const val = (text ?? '').trim()
  if (!val) return
  try {
    if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
      await navigator.clipboard.writeText(val)
    } else {
      const textarea = document.createElement('textarea')
      textarea.value = val
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.focus()
      textarea.select()
      const ok = document.execCommand('copy')
      document.body.removeChild(textarea)
      if (!ok) throw new Error('execCommand copy failed')
    }
    ElMessage.success(`已复制${label}`)
  } catch {
    ElMessage.warning(`复制${label}失败，请手动选中复制`)
  }
}

async function copyOrderNo(orderNo?: string): Promise<void> {
  await copyText(orderNo, '单号')
}

interface AccountDetailField {
  key: string
  label: string
  value: string
  mono?: boolean
}

const accountDialogVisible = ref(false)
const activeWithdrawRow = ref<WithdrawOrder | null>(null)

function getSnapshot(row: WithdrawOrder): BankSnapshot | null {
  return row.bankSnapshot ?? parseBankSnapshot(row.bankSnapshotJson)
}

function resolveChannelCode(snap: BankSnapshot | null): string {
  const raw = (snap?.accountType || '').trim().toUpperCase()
  if (raw === 'PIX') return 'PIX'
  if (raw === 'UPI') return 'UPI'
  if (raw === 'GCASH') return 'GCASH'
  if (raw === 'PAYMAYA') return 'PAYMAYA'
  if (raw === 'USDT' || raw === 'USDT_TRC20') return 'USDT'
  if (raw === 'BANK' || raw === 'BANK_CARD') return 'BANK_CARD'
  // 兼容未显式填写 accountType 的历史快照
  if (snap?.pixKeyType || snap?.taxId) return 'PIX'
  if (snap?.walletAccount?.includes('@')) return 'UPI'
  if (snap?.network) return 'USDT'
  return raw || 'BANK_CARD'
}

function channelTagMeta(row: WithdrawOrder): { label: string; type: 'warning' | 'success' | 'danger' | 'primary' | 'info' } {
  const snap = getSnapshot(row)
  const code = resolveChannelCode(snap)
  if (code === 'PIX') return { label: 'PIX', type: 'success' }
  if (code === 'UPI') return { label: 'UPI', type: 'warning' }
  if (code === 'GCASH') return { label: 'GCash', type: 'primary' }
  if (code === 'PAYMAYA') return { label: 'PayMaya', type: 'primary' }
  if (code === 'USDT') {
    const net = (snap?.network || 'TRC20').toUpperCase()
    return { label: `USDT (${net})`, type: 'info' }
  }
  if (code === 'EWALLET') return { label: '电子钱包', type: 'primary' }
  return { label: '银行卡', type: 'info' }
}

function getAccountDetailFields(row: WithdrawOrder): AccountDetailField[] {
  const snap = getSnapshot(row)
  if (!snap) return []
  const code = resolveChannelCode(snap)
  const fields: AccountDetailField[] = []
  const pushIf = (key: string, label: string, value?: string | null, mono = false): void => {
    const trimmed = (value || '').trim()
    if (trimmed) fields.push({ key, label, value: trimmed, mono })
  }

  if (code === 'PIX') {
    pushIf('accountName', '收款人姓名', snap.accountName)
    pushIf('pixKeyType', 'PIX Key 类型', snap.pixKeyType, true)
    pushIf('taxId', '税号 (CPF)', snap.taxId, true)
    pushIf('walletAccount', 'PIX 账号', snap.walletAccount || snap.cardNo, true)
    pushIf('bankName', '机构/银行名称', snap.bankName)
  } else if (code === 'UPI') {
    pushIf('accountName', '收款人姓名', snap.accountName)
    pushIf('walletAccount', 'UPI VPA', snap.walletAccount || snap.cardNo, true)
    pushIf('ifscCode', 'IFSC 代码', snap.ifscCode, true)
    pushIf('bankName', '银行名称', snap.bankName)
  } else if (code === 'GCASH' || code === 'PAYMAYA') {
    pushIf('accountName', '收款人姓名', snap.accountName)
    pushIf('walletAccount', `${code === 'GCASH' ? 'GCash' : 'PayMaya'} 账号`, snap.walletAccount || snap.cardNo, true)
    pushIf('bankName', '钱包渠道', snap.bankName)
  } else if (code === 'USDT') {
    pushIf('network', '链路网络', snap.network || 'TRC20', true)
    pushIf('address', '钱包地址', snap.cardNo || snap.walletAccount, true)
    pushIf('accountName', '地址备注/姓名', snap.accountName)
  } else {
    pushIf('bankName', '银行名称', snap.bankName)
    pushIf('accountName', '开户姓名', snap.accountName)
    pushIf('cardNo', '银行卡号', snap.cardNo, true)
    pushIf('ifscCode', 'IFSC 代码', snap.ifscCode, true)
    pushIf('walletAccount', '钱包账号', snap.walletAccount, true)
    pushIf('pixKeyType', 'PIX Key 类型', snap.pixKeyType, true)
    pushIf('taxId', '税号 (CPF)', snap.taxId, true)
  }
  return fields
}

function getAccountSummaryLines(row: WithdrawOrder): string[] {
  const snap = getSnapshot(row)
  if (!snap) return row.bankSnapshotJson ? [row.bankSnapshotJson] : ['-']
  const code = resolveChannelCode(snap)
  if (code === 'PIX') {
    return [
      [snap.pixKeyType ? `KeyType: ${snap.pixKeyType}` : '', snap.taxId ? `CPF: ${snap.taxId}` : '']
        .filter(Boolean)
        .join(' · '),
      snap.walletAccount || snap.cardNo ? `Account: ${snap.walletAccount || snap.cardNo}` : '',
      snap.accountName || ''
    ].filter(Boolean)
  }
  if (code === 'UPI') {
    return [
      snap.walletAccount || snap.cardNo ? `VPA: ${snap.walletAccount || snap.cardNo}` : '',
      snap.ifscCode ? `IFSC: ${snap.ifscCode}` : '',
      snap.accountName || ''
    ].filter(Boolean)
  }
  if (code === 'GCASH' || code === 'PAYMAYA') {
    return [
      snap.walletAccount || snap.cardNo || '-',
      snap.accountName || ''
    ].filter(Boolean)
  }
  if (code === 'USDT') {
    return [snap.cardNo || snap.walletAccount || '-'].filter(Boolean)
  }
  return [
    [snap.bankName, snap.accountName].filter(Boolean).join(' / '),
    snap.cardNo || '',
    snap.ifscCode ? `IFSC: ${snap.ifscCode}` : ''
  ].filter(Boolean)
}

function openAccountDetail(row: WithdrawOrder): void {
  activeWithdrawRow.value = row
  accountDialogVisible.value = true
}

async function copyAllAccountFields(row: WithdrawOrder): Promise<void> {
  const lines = [
    `提现单号: ${row.orderNo}`,
    `收款通道: ${channelTagMeta(row).label}`,
    ...getAccountDetailFields(row).map((f) => `${f.label}: ${f.value}`)
  ]
  await copyText(lines.join('\n'), '全部打款信息')
}

// 自动出款规则配置
const autoConfigLoading = ref(false)
const autoConfigSaving = ref(false)
const autoConfigDialogVisible = ref(false)
const autoConfig = reactive<AutoWithdrawConfig>({
  enabled: false,
  maxAmount: 100
})
const autoConfigForm = reactive({
  enabled: false,
  maxAmount: 100
})

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  orderNo: '',
  memberKeyword: '',
  status: '' as number | ''
})

function statusLabel(status: number): { text: string; type: 'warning' | 'success' | 'danger' | 'primary' | 'info' } {
  if (status === 0) return { text: '待审核', type: 'warning' }
  if (status === 1) return { text: '已通过', type: 'success' }
  if (status === 2) return { text: '已驳回', type: 'danger' }
  if (status === 3) return { text: '出款中', type: 'primary' }
  if (status === 4) return { text: '出款成功', type: 'success' }
  if (status === 5) return { text: '出款失败', type: 'danger' }
  return { text: `状态(${status})`, type: 'info' }
}

async function loadOrders(): Promise<void> {
  loading.value = true
  try {
    const keyword = query.memberKeyword.trim()
    const isNumeric = /^\d+$/.test(keyword)
    const res = await fetchWithdrawPage({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      orderNo: query.orderNo.trim() || undefined,
      userId: keyword && isNumeric ? keyword : undefined,
      account: keyword && !isNumeric ? keyword : undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadOrders()
}

function handleReset(): void {
  query.orderNo = ''
  query.memberKeyword = ''
  query.status = ''
  query.pageNo = 1
  void loadOrders()
}

function isOrderLocked(row: WithdrawOrder): boolean {
  return Boolean(row.lockAdminId || row.lockAdminName)
}

function isLockedByOther(row: WithdrawOrder): boolean {
  if (!isOrderLocked(row)) return false
  const currentUser = authStore.userInfo
  if (!currentUser) return false
  if (row.lockAdminId !== null && row.lockAdminId !== undefined && currentUser.id !== undefined) {
    return String(row.lockAdminId) !== String(currentUser.id)
  }
  const selfNames = [currentUser.nickname, currentUser.username].filter(Boolean)
  if (row.lockAdminName && selfNames.length > 0) {
    return !selfNames.includes(row.lockAdminName)
  }
  return false
}

function getLockHintText(row: WithdrawOrder): string {
  if (!isOrderLocked(row)) return ''
  if (isLockedByOther(row)) {
    return `（当前由 ${row.lockAdminName || '其他管理员'} 锁定，请先解锁后再审核）`
  }
  return '（已由您锁定）'
}

async function loadAutoConfig(): Promise<void> {
  autoConfigLoading.value = true
  try {
    const res = await fetchAutoWithdrawConfig()
    autoConfig.enabled = Boolean(res?.enabled)
    const parsedMax = Number(res?.maxAmount ?? 100)
    autoConfig.maxAmount = Number.isFinite(parsedMax) ? parsedMax : 100
  } catch {
    // 忽略配置拉取失败，保持默认值
  } finally {
    autoConfigLoading.value = false
  }
}

function openAutoConfigDialog(): void {
  autoConfigForm.enabled = autoConfig.enabled
  const parsedMax = Number(autoConfig.maxAmount)
  autoConfigForm.maxAmount = Number.isFinite(parsedMax) ? parsedMax : 100
  autoConfigDialogVisible.value = true
}

async function handleSaveAutoConfig(): Promise<void> {
  autoConfigSaving.value = true
  try {
    await updateAutoWithdrawConfig({
      enabled: autoConfigForm.enabled,
      maxAmount: autoConfigForm.maxAmount
    })
    ElMessage.success('自动出款规则已更新')
    autoConfigDialogVisible.value = false
    await loadAutoConfig()
  } finally {
    autoConfigSaving.value = false
  }
}

async function handleLock(row: WithdrawOrder): Promise<void> {
  actionId.value = row.id
  try {
    await lockWithdrawOrder(row.id)
    ElMessage.success(`提现单【${row.orderNo}】已锁单`)
    await loadOrders()
  } finally {
    actionId.value = null
  }
}

async function handleUnlock(row: WithdrawOrder): Promise<void> {
  if (isLockedByOther(row)) {
    try {
      await ElMessageBox.confirm(
        `该提现单当前由【${row.lockAdminName || '其他管理员'}】锁定，确认强制解锁吗？`,
        '解锁确认',
        { confirmButtonText: '确认解锁', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
  }
  actionId.value = row.id
  try {
    await unlockWithdrawOrder(row.id)
    ElMessage.success(`提现单【${row.orderNo}】已解锁`)
    await loadOrders()
  } finally {
    actionId.value = null
  }
}

async function handleApprove(row: WithdrawOrder): Promise<void> {
  if (isLockedByOther(row)) {
    ElMessage.warning(`该订单已被 ${row.lockAdminName || '其他管理员'} 锁定，请先解锁后再审核`)
    return
  }
  const lockHint = getLockHintText(row)
  try {
    await ElMessageBox.confirm(
      `确认审核通过提现单【${row.orderNo}】（金额 ${formatAmount(row.amount, 4)}）并核销冻结余额吗？${lockHint}`,
      '提现审核通过',
      { confirmButtonText: '确认通过', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  actionId.value = row.id
  try {
    await approveWithdrawOrder(row.id, { remark: '后台审核出款通过' })
    ElMessage.success('提现订单已审核通过')
    await loadOrders()
    void pendingTodosStore.refreshOnce()
  } finally {
    actionId.value = null
  }
}

function isRiskWatch(row: WithdrawOrder): boolean {
  return String(row.riskStatus || '').trim().toUpperCase() === 'WATCH'
}

async function handleExportCsv(): Promise<void> {
  exporting.value = true
  try {
    const keyword = query.memberKeyword.trim()
    const isNumeric = /^\d+$/.test(keyword)
    await downloadCsvWithAuth(
      '/admin/finance/withdraw/export',
      {
        orderNo: query.orderNo.trim() || undefined,
        userId: keyword && isNumeric ? keyword : undefined,
        account: keyword && !isNumeric ? keyword : undefined,
        status: query.status === '' ? undefined : query.status
      },
      'withdraw-orders.csv'
    )
  } finally {
    exporting.value = false
  }
}

function handleSelectionChange(rows: WithdrawOrder[]): void {
  selectedRows.value = rows
}

/**
 * 安全红线：提现仅允许批量标记观察 / 取消观察 / 驳回，严禁批量通过或批量打款
 */
async function handleBatchAction(action: 'WATCH' | 'UNWATCH' | 'REJECT'): Promise<void> {
  const ids = selectedRows.value.map((r) => r.id)
  if (ids.length === 0) {
    ElMessage.warning('请先勾选要操作的提现订单')
    return
  }

  let remark = ''
  if (action === 'WATCH') {
    try {
      const { value } = await ElMessageBox.prompt(
        `请输入批量标记观察的原因（${ids.length} 笔提现单，可选）：`,
        '批量标记风险观察',
        {
          confirmButtonText: '确认标记',
          cancelButtonText: '取消',
          inputPlaceholder: '例如：同设备多账号，待人工复核'
        }
      )
      remark = (value || '').trim()
    } catch {
      return
    }
  } else if (action === 'UNWATCH') {
    try {
      await ElMessageBox.confirm(
        `确认取消所选 ${ids.length} 笔提现订单的风险观察标记吗？`,
        '批量取消观察',
        { confirmButtonText: '确认取消', cancelButtonText: '取消', type: 'info' }
      )
    } catch {
      return
    }
  } else {
    try {
      const { value } = await ElMessageBox.prompt(
        `请输入批量驳回所选 ${ids.length} 笔提现订单的原因（必填，驳回后冻结资金将退回）：`,
        '批量驳回提现',
        {
          confirmButtonText: '确认驳回',
          cancelButtonText: '取消',
          inputPlaceholder: '例如：风控异常 / 收款账户核验不通过',
          inputValidator: (val) => (val && val.trim().length > 0 ? true : '驳回原因不能为空')
        }
      )
      remark = value.trim()
    } catch {
      return
    }
  }

  batchLoading.value = true
  try {
    batchResult.value = await batchWithdrawAction({
      ids,
      action,
      remark: remark || undefined
    })
    batchResultVisible.value = true
    selectedRows.value = []
    await loadOrders()
    void pendingTodosStore.refreshOnce()
  } finally {
    batchLoading.value = false
  }
}

async function handleReject(row: WithdrawOrder): Promise<void> {
  if (isLockedByOther(row)) {
    ElMessage.warning(`该订单已被 ${row.lockAdminName || '其他管理员'} 锁定，请先解锁后再审核`)
    return
  }
  const lockHint = getLockHintText(row)
  try {
    const { value } = await ElMessageBox.prompt(
      `请输入驳回提现单【${row.orderNo}】的原因（驳回后冻结金额将退回会员可用余额）${lockHint}：`,
      '提现审核驳回',
      {
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：收款卡号信息有误',
        inputValidator: (val) => (val && val.trim().length > 0 ? true : '驳回原因不能为空')
      }
    )
    actionId.value = row.id
    await rejectWithdrawOrder(row.id, { remark: value.trim() })
    ElMessage.success('提现订单已驳回并退回冻结金额')
    await loadOrders()
    void pendingTodosStore.refreshOnce()
  } catch {
    // 用户取消
  } finally {
    actionId.value = null
  }
}

function applyRouteStatus(): boolean {
  const rawStatus = route.query.status
  if (typeof rawStatus === 'string' && rawStatus.trim() !== '' && !Number.isNaN(Number(rawStatus))) {
    query.status = Number(rawStatus)
    query.pageNo = 1
    return true
  }
  return false
}

watch(
  () => route.query.status,
  (val) => {
    if (typeof val === 'string' && val.trim() !== '' && !Number.isNaN(Number(val))) {
      query.status = Number(val)
      query.pageNo = 1
      void loadOrders()
    }
  }
)

onMounted(() => {
  applyRouteStatus()
  void loadAutoConfig()
  void loadOrders()
})

onActivated(() => {
  if (applyRouteStatus()) {
    void loadOrders()
  }
})
</script>

<template>
  <div class="page-card">
    <div
      v-loading="autoConfigLoading"
      class="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-200 bg-slate-50 px-4 py-2.5"
    >
      <div class="flex flex-wrap items-center gap-3 text-sm text-slate-700">
        <span class="font-medium text-slate-800">自动出款规则</span>
        <el-tag :type="autoConfig.enabled ? 'success' : 'info'" size="small">
          {{ autoConfig.enabled ? '已开启' : '已关闭' }}
        </el-tag>
        <span>
          单笔自动出款上限：
          <strong class="text-slate-900">{{ formatAmount(autoConfig.maxAmount, 2) }}</strong>
        </span>
      </div>
      <el-button
        v-perm="'finance:withdraw:audit'"
        type="primary"
        plain
        size="small"
        :icon="Setting"
        @click="openAutoConfigDialog"
      >
        配置自动出款
      </el-button>
    </div>

    <div class="search-bar">
      <el-input
        v-model="query.orderNo"
        placeholder="提现单号"
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.memberKeyword"
        placeholder="会员ID / 账号"
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="订单状态" clearable style="width: 135px" @change="handleSearch">
        <el-option label="待审核" :value="0" />
        <el-option label="已通过" :value="1" />
        <el-option label="已驳回" :value="2" />
        <el-option label="出款中" :value="3" />
        <el-option label="出款成功" :value="4" />
        <el-option label="出款失败" :value="5" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button
        v-perm="'finance:withdraw:list'"
        :icon="Download"
        :loading="exporting"
        @click="handleExportCsv"
      >
        导出 CSV
      </el-button>
    </div>

    <div
      v-if="selectedRows.length > 0"
      class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-sm dark:border-rose-800/60 dark:bg-rose-950/30"
    >
      <span class="text-slate-700 dark:text-slate-200">
        已选 <strong>{{ selectedRows.length }}</strong> 笔提现单（安全红线：仅支持风险标记与批量驳回，严禁批量打款）
      </span>
      <el-button
        v-perm="'finance:withdraw:audit'"
        type="warning"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('WATCH')"
      >
        批量标记观察
      </el-button>
      <el-button
        v-perm="'finance:withdraw:audit'"
        type="info"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('UNWATCH')"
      >
        批量取消观察
      </el-button>
      <el-button
        v-perm="'finance:withdraw:audit'"
        type="danger"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('REJECT')"
      >
        批量驳回
      </el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="tableData"
      border
      stripe
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="46" align="center" />
      <el-table-column label="提现单号" min-width="145">
        <template #default="{ row }">
          <div class="flex items-center gap-1">
            <span class="truncate" :title="row.orderNo">{{ row.orderNo }}</span>
            <el-button link type="primary" :icon="CopyDocument" @click="copyOrderNo(row.orderNo)" />
          </div>
        </template>
      </el-table-column>
      <el-table-column label="会员账号 / ID" min-width="130">
        <template #default="{ row }">
          <el-button type="primary" link @click="openMemberDrawer(row)">
            {{ row.memberAccount || `会员#${row.userId}` }}
            <span class="ml-1 text-xs opacity-75">(#{{ row.userId }})</span>
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="收款账户" min-width="250">
        <template #default="{ row }">
          <div class="flex items-start justify-between gap-2 py-0.5">
            <div class="min-w-0 flex-1 space-y-0.5">
              <div class="flex items-center gap-1.5">
                <el-tag :type="channelTagMeta(row).type" size="small" effect="light">
                  {{ channelTagMeta(row).label }}
                </el-tag>
              </div>
              <div
                v-for="(line, idx) in getAccountSummaryLines(row)"
                :key="idx"
                class="break-all text-xs leading-5 text-slate-700"
                :class="idx === 0 ? 'font-mono' : 'text-slate-500'"
              >
                {{ line }}
              </div>
            </div>
            <el-button
              type="primary"
              link
              size="small"
              :icon="View"
              class="shrink-0"
              @click="openAccountDetail(row)"
            >
              详情 / 复制
            </el-button>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="提现金额" width="110" align="right">
        <template #default="{ row }">
          <span class="amount-negative">{{ formatAmount(row.amount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="statusLabel(row.status).type" size="small">
            {{ statusLabel(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="风控标记" width="95" align="center">
        <template #default="{ row }">
          <el-tooltip
            v-if="isRiskWatch(row)"
            :content="row.riskRemark || '已标记风险观察，请审慎核验'"
            placement="top"
          >
            <el-tag type="danger" size="small" effect="dark">观察中</el-tag>
          </el-tooltip>
          <el-tag v-else type="success" size="small" effect="plain">正常</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="锁单人" width="95" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag v-if="row.lockAdminName" :type="isLockedByOther(row) ? 'warning' : 'info'" size="small" effect="plain">
            {{ row.lockAdminName }}
          </el-tag>
          <span v-else class="text-slate-400">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="105" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column width="175">
        <template #header>
          <span class="inline-flex items-center gap-1">
            申请时间
            <el-tag size="small" type="info" effect="plain">
              {{ getTimezoneBadge(siteBrandStore.timezone) }}
            </el-tag>
          </span>
        </template>
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="190" align="center" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 0">
            <el-button
              v-if="!isOrderLocked(row)"
              v-perm="'finance:withdraw:audit'"
              type="primary"
              link
              :icon="Lock"
              :loading="actionId === row.id"
              @click="handleLock(row)"
            >
              锁单
            </el-button>
            <el-button
              v-else
              v-perm="'finance:withdraw:audit'"
              type="warning"
              link
              :icon="Unlock"
              :loading="actionId === row.id"
              @click="handleUnlock(row)"
            >
              解锁
            </el-button>
            <el-button
              v-perm="'finance:withdraw:audit'"
              type="success"
              link
              :icon="Check"
              :disabled="isLockedByOther(row)"
              :title="isLockedByOther(row) ? `已由 ${row.lockAdminName || '其他管理员'} 锁定` : ''"
              :loading="actionId === row.id"
              @click="handleApprove(row)"
            >
              通过
            </el-button>
            <el-button
              v-perm="'finance:withdraw:audit'"
              type="danger"
              link
              :icon="Close"
              :disabled="isLockedByOther(row)"
              :title="isLockedByOther(row) ? `已由 ${row.lockAdminName || '其他管理员'} 锁定` : ''"
              :loading="actionId === row.id"
              @click="handleReject(row)"
            >
              驳回
            </el-button>
          </template>
          <template v-else-if="row.status === 5">
            <el-button
              v-perm="'finance:withdraw:audit'"
              type="primary"
              link
              :icon="Check"
              :loading="actionId === row.id"
              @click="handleApprove(row)"
            >
              重试出款
            </el-button>
            <el-button
              v-perm="'finance:withdraw:audit'"
              type="danger"
              link
              :icon="Close"
              :loading="actionId === row.id"
              @click="handleReject(row)"
            >
              驳回退钱
            </el-button>
          </template>
          <span v-else-if="row.status === 3" style="color: #409eff">代付处理中</span>
          <span v-else style="color: #94a3b8">已完结</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadOrders"
        @size-change="loadOrders"
      />
    </div>

    <el-dialog v-model="autoConfigDialogVisible" title="自动出款规则配置" width="460px" destroy-on-close>
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        style="margin-bottom: 14px"
        title="资金风控提醒：开启自动出款后，低于单笔上限且通过打码量校验的提现申请将自动触发代付，请务必结合通道余额与风控策略审慎开启。"
      />
      <el-form label-width="155px">
        <el-form-item label="开启自动出款">
          <el-switch v-model="autoConfigForm.enabled" />
        </el-form-item>
        <el-form-item label="单笔自动出款上限(元)">
          <el-input-number
            v-model="autoConfigForm.maxAmount"
            :min="0"
            :precision="2"
            :step="50"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="autoConfigDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="autoConfigSaving" @click="handleSaveAutoConfig">
          保存配置
        </el-button>
      </template>
    </el-dialog>
    <el-dialog
      v-model="accountDialogVisible"
      title="收款账户打款详情"
      width="560px"
      destroy-on-close
    >
      <template v-if="activeWithdrawRow">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="mb-4"
          title="打款前请逐项核对收款通道、姓名、税号（CPF）或钱包地址，点击每行右侧按钮可单独复制。"
        />
        <div class="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-sm">
          <div class="flex flex-wrap items-center gap-2">
            <el-tag :type="channelTagMeta(activeWithdrawRow).type" size="small">
              {{ channelTagMeta(activeWithdrawRow).label }}
            </el-tag>
            <span class="font-mono text-xs text-slate-600">{{ activeWithdrawRow.orderNo }}</span>
          </div>
          <div class="text-sm font-semibold text-slate-800">
            提现金额：
            <span class="amount-negative">{{ formatAmount(activeWithdrawRow.amount, 2) }}</span>
          </div>
        </div>

        <div
          v-if="getAccountDetailFields(activeWithdrawRow).length > 0"
          class="divide-y divide-slate-200 rounded-lg border border-slate-200"
        >
          <div
            v-for="field in getAccountDetailFields(activeWithdrawRow)"
            :key="field.key"
            class="flex items-center justify-between gap-3 px-3.5 py-2.5"
          >
            <span class="w-32 shrink-0 text-xs text-slate-500">{{ field.label }}</span>
            <span
              class="min-w-0 flex-1 break-all text-sm text-slate-800"
              :class="field.mono ? 'font-mono' : ''"
            >
              {{ field.value }}
            </span>
            <el-button
              type="primary"
              link
              size="small"
              :icon="CopyDocument"
              class="shrink-0"
              @click="copyText(field.value, field.label)"
            >
              复制
            </el-button>
          </div>
        </div>
        <div
          v-else
          class="rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs font-mono break-all text-slate-600"
        >
          {{ activeWithdrawRow.bankSnapshotJson || '暂无收款账户快照信息' }}
        </div>
      </template>
      <template #footer>
        <el-button @click="accountDialogVisible = false">关闭</el-button>
        <el-button
          v-if="activeWithdrawRow && getAccountDetailFields(activeWithdrawRow).length > 0"
          type="primary"
          :icon="CopyDocument"
          @click="copyAllAccountFields(activeWithdrawRow)"
        >
          复制全部信息
        </el-button>
      </template>
    </el-dialog>

    <MemberQuickDrawer
      v-model="memberDrawerVisible"
      :user-id="drawerUserId"
      :account="drawerAccount"
    />

    <BatchResultDialog
      v-model="batchResultVisible"
      title="提现订单批量操作结果"
      :result="batchResult"
    />
  </div>
</template>
