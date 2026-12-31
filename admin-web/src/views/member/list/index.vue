<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import Decimal from 'decimal.js'
import { ArrowDown, Download, Refresh, Search, View, Wallet } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  batchMemberAction,
  fetchMemberBankCards,
  fetchMemberGroups,
  fetchMemberPage,
  fetchMemberSubordinates,
  resetMemberPassword,
  resetMemberTotp,
  submitManualAdjust,
  unbindMemberBankCard,
  updateMemberGroup,
  updateMemberStatus,
  updateMemberTestFlag
} from '@/api/member'
import {
  adjustMemberTurnover,
  fetchLedgerPage,
  fetchRechargePage,
  fetchWithdrawPage
} from '@/api/finance'
import BatchResultDialog from '@/components/BatchResultDialog.vue'
import { useAuthStore } from '@/stores/auth'
import type {
  BatchActionResultVO,
  MemberBankCardRecord,
  MemberGroupRecord,
  MemberRecord,
  MemberSubordinateRecord,
  PageResult,
  RechargeOrder,
  TurnoverAdjustMode,
  WalletLedgerRecord,
  WithdrawOrder
} from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatAmount, formatDateTime, isValidPositiveAmount } from '@/utils/format'

const authStore = useAuthStore()

const loading = ref(false)
const exporting = ref(false)
const batchLoading = ref(false)
const tableData = ref<MemberRecord[]>([])
const total = ref(0)
const selectedRows = ref<MemberRecord[]>([])
const batchResultVisible = ref(false)
const batchResult = ref<BatchActionResultVO | null>(null)

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  account: '',
  status: '' as number | '',
  isTest: '' as number | '',
  groupId: '' as string | number | ''
})

const memberGroups = ref<MemberGroupRecord[]>([])
const groupDialogVisible = ref(false)
const groupUpdating = ref(false)
const groupMember = ref<MemberRecord | null>(null)
const selectedGroupId = ref<string | number | null>(null)

const adjustDialogVisible = ref(false)
const adjustLoading = ref(false)
const adjustFormRef = ref<FormInstance>()
const currentMember = ref<MemberRecord | null>(null)

const turnoverDialogVisible = ref(false)
const turnoverLoading = ref(false)
const turnoverFormRef = ref<FormInstance>()
const turnoverMember = ref<MemberRecord | null>(null)

const turnoverForm = reactive({
  mode: 'CLEAR' as TurnoverAdjustMode,
  amount: '',
  remark: ''
})

const turnoverRules: FormRules = {
  mode: [{ required: true, message: '请选择操作模式', trigger: 'change' }],
  amount: [
    {
      validator: (_rule, value: string, callback) => {
        if (turnoverForm.mode === 'CLEAR') {
          callback()
          return
        }
        const trimmed = (value || '').trim()
        if (!trimmed || !/^\d+(\.\d{1,2})?$/.test(trimmed)) {
          callback(new Error('请输入合法打码量金额（最多 2 位小数）'))
          return
        }
        const dec = new Decimal(trimmed)
        if (turnoverForm.mode === 'ADD' && dec.lte(0)) {
          callback(new Error('增加打码量必须大于 0'))
          return
        }
        if (turnoverForm.mode === 'SET' && dec.lt(0)) {
          callback(new Error('指定打码量不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ],
  remark: [{ required: true, message: '请填写打码量调整备注', trigger: 'blur' }]
}

const previewTurnover = computed(() => {
  if (!turnoverMember.value) return null
  if (turnoverForm.mode === 'CLEAR') return '0.00'
  const trimmed = turnoverForm.amount.trim()
  if (!trimmed || !/^\d+(\.\d{1,2})?$/.test(trimmed)) return null
  const current = new Decimal(turnoverMember.value.requiredTurnover ?? 0)
  const val = new Decimal(trimmed)
  const next = turnoverForm.mode === 'SET' ? val : current.plus(val)
  return next.toFixed(2)
})

const adjustForm = reactive({
  adjustType: 'ADD' as 'ADD' | 'SUB',
  amount: '',
  remark: ''
})

const adjustRules: FormRules = {
  amount: [
    { required: true, message: '请输入调账金额', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (!isValidPositiveAmount(value)) {
          callback(new Error('请输入大于 0 的合法金额（最多 4 位小数）'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  remark: [{ required: true, message: '请填写人工调账备注', trigger: 'blur' }]
}

const previewBalance = computed(() => {
  if (!currentMember.value || !isValidPositiveAmount(adjustForm.amount)) {
    return null
  }
  const current = new Decimal(currentMember.value.balance ?? 0)
  const delta = new Decimal(adjustForm.amount.trim())
  const next = adjustForm.adjustType === 'ADD' ? current.plus(delta) : current.minus(delta)
  return next.toFixed(4)
})

async function loadMemberGroups(): Promise<void> {
  try {
    const res = await fetchMemberGroups()
    memberGroups.value = Array.isArray(res) ? res : extractPageList(res)
  } catch {
    memberGroups.value = []
  }
}

function resolveGroupName(row: MemberRecord): string {
  if (row.groupName) return row.groupName
  if (row.groupId === null || row.groupId === undefined || row.groupId === '') return '-'
  const found = memberGroups.value.find((g) => String(g.id) === String(row.groupId))
  return found?.groupName || `分组#${row.groupId}`
}

function openGroupDialog(row: MemberRecord): void {
  groupMember.value = row
  selectedGroupId.value = row.groupId ?? null
  groupDialogVisible.value = true
}

async function handleGroupSubmit(): Promise<void> {
  if (!groupMember.value) return
  if (selectedGroupId.value === null || selectedGroupId.value === undefined || selectedGroupId.value === '') {
    ElMessage.warning('请选择目标会员分组')
    return
  }
  groupUpdating.value = true
  try {
    await updateMemberGroup(groupMember.value.id, selectedGroupId.value)
    ElMessage.success(`已更新会员【${groupMember.value.account}】的所属分组`)
    groupDialogVisible.value = false
    await loadMembers()
  } finally {
    groupUpdating.value = false
  }
}

async function loadMembers(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchMemberPage({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      account: query.account.trim() || undefined,
      status: query.status === '' ? undefined : query.status,
      isTest: query.isTest === '' ? undefined : query.isTest,
      groupId: query.groupId === '' ? undefined : query.groupId
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadMembers()
}

function handleReset(): void {
  query.account = ''
  query.status = ''
  query.isTest = ''
  query.groupId = ''
  query.pageNo = 1
  void loadMembers()
}

async function handleExportCsv(): Promise<void> {
  exporting.value = true
  try {
    await downloadCsvWithAuth(
      '/admin/member/export',
      {
        account: query.account.trim() || undefined,
        status: query.status === '' ? undefined : query.status,
        isTest: query.isTest === '' ? undefined : query.isTest,
        groupId: query.groupId === '' ? undefined : query.groupId
      },
      'members.csv'
    )
  } finally {
    exporting.value = false
  }
}

function handleSelectionChange(rows: MemberRecord[]): void {
  selectedRows.value = rows
}

async function handleBatchAction(action: 'FREEZE' | 'UNFREEZE' | 'BLACKLIST'): Promise<void> {
  const ids = selectedRows.value.map((r) => r.id)
  if (ids.length === 0) {
    ElMessage.warning('请先勾选要操作的会员')
    return
  }
  const labelMap: Record<typeof action, string> = {
    FREEZE: '批量冻结',
    UNFREEZE: '批量解冻',
    BLACKLIST: '批量拉黑'
  }
  let remark = ''
  if (action === 'BLACKLIST' || action === 'FREEZE') {
    try {
      const { value } = await ElMessageBox.prompt(
        `请输入对所选 ${ids.length} 位会员执行「${labelMap[action]}」的原因（可选）：`,
        labelMap[action],
        {
          confirmButtonText: '确认执行',
          cancelButtonText: '取消',
          inputPlaceholder: '例如：批量异常风控处置'
        }
      )
      remark = (value || '').trim()
    } catch {
      return
    }
  } else {
    try {
      await ElMessageBox.confirm(
        `确认对所选 ${ids.length} 位会员执行「${labelMap[action]}」吗？`,
        labelMap[action],
        { confirmButtonText: '确认执行', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
  }

  batchLoading.value = true
  try {
    batchResult.value = await batchMemberAction({
      ids,
      action,
      remark: remark || undefined
    })
    batchResultVisible.value = true
    selectedRows.value = []
    await loadMembers()
  } finally {
    batchLoading.value = false
  }
}

function isTotpEnabled(row: MemberRecord): boolean {
  return row.totpEnabled === true || row.totpEnabled === 1
}

async function handleResetTotp(row: MemberRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认重置会员【${row.account}】的 Google 2FA（TOTP）绑定吗？重置后该会员需重新绑定。`,
      '重置 2FA 确认',
      {
        confirmButtonText: '确认重置',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await resetMemberTotp(row.id)
    ElMessage.success(`已重置会员【${row.account}】的 2FA 绑定`)
    await loadMembers()
  } catch {
    // 取消或请求失败
  }
}

async function handleToggleTestFlag(row: MemberRecord): Promise<void> {
  const nextIsTest = row.isTest === 1 ? 0 : 1
  const targetLabel = nextIsTest === 1 ? '测试号' : '正式号'
  try {
    await ElMessageBox.confirm(
      `确认将账号【${row.account}】标记为「${targetLabel}」吗？`,
      '账号属性切换确认',
      {
        confirmButtonText: '确认切换',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await updateMemberTestFlag(row.id, nextIsTest)
    ElMessage.success(`已将【${row.account}】标记为${targetLabel}`)
    await loadMembers()
  } catch {
    // 取消或请求失败
  }
}

async function handleToggleStatus(row: MemberRecord): Promise<void> {
  const nextStatus = row.status === 1 ? 0 : 1
  const actionLabel = nextStatus === 1 ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(
      `确认${actionLabel}会员账号【${row.account}】吗？`,
      '会员状态变更确认',
      {
        confirmButtonText: `确认${actionLabel}`,
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await updateMemberStatus(row.id, nextStatus)
    ElMessage.success(`已${actionLabel}会员【${row.account}】`)
    await loadMembers()
  } catch {
    // 取消或请求失败
  }
}

const pwdDialogVisible = ref(false)
const pwdSubmitting = ref(false)
const pwdFormRef = ref<FormInstance>()
const pwdForm = reactive({
  id: '' as string | number,
  account: '',
  newPassword: '',
  confirmPassword: ''
})

const pwdRules: FormRules = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度需在 6 ~ 32 位之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

function openResetPwdDialog(row: MemberRecord): void {
  pwdForm.id = row.id
  pwdForm.account = row.account
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdDialogVisible.value = true
  pwdFormRef.value?.clearValidate()
}

async function handleResetPwdSubmit(): Promise<void> {
  if (!pwdFormRef.value) return
  const valid = await pwdFormRef.value.validate().catch(() => false)
  if (!valid) return

  pwdSubmitting.value = true
  try {
    await resetMemberPassword(pwdForm.id, pwdForm.newPassword)
    ElMessage.success(`已重置会员【${pwdForm.account}】的登录密码`)
    pwdDialogVisible.value = false
  } finally {
    pwdSubmitting.value = false
  }
}

function openAdjustDialog(row: MemberRecord): void {
  currentMember.value = row
  adjustForm.adjustType = 'ADD'
  adjustForm.amount = ''
  adjustForm.remark = ''
  adjustDialogVisible.value = true
}

function openTurnoverDialog(row: MemberRecord): void {
  turnoverMember.value = row
  turnoverForm.mode = 'CLEAR'
  turnoverForm.amount = ''
  turnoverForm.remark = ''
  turnoverDialogVisible.value = true
  turnoverFormRef.value?.clearValidate()
}

async function handleTurnoverSubmit(): Promise<void> {
  if (!turnoverFormRef.value || !turnoverMember.value) return
  const valid = await turnoverFormRef.value.validate().catch(() => false)
  if (!valid) return

  const modeLabelMap: Record<TurnoverAdjustMode, string> = {
    CLEAR: '一键清零',
    SET: '设为指定值',
    ADD: '增加'
  }
  const formattedAmount =
    turnoverForm.mode === 'CLEAR' ? '0.00' : new Decimal(turnoverForm.amount.trim()).toFixed(2)
  const confirmMsg =
    turnoverForm.mode === 'CLEAR'
      ? `确认将会员【${turnoverMember.value.account}】的所需打码量一键清零吗？`
      : `确认对会员【${turnoverMember.value.account}】执行打码量「${modeLabelMap[turnoverForm.mode]}」${formattedAmount} 吗？`

  try {
    await ElMessageBox.confirm(confirmMsg, '打码量调整确认', {
      confirmButtonText: '确认提交',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }

  turnoverLoading.value = true
  try {
    await adjustMemberTurnover({
      userId: turnoverMember.value.id,
      mode: turnoverForm.mode,
      amount: formattedAmount,
      remark: turnoverForm.remark.trim()
    })
    ElMessage.success('会员打码量调整成功')
    turnoverDialogVisible.value = false
    await loadMembers()
  } finally {
    turnoverLoading.value = false
  }
}

async function handleAdjustSubmit(): Promise<void> {
  if (!adjustFormRef.value || !currentMember.value) return
  const valid = await adjustFormRef.value.validate().catch(() => false)
  if (!valid) return

  const actionText = adjustForm.adjustType === 'ADD' ? '人工加款' : '人工减款'
  const formattedAmount = new Decimal(adjustForm.amount.trim()).toFixed(4)

  try {
    await ElMessageBox.confirm(
      `确认对会员【${currentMember.value.account}】执行${actionText} ${formattedAmount} 吗？`,
      '资金操作确认',
      {
        confirmButtonText: '确认提交',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
  } catch {
    return
  }

  adjustLoading.value = true
  try {
    await submitManualAdjust({
      userId: currentMember.value.id,
      adjustType: adjustForm.adjustType,
      amount: formattedAmount,
      remark: adjustForm.remark.trim()
    })
    ElMessage.success(`${actionText}成功`)
    adjustDialogVisible.value = false
    await loadMembers()
  } finally {
    adjustLoading.value = false
  }
}

// 会员详情抽屉（提现账户 + 下级成员 + 账变流水 + 充提记录）
const detailDrawerVisible = ref(false)
const detailMember = ref<MemberRecord | null>(null)
const detailTab = ref<'bank-cards' | 'subordinates' | 'ledgers' | 'recharge-withdraw'>('bank-cards')
const bankCardsLoading = ref(false)
const bankCards = ref<MemberBankCardRecord[]>([])
const subordinatesLoading = ref(false)
const subordinates = ref<MemberSubordinateRecord[]>([])
const ledgersLoading = ref(false)
const detailLedgers = ref<WalletLedgerRecord[]>([])
const rwLoading = ref(false)
const detailRecharges = ref<RechargeOrder[]>([])
const detailWithdraws = ref<WithdrawOrder[]>([])

function unwrapArray<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function rechargeStatusMeta(status: number): { text: string; type: 'warning' | 'success' | 'danger' } {
  if (status === 0) return { text: '待确认', type: 'warning' }
  if (status === 1) return { text: '已入账', type: 'success' }
  return { text: '已驳回', type: 'danger' }
}

function withdrawStatusMeta(
  status: number
): { text: string; type: 'warning' | 'success' | 'danger' | 'primary' | 'info' } {
  if (status === 0) return { text: '待审核', type: 'warning' }
  if (status === 1) return { text: '已通过', type: 'success' }
  if (status === 2) return { text: '已驳回', type: 'danger' }
  if (status === 3) return { text: '出款中', type: 'primary' }
  if (status === 4) return { text: '出款成功', type: 'success' }
  if (status === 5) return { text: '出款失败', type: 'danger' }
  return { text: `状态(${status})`, type: 'info' }
}

async function loadDetailBankCards(userId: string | number): Promise<void> {
  bankCardsLoading.value = true
  try {
    const res = await fetchMemberBankCards(userId)
    bankCards.value = unwrapArray(res)
  } finally {
    bankCardsLoading.value = false
  }
}

async function loadDetailSubordinates(userId: string | number): Promise<void> {
  subordinatesLoading.value = true
  try {
    const res = await fetchMemberSubordinates(userId)
    subordinates.value = unwrapArray(res)
  } finally {
    subordinatesLoading.value = false
  }
}

async function loadDetailLedgers(userId: string | number): Promise<void> {
  ledgersLoading.value = true
  try {
    const res = await fetchLedgerPage({ pageNo: 1, pageSize: 20, userId: String(userId) })
    detailLedgers.value = extractPageList(res)
  } finally {
    ledgersLoading.value = false
  }
}

async function loadDetailRechargeWithdraw(userId: string | number): Promise<void> {
  rwLoading.value = true
  try {
    const [rRes, wRes] = await Promise.allSettled([
      fetchRechargePage({ pageNo: 1, pageSize: 15, userId: String(userId) }),
      fetchWithdrawPage({ pageNo: 1, pageSize: 15, userId: String(userId) })
    ])
    detailRecharges.value = rRes.status === 'fulfilled' ? extractPageList(rRes.value) : []
    detailWithdraws.value = wRes.status === 'fulfilled' ? extractPageList(wRes.value) : []
  } finally {
    rwLoading.value = false
  }
}

function openDetailDrawer(row: MemberRecord): void {
  detailMember.value = row
  detailTab.value = 'bank-cards'
  bankCards.value = []
  subordinates.value = []
  detailLedgers.value = []
  detailRecharges.value = []
  detailWithdraws.value = []
  detailDrawerVisible.value = true
  void loadDetailBankCards(row.id)
  void loadDetailSubordinates(row.id)
  void loadDetailLedgers(row.id)
  void loadDetailRechargeWithdraw(row.id)
}

function handleMoreCommand(command: string, row: MemberRecord): void {
  if (command === 'toggleStatus') void handleToggleStatus(row)
  else if (command === 'resetPwd') openResetPwdDialog(row)
  else if (command === 'group') openGroupDialog(row)
  else if (command === 'turnover') openTurnoverDialog(row)
  else if (command === 'testFlag') void handleToggleTestFlag(row)
  else if (command === 'resetTotp') void handleResetTotp(row)
}

function hasAnyMorePerm(): boolean {
  return (
    authStore.hasPermission('member:user:edit') ||
    authStore.hasPermission('member:group:save') ||
    authStore.hasPermission('finance:wallet:adjust') ||
    authStore.hasPermission('member:test:flag') ||
    authStore.hasPermission('member:user:reset-totp')
  )
}

async function handleUnbindBankCard(card: MemberBankCardRecord): Promise<void> {
  if (!detailMember.value) return
  const cardLabel = card.cardNo || card.accountNo || String(card.id)
  try {
    await ElMessageBox.confirm(`确认解绑提现账户「${cardLabel}」吗？`, '解绑提现账户', {
      type: 'warning',
      confirmButtonText: '确认解绑',
      cancelButtonText: '取消'
    })
    await unbindMemberBankCard(detailMember.value.id, card.id)
    ElMessage.success('提现账户已解绑')
    await loadDetailBankCards(detailMember.value.id)
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

onMounted(() => {
  void loadMemberGroups()
  void loadMembers()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.account"
        placeholder="按会员账号搜索"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="状态筛选" clearable style="width: 140px">
        <el-option label="正常" :value="1" />
        <el-option label="冻结" :value="0" />
      </el-select>
      <el-select v-model="query.isTest" placeholder="账号属性" clearable style="width: 140px">
        <el-option label="正式号" :value="0" />
        <el-option label="测试号" :value="1" />
      </el-select>
      <el-select v-model="query.groupId" placeholder="所属分组" clearable style="width: 160px">
        <el-option
          v-for="g in memberGroups"
          :key="g.id"
          :label="g.groupName"
          :value="g.id"
        />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button
        v-perm="'member:user:list'"
        :icon="Download"
        :loading="exporting"
        @click="handleExportCsv"
      >
        导出 CSV
      </el-button>
    </div>

    <div
      v-if="selectedRows.length > 0"
      class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-blue-200 bg-blue-50 px-3 py-2 text-sm dark:border-blue-800/60 dark:bg-blue-950/30"
    >
      <span class="text-slate-700 dark:text-slate-200">
        已选 <strong>{{ selectedRows.length }}</strong> 位会员
      </span>
      <el-button
        v-perm="'member:user:edit'"
        type="warning"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('FREEZE')"
      >
        批量冻结
      </el-button>
      <el-button
        v-perm="'member:user:edit'"
        type="success"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('UNFREEZE')"
      >
        批量解冻
      </el-button>
      <el-button
        v-perm="'member:risk:save'"
        type="danger"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('BLACKLIST')"
      >
        批量拉黑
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
      <el-table-column prop="id" label="会员ID" width="100" />
      <el-table-column prop="account" label="会员账号" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <el-button type="primary" link @click="openDetailDrawer(row)">
            {{ row.account }}
          </el-button>
        </template>
      </el-table-column>
      <el-table-column prop="nickname" label="昵称" min-width="130">
        <template #default="{ row }">{{ row.nickname || '-' }}</template>
      </el-table-column>
      <el-table-column label="所属分组" min-width="130">
        <template #default="{ row }">
          <el-tag v-if="resolveGroupName(row) !== '-'" size="small" type="primary">
            {{ resolveGroupName(row) }}
          </el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="可用余额" min-width="140" align="right">
        <template #default="{ row }">
          <span class="amount-positive">{{ formatAmount(row.balance, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="冻结余额" min-width="140" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ formatAmount(row.frozenBalance, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="所需打码量" min-width="130" align="right">
        <template #default="{ row }">
          {{ formatAmount(row.requiredTurnover, 2) }}
        </template>
      </el-table-column>
      <el-table-column label="账号属性" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.isTest === 1 ? 'warning' : 'info'" size="small">
            {{ row.isTest === 1 ? '测试号' : '正式号' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="2FA 状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="isTotpEnabled(row) ? 'success' : 'info'" size="small">
            {{ isTotpEnabled(row) ? '已开启' : '未开启' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'">
            {{ row.status === 1 ? '正常' : '冻结' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="注册时间" width="175">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="260" align="center" fixed="right">
        <template #default="{ row }">
          <div class="inline-flex items-center gap-2 px-2">
            <el-button type="primary" link :icon="View" @click="openDetailDrawer(row)">
              详情
            </el-button>
            <el-button
              v-perm="'finance:wallet:adjust'"
              type="primary"
              link
              :icon="Wallet"
              @click="openAdjustDialog(row)"
            >
              人工加减款
            </el-button>
            <el-dropdown
              v-if="hasAnyMorePerm()"
              trigger="click"
              @command="(cmd: string) => handleMoreCommand(cmd, row)"
            >
              <el-button type="primary" link>
                更多操作
                <el-icon class="ml-0.5"><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item
                    v-if="authStore.hasPermission('member:user:edit')"
                    command="toggleStatus"
                  >
                    {{ row.status === 1 ? '禁用账号' : '启用账号' }}
                  </el-dropdown-item>
                  <el-dropdown-item
                    v-if="authStore.hasPermission('member:user:edit')"
                    command="resetPwd"
                  >
                    重置密码
                  </el-dropdown-item>
                  <el-dropdown-item
                    v-if="authStore.hasPermission('member:group:save')"
                    command="group"
                  >
                    调整分组
                  </el-dropdown-item>
                  <el-dropdown-item
                    v-if="authStore.hasPermission('finance:wallet:adjust')"
                    command="turnover"
                  >
                    打码调整
                  </el-dropdown-item>
                  <el-dropdown-item
                    v-if="authStore.hasPermission('member:test:flag')"
                    command="testFlag"
                  >
                    {{ row.isTest === 1 ? '设为正式' : '设为测试' }}
                  </el-dropdown-item>
                  <el-dropdown-item
                    v-if="authStore.hasPermission('member:user:reset-totp')"
                    command="resetTotp"
                    divided
                  >
                    重置 2FA
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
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
        @current-change="loadMembers"
        @size-change="loadMembers"
      />
    </div>

    <el-dialog v-model="adjustDialogVisible" title="人工加减款" width="460px" destroy-on-close>
      <el-form ref="adjustFormRef" :model="adjustForm" :rules="adjustRules" label-width="96px">
        <el-form-item label="会员账号">
          <el-input :model-value="currentMember?.account" disabled />
        </el-form-item>
        <el-form-item label="当前余额">
          <el-input :model-value="formatAmount(currentMember?.balance, 4)" disabled />
        </el-form-item>
        <el-form-item label="调账类型" prop="adjustType">
          <el-radio-group v-model="adjustForm.adjustType">
            <el-radio value="ADD">人工加款（+）</el-radio>
            <el-radio value="SUB">人工减款（-）</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="调账金额" prop="amount">
          <el-input v-model="adjustForm.amount" placeholder="请输入正数金额，如 100.00" />
        </el-form-item>
        <el-form-item v-if="previewBalance !== null" label="变动后预计">
          <span :class="new Decimal(previewBalance).lt(0) ? 'amount-negative' : 'amount-positive'">
            {{ previewBalance }}
          </span>
        </el-form-item>
        <el-form-item label="调账备注" prop="remark">
          <el-input
            v-model="adjustForm.remark"
            type="textarea"
            :rows="3"
            placeholder="请输入操作原因，将写入账变流水"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="adjustLoading" @click="handleAdjustSubmit">
          确认提交
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="turnoverDialogVisible" title="会员打码量调整" width="460px" destroy-on-close>
      <el-form ref="turnoverFormRef" :model="turnoverForm" :rules="turnoverRules" label-width="104px">
        <el-form-item label="会员账号">
          <el-input :model-value="turnoverMember?.account" disabled />
        </el-form-item>
        <el-form-item label="当前打码量">
          <el-input :model-value="formatAmount(turnoverMember?.requiredTurnover, 2)" disabled />
        </el-form-item>
        <el-form-item label="操作模式" prop="mode">
          <el-radio-group v-model="turnoverForm.mode">
            <el-radio value="CLEAR">一键清零</el-radio>
            <el-radio value="SET">设为指定值</el-radio>
            <el-radio value="ADD">增加</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="turnoverForm.mode !== 'CLEAR'" label="调整金额" prop="amount">
          <el-input v-model="turnoverForm.amount" placeholder="请输入打码量金额，如 100.00" />
        </el-form-item>
        <el-form-item v-if="previewTurnover !== null" label="变动后预计">
          <span class="amount-positive">{{ previewTurnover }}</span>
        </el-form-item>
        <el-form-item label="调整备注" prop="remark">
          <el-input
            v-model="turnoverForm.remark"
            type="textarea"
            :rows="3"
            placeholder="请输入操作原因，将记入审计日志"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="turnoverDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="turnoverLoading" @click="handleTurnoverSubmit">
          确认提交
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="groupDialogVisible" title="调整会员所属分组" width="420px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="会员账号">
          <el-input :model-value="groupMember?.account" disabled />
        </el-form-item>
        <el-form-item label="所属分组">
          <el-select
            v-model="selectedGroupId"
            placeholder="请选择会员分组"
            style="width: 100%"
          >
            <el-option
              v-for="g in memberGroups"
              :key="g.id"
              :label="g.groupName"
              :value="g.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="groupDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="groupUpdating" @click="handleGroupSubmit">
          确认保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="pwdDialogVisible" title="重置会员登录密码" width="420px" destroy-on-close>
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="92px">
        <el-form-item label="会员账号">
          <el-input :model-value="pwdForm.account" disabled />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="pwdForm.newPassword"
            type="password"
            show-password
            placeholder="请输入 6~32 位新密码"
          />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
            placeholder="请再次输入新密码"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="handleResetPwdSubmit">
          确认重置
        </el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="detailDrawerVisible"
      :title="`会员详情 - ${detailMember?.account || ''}`"
      size="760px"
      destroy-on-close
    >
      <el-descriptions :column="2" border size="small" style="margin-bottom: 16px">
        <el-descriptions-item label="会员 ID">{{ detailMember?.id ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="会员账号">{{ detailMember?.account || '-' }}</el-descriptions-item>
        <el-descriptions-item label="昵称">{{ detailMember?.nickname || '-' }}</el-descriptions-item>
        <el-descriptions-item label="可用余额">
          {{ formatAmount(detailMember?.balance, 4) }}
        </el-descriptions-item>
        <el-descriptions-item label="冻结余额">
          {{ formatAmount(detailMember?.frozenBalance, 4) }}
        </el-descriptions-item>
        <el-descriptions-item label="所需打码量">
          {{ formatAmount(detailMember?.requiredTurnover, 2) }}
        </el-descriptions-item>
      </el-descriptions>

      <el-tabs v-model="detailTab">
        <el-tab-pane label="已绑定提现账户" name="bank-cards">
          <el-table v-loading="bankCardsLoading" :data="bankCards" border stripe size="small">
            <el-table-column label="类型" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" type="info">
                  {{ row.accountType || row.cardType || 'BANK' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="银行/渠道/网络" min-width="130">
              <template #default="{ row }">
                {{ row.bankName || row.network || '-' }}
              </template>
            </el-table-column>
            <el-table-column label="户名" min-width="110">
              <template #default="{ row }">
                {{ row.accountName || '-' }}
              </template>
            </el-table-column>
            <el-table-column label="卡号 / 地址" min-width="180" show-overflow-tooltip>
              <template #default="{ row }">
                {{ row.cardNo || row.accountNo || '-' }}
              </template>
            </el-table-column>
            <el-table-column label="绑定时间" width="160">
              <template #default="{ row }">
                {{ formatDateTime(row.createTime || row.createdAt) }}
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80" align="center" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-perm="'member:risk:save'"
                  type="danger"
                  link
                  size="small"
                  @click="handleUnbindBankCard(row)"
                >
                  解绑
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="下级成员列表" name="subordinates">
          <el-table v-loading="subordinatesLoading" :data="subordinates" border stripe size="small">
            <el-table-column label="会员 ID" width="90">
              <template #default="{ row }">
                {{ row.userId ?? row.id ?? '-' }}
              </template>
            </el-table-column>
            <el-table-column label="会员账号" min-width="130">
              <template #default="{ row }">
                {{ row.username || row.account || '-' }}
              </template>
            </el-table-column>
            <el-table-column label="昵称" min-width="110">
              <template #default="{ row }">
                {{ row.nickname || '-' }}
              </template>
            </el-table-column>
            <el-table-column label="层级" width="80" align="center">
              <template #default="{ row }">
                {{ row.level ?? row.tier ?? 1 }} 级
              </template>
            </el-table-column>
            <el-table-column label="状态" width="80" align="center">
              <template #default="{ row }">
                <el-tag :type="row.status === 0 ? 'danger' : 'success'" size="small">
                  {{ row.status === 0 ? '冻结' : '正常' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="注册时间" width="160">
              <template #default="{ row }">
                {{ formatDateTime(row.createTime || row.createdAt) }}
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="账变流水" name="ledgers">
          <el-table v-loading="ledgersLoading" :data="detailLedgers" border stripe size="small">
            <template #empty><el-empty description="暂无账变流水" :image-size="50" /></template>
            <el-table-column prop="ledgerNo" label="流水号" min-width="150" show-overflow-tooltip />
            <el-table-column prop="bizType" label="业务类型" width="120" show-overflow-tooltip />
            <el-table-column label="变动金额" width="115" align="right">
              <template #default="{ row }">
                <span :class="Number(row.delta) >= 0 ? 'amount-positive' : 'amount-negative'">
                  {{ Number(row.delta) > 0 ? `+${formatAmount(row.delta, 2)}` : formatAmount(row.delta, 2) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="变动后余额" width="115" align="right">
              <template #default="{ row }">{{ formatAmount(row.balanceAfter, 2) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="130" show-overflow-tooltip>
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="时间" width="155">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="充提记录" name="recharge-withdraw">
          <div v-loading="rwLoading" class="space-y-4">
            <div>
              <div class="mb-2 text-xs font-semibold text-slate-600 dark:text-slate-300">
                最近充值记录（{{ detailRecharges.length }}）
              </div>
              <el-table :data="detailRecharges" border stripe size="small">
                <template #empty><el-empty description="暂无充值记录" :image-size="45" /></template>
                <el-table-column prop="orderNo" label="充值单号" min-width="150" show-overflow-tooltip />
                <el-table-column prop="channelName" label="渠道" width="110" show-overflow-tooltip />
                <el-table-column label="金额" width="110" align="right">
                  <template #default="{ row }">
                    <span class="amount-positive">{{ formatAmount(row.amount, 2) }}</span>
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="85" align="center">
                  <template #default="{ row }">
                    <el-tag :type="rechargeStatusMeta(row.status).type" size="small">
                      {{ rechargeStatusMeta(row.status).text }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="时间" width="155">
                  <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
                </el-table-column>
              </el-table>
            </div>

            <div>
              <div class="mb-2 text-xs font-semibold text-slate-600 dark:text-slate-300">
                最近提现记录（{{ detailWithdraws.length }}）
              </div>
              <el-table :data="detailWithdraws" border stripe size="small">
                <template #empty><el-empty description="暂无提现记录" :image-size="45" /></template>
                <el-table-column prop="orderNo" label="提现单号" min-width="150" show-overflow-tooltip />
                <el-table-column label="金额" width="110" align="right">
                  <template #default="{ row }">
                    <span class="amount-negative">{{ formatAmount(row.amount, 2) }}</span>
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="90" align="center">
                  <template #default="{ row }">
                    <el-tag :type="withdrawStatusMeta(row.status).type" size="small">
                      {{ withdrawStatusMeta(row.status).text }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip>
                  <template #default="{ row }">{{ row.remark || '-' }}</template>
                </el-table-column>
                <el-table-column label="时间" width="155">
                  <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
                </el-table-column>
              </el-table>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-drawer>

    <BatchResultDialog
      v-model="batchResultVisible"
      title="会员批量操作结果"
      :result="batchResult"
    />
  </div>
</template>
