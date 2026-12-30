<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  Check,
  Close,
  Delete,
  Download,
  Edit,
  Money,
  Plus,
  Refresh,
  Search
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import Decimal from 'decimal.js'
import {
  auditAgentApplication,
  deletePartnerTier,
  fetchAgentApplications,
  fetchAgentDirectPanorama,
  fetchPartnerTiers,
  fetchProfitRebateRecords,
  formatRatePercent,
  previewProfitRebate,
  savePartnerTier,
  settleProfitRebate
} from '@/api/growth'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import type {
  AgentApplicationRecord,
  AgentDirectMemberRecord,
  AgentDirectPanoramaResponse,
  PageResult,
  PartnerTierRecord,
  ProfitRebateRecord
} from '@/types/api'
import { exportToCsv } from '@/utils/csv'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

type TabKey = 'applications' | 'partner-tiers' | 'profit-rebate' | 'direct-query'

const activeTab = ref<TabKey>('applications')

// 会员全景抽屉
const drawerVisible = ref(false)
const drawerUserId = ref<string | number | null>(null)
const drawerAccount = ref('')

function openMemberDrawer(userId?: string | number | null, account?: string): void {
  drawerUserId.value = userId ?? null
  drawerAccount.value = account || ''
  drawerVisible.value = true
}

function unwrapList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function currentMonthKey(): string {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  return `${y}-${m}`
}

// ==================== Tab 1: 代理申请审核 ====================
const appLoading = ref(false)
const appRows = ref<AgentApplicationRecord[]>([])
const appTotal = ref(0)
const appQuery = reactive({
  account: '',
  status: '',
  pageNo: 1,
  pageSize: 20
})

const auditDialogVisible = ref(false)
const auditSubmitting = ref(false)
const auditTarget = ref<AgentApplicationRecord | null>(null)
const auditForm = reactive({
  action: 'APPROVE' as 'APPROVE' | 'REJECT',
  auditRemark: ''
})

function appStatusMeta(status: string): { text: string; type: 'warning' | 'success' | 'danger' | 'info' } {
  if (status === 'PENDING') return { text: '待审核', type: 'warning' }
  if (status === 'APPROVED') return { text: '已通过', type: 'success' }
  if (status === 'REJECTED') return { text: '已驳回', type: 'danger' }
  return { text: status || '-', type: 'info' }
}

async function loadApplications(): Promise<void> {
  appLoading.value = true
  try {
    const res = await fetchAgentApplications({
      pageNo: appQuery.pageNo,
      pageSize: appQuery.pageSize,
      account: appQuery.account.trim() || undefined,
      status: appQuery.status || undefined
    })
    if (Array.isArray(res)) {
      appRows.value = res
      appTotal.value = res.length
    } else {
      appRows.value = extractPageList(res)
      appTotal.value = Number(res.total ?? appRows.value.length)
    }
  } finally {
    appLoading.value = false
  }
}

function resetAppQuery(): void {
  appQuery.account = ''
  appQuery.status = ''
  appQuery.pageNo = 1
  void loadApplications()
}

function openAuditDialog(row: AgentApplicationRecord, action: 'APPROVE' | 'REJECT'): void {
  auditTarget.value = row
  auditForm.action = action
  auditForm.auditRemark = ''
  auditDialogVisible.value = true
}

async function submitAudit(): Promise<void> {
  if (!auditTarget.value) return
  if (auditForm.action === 'REJECT' && !auditForm.auditRemark.trim()) {
    ElMessage.warning('驳回申请时请填写审核备注原因')
    return
  }
  auditSubmitting.value = true
  try {
    await auditAgentApplication(auditTarget.value.id, {
      action: auditForm.action,
      status: auditForm.action === 'APPROVE' ? 'APPROVED' : 'REJECTED',
      auditRemark: auditForm.auditRemark.trim(),
      remark: auditForm.auditRemark.trim()
    })
    ElMessage.success(auditForm.action === 'APPROVE' ? '已审核通过该代理申请' : '已驳回该代理申请')
    auditDialogVisible.value = false
    await loadApplications()
  } finally {
    auditSubmitting.value = false
  }
}

// ==================== Tab 2: 团队合伙人阶梯 ====================
const tierLoading = ref(false)
const tierRows = ref<PartnerTierRecord[]>([])
const tierLoaded = ref(false)
const tierDialogVisible = ref(false)
const tierSubmitting = ref(false)
const tierIsEdit = ref(false)
const tierFormRef = ref<FormInstance>()

const tierForm = reactive({
  id: null as string | number | null,
  tierName: '',
  minActiveMembers: 3,
  minTeamBet: 5000,
  bonusAmount: 88,
  sortOrder: 1,
  status: 1
})

const tierRules: FormRules = {
  tierName: [{ required: true, message: '请输入阶梯名称', trigger: 'blur' }],
  minActiveMembers: [{ required: true, message: '请输入有效活跃直属人数门槛', trigger: 'blur' }],
  minTeamBet: [{ required: true, message: '请输入团队累计投注门槛', trigger: 'blur' }],
  bonusAmount: [{ required: true, message: '请输入达标奖励金额', trigger: 'blur' }]
}

async function loadPartnerTiers(): Promise<void> {
  tierLoading.value = true
  try {
    tierRows.value = unwrapList(await fetchPartnerTiers())
    tierLoaded.value = true
  } finally {
    tierLoading.value = false
  }
}

function openCreateTier(): void {
  tierIsEdit.value = false
  tierForm.id = null
  tierForm.tierName = ''
  tierForm.minActiveMembers = 10
  tierForm.minTeamBet = 30000
  tierForm.bonusAmount = 388
  tierForm.sortOrder = tierRows.value.length + 1
  tierForm.status = 1
  tierDialogVisible.value = true
  tierFormRef.value?.clearValidate()
}

function openEditTier(row: PartnerTierRecord): void {
  tierIsEdit.value = true
  tierForm.id = row.id
  tierForm.tierName = row.tierName
  tierForm.minActiveMembers = Number(row.minActiveMembers ?? 0)
  tierForm.minTeamBet = Number(row.minTeamBet ?? 0)
  tierForm.bonusAmount = Number(row.bonusAmount ?? 0)
  tierForm.sortOrder = Number(row.sortOrder ?? 0)
  tierForm.status = Number(row.status ?? 1)
  tierDialogVisible.value = true
  tierFormRef.value?.clearValidate()
}

async function submitTierForm(): Promise<void> {
  if (!tierFormRef.value) return
  const valid = await tierFormRef.value.validate().catch(() => false)
  if (!valid) return
  tierSubmitting.value = true
  try {
    await savePartnerTier({
      id: tierIsEdit.value && tierForm.id !== null ? tierForm.id : undefined,
      tierName: tierForm.tierName.trim(),
      minActiveMembers: Number(tierForm.minActiveMembers),
      minTeamBet: Number(tierForm.minTeamBet),
      bonusAmount: Number(tierForm.bonusAmount),
      sortOrder: Number(tierForm.sortOrder),
      status: tierForm.status
    })
    ElMessage.success(tierIsEdit.value ? '合伙人阶梯更新成功' : '合伙人阶梯新增成功')
    tierDialogVisible.value = false
    await loadPartnerTiers()
  } finally {
    tierSubmitting.value = false
  }
}

async function handleDeleteTier(row: PartnerTierRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除合伙人阶梯「${row.tierName}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deletePartnerTier(row.id)
    ElMessage.success('合伙人阶梯已删除')
    await loadPartnerTiers()
  } catch (err) {
    if (err !== 'cancel') return
  }
}

// ==================== Tab 3: 净负盈利返佣结算 ====================
const rebateLoading = ref(false)
const rebateLoaded = ref(false)
const rebateRows = ref<ProfitRebateRecord[]>([])
const rebateTotal = ref(0)
const rebateQuery = reactive({
  periodKey: currentMonthKey(),
  agentAccount: '',
  status: '',
  pageNo: 1,
  pageSize: 20
})

const settleDialogVisible = ref(false)
const previewLoading = ref(false)
const settleSubmitting = ref(false)
const previewRows = ref<ProfitRebateRecord[]>([])
const previewDone = ref(false)
const settleForm = reactive({
  periodKey: currentMonthKey(),
  rebateRatePercent: 30,
  agentAccount: ''
})

const rebateSummary = computed(() => {
  let teamBet = new Decimal(0)
  let teamWin = new Decimal(0)
  let netProfit = new Decimal(0)
  let rebateAmt = new Decimal(0)
  for (const row of rebateRows.value) {
    teamBet = teamBet.plus(row.teamBet || 0)
    teamWin = teamWin.plus(row.teamWin || 0)
    netProfit = netProfit.plus(row.netProfitLoss || 0)
    rebateAmt = rebateAmt.plus(row.rebateAmount || 0)
  }
  return {
    teamBet: teamBet.toFixed(2),
    teamWin: teamWin.toFixed(2),
    netProfit: netProfit.toFixed(2),
    netProfitRaw: netProfit,
    rebateAmt: rebateAmt.toFixed(2)
  }
})

const previewTotalRebate = computed(() => {
  let total = new Decimal(0)
  for (const row of previewRows.value) {
    total = total.plus(row.rebateAmount || 0)
  }
  return total.toFixed(2)
})

async function loadProfitRebates(): Promise<void> {
  rebateLoading.value = true
  try {
    const res = await fetchProfitRebateRecords({
      pageNo: rebateQuery.pageNo,
      pageSize: rebateQuery.pageSize,
      periodKey: rebateQuery.periodKey || undefined,
      agentAccount: rebateQuery.agentAccount.trim() || undefined,
      status: rebateQuery.status || undefined
    })
    if (Array.isArray(res)) {
      rebateRows.value = res
      rebateTotal.value = res.length
    } else {
      rebateRows.value = extractPageList(res)
      rebateTotal.value = Number(res.total ?? rebateRows.value.length)
    }
    rebateLoaded.value = true
  } finally {
    rebateLoading.value = false
  }
}

function resetRebateQuery(): void {
  rebateQuery.periodKey = currentMonthKey()
  rebateQuery.agentAccount = ''
  rebateQuery.status = ''
  rebateQuery.pageNo = 1
  void loadProfitRebates()
}

function openSettleDialog(): void {
  settleForm.periodKey = rebateQuery.periodKey || currentMonthKey()
  settleForm.rebateRatePercent = 30
  settleForm.agentAccount = ''
  previewRows.value = []
  previewDone.value = false
  settleDialogVisible.value = true
}

function buildSettlePayload() {
  const rateDecimal = new Decimal(settleForm.rebateRatePercent || 0).div(100).toNumber()
  return {
    periodKey: settleForm.periodKey,
    rebateRate: rateDecimal,
    agentAccount: settleForm.agentAccount.trim() || undefined
  }
}

async function handlePreviewSettle(): Promise<void> {
  if (!settleForm.periodKey) {
    ElMessage.warning('请选择结算周期')
    return
  }
  previewLoading.value = true
  try {
    const res = await previewProfitRebate(buildSettlePayload())
    previewRows.value = Array.isArray(res) ? res : []
    previewDone.value = true
    if (previewRows.value.length === 0) {
      ElMessage.info('该周期暂无符合条件的待结算代理记录')
    }
  } finally {
    previewLoading.value = false
  }
}

async function handleConfirmSettle(): Promise<void> {
  if (!settleForm.periodKey) {
    ElMessage.warning('请选择结算周期')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认正式结算周期「${settleForm.periodKey}」（分成比例 ${settleForm.rebateRatePercent}%）的净负盈利返佣吗？结算后将写入台账并自动派发佣金（负盈利结转下期）。`,
      '正式结算确认',
      {
        confirmButtonText: '确认结算',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    settleSubmitting.value = true
    await settleProfitRebate(buildSettlePayload())
    ElMessage.success('净负盈利返佣结算成功')
    settleDialogVisible.value = false
    rebateQuery.periodKey = settleForm.periodKey
    await loadProfitRebates()
  } catch (err) {
    if (err !== 'cancel') return
  } finally {
    settleSubmitting.value = false
  }
}

function handleExportRebatesCsv(): void {
  if (rebateRows.value.length === 0) {
    ElMessage.warning('暂无可导出的返佣结算台账')
    return
  }
  exportToCsv(
    `profit-rebate-${rebateQuery.periodKey || 'all'}.csv`,
    [
      '结算周期',
      '代理ID',
      '代理账号',
      '团队有效投注',
      '团队总派彩',
      '平台净盈亏',
      '上期结转',
      '分成比例',
      '实发佣金',
      '状态',
      '结算时间'
    ],
    rebateRows.value.map((r) => [
      r.periodKey,
      r.agentUserId,
      r.agentAccount || r.account || '-',
      formatAmount(r.teamBet),
      formatAmount(r.teamWin),
      formatAmount(r.netProfitLoss),
      formatAmount(r.carryOverPrev),
      formatRatePercent(r.rebateRate),
      formatAmount(r.rebateAmount),
      r.status === 'SETTLED' ? '已结算' : '结转下期',
      formatDateTime(r.createTime)
    ])
  )
  ElMessage.success('净负盈利返佣台账 CSV 导出成功')
}

// ==================== Tab 4: 代理直属穿透查询 ====================
const directLoading = ref(false)
const directAccountInput = ref('')
const directPanorama = ref<AgentDirectPanoramaResponse | null>(null)
const directSearched = ref(false)

const directMembers = computed<AgentDirectMemberRecord[]>(() => {
  const p = directPanorama.value
  if (!p) return []
  return p.directMembers ?? p.members ?? p.list ?? []
})

async function handleDirectQuery(): Promise<void> {
  const account = directAccountInput.value.trim()
  if (!account) {
    ElMessage.warning('请输入要查询的代理账号')
    return
  }
  directLoading.value = true
  try {
    directPanorama.value = await fetchAgentDirectPanorama({ account })
    directSearched.value = true
  } finally {
    directLoading.value = false
  }
}

function handleExportDirectCsv(): void {
  if (directMembers.value.length === 0) {
    ElMessage.warning('暂无可导出的直属下级数据')
    return
  }
  exportToCsv(
    `agent-direct-${directPanorama.value?.agentAccount || directAccountInput.value || 'list'}.csv`,
    ['会员ID', '会员账号', '层级', '累计充值', '累计提现', '有效投注', '累计派彩', '净盈亏', '状态', '注册时间'],
    directMembers.value.map((m) => [
      m.userId,
      m.account,
      m.level ?? m.distance ?? 1,
      formatAmount(m.totalRecharge),
      formatAmount(m.totalWithdraw),
      formatAmount(m.validBet ?? m.totalBet),
      formatAmount(m.totalWin),
      formatAmount(m.netProfitLoss),
      m.status === 0 ? '冻结' : '正常',
      formatDateTime(m.registerTime || m.createTime)
    ])
  )
  ElMessage.success('代理直属明细 CSV 导出成功')
}

watch(activeTab, (tab) => {
  if (tab === 'partner-tiers' && !tierLoaded.value) void loadPartnerTiers()
  if (tab === 'profit-rebate' && !rebateLoaded.value) void loadProfitRebates()
})

onMounted(() => {
  void loadApplications()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <!-- Tab 1: 代理申请审核 -->
      <el-tab-pane label="代理申请审核" name="applications">
        <div class="search-bar">
          <el-input
            v-model="appQuery.account"
            placeholder="会员账号"
            clearable
            style="width: 200px"
            @keyup.enter="() => { appQuery.pageNo = 1; loadApplications() }"
          />
          <el-select
            v-model="appQuery.status"
            placeholder="全部状态"
            clearable
            style="width: 140px"
            @change="() => { appQuery.pageNo = 1; loadApplications() }"
          >
            <el-option label="待审核" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已驳回" value="REJECTED" />
          </el-select>
          <el-button
            type="primary"
            :icon="Search"
            :loading="appLoading"
            @click="() => { appQuery.pageNo = 1; loadApplications() }"
          >
            查询
          </el-button>
          <el-button :icon="Refresh" @click="resetAppQuery">重置</el-button>
        </div>

        <el-table v-loading="appLoading" :data="appRows" border stripe>
          <template #empty><el-empty description="暂无代理申请记录" /></template>
          <el-table-column prop="id" label="申请ID" width="85" />
          <el-table-column label="申请会员" min-width="140">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openMemberDrawer(row.userId, row.account)"
              >
                {{ row.account }} (#{{ row.userId }})
              </el-button>
            </template>
          </el-table-column>
          <el-table-column prop="contactInfo" label="联系方式" min-width="150" show-overflow-tooltip />
          <el-table-column prop="promoPlan" label="推广渠道与计划" min-width="220" show-overflow-tooltip />
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="appStatusMeta(row.status).type">
                {{ appStatusMeta(row.status).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="审核人" width="110">
            <template #default="{ row }">{{ row.auditBy || '-' }}</template>
          </el-table-column>
          <el-table-column label="审核备注" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">{{ row.auditRemark || '-' }}</template>
          </el-table-column>
          <el-table-column label="申请时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="审核时间" width="165">
            <template #default="{ row }">{{ row.auditTime ? formatDateTime(row.auditTime) : '-' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING'">
                <el-button
                  v-perm="'growth:agent:save'"
                  link
                  type="success"
                  :icon="Check"
                  @click="openAuditDialog(row, 'APPROVE')"
                >
                  通过
                </el-button>
                <el-button
                  v-perm="'growth:agent:save'"
                  link
                  type="danger"
                  :icon="Close"
                  @click="openAuditDialog(row, 'REJECT')"
                >
                  驳回
                </el-button>
              </template>
              <span v-else class="text-xs text-slate-400">已处理</span>
            </template>
          </el-table-column>
        </el-table>

        <div class="mt-4 flex justify-end">
          <el-pagination
            v-model:current-page="appQuery.pageNo"
            v-model:page-size="appQuery.pageSize"
            layout="total, sizes, prev, pager, next"
            :total="appTotal"
            @change="loadApplications"
          />
        </div>
      </el-tab-pane>

      <!-- Tab 2: 团队合伙人阶梯 -->
      <el-tab-pane label="团队合伙人阶梯" name="partner-tiers">
        <div class="search-bar" style="justify-content: space-between">
          <div class="text-sm text-slate-500">
            达标门槛同时校验「有效活跃直属成员」与「团队累计有效投注」
          </div>
          <div class="flex items-center gap-2">
            <el-button :icon="Refresh" :loading="tierLoading" @click="loadPartnerTiers">刷新</el-button>
            <el-button
              v-perm="'growth:agent:save'"
              type="primary"
              :icon="Plus"
              @click="openCreateTier"
            >
              新增阶梯
            </el-button>
          </div>
        </div>

        <el-table v-loading="tierLoading" :data="tierRows" border stripe>
          <template #empty><el-empty description="暂未配置团队合伙人阶梯" /></template>
          <el-table-column prop="id" label="ID" width="75" />
          <el-table-column prop="tierName" label="阶梯名称" min-width="150">
            <template #default="{ row }">
              <el-tag type="warning" effect="plain">{{ row.tierName }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="minActiveMembers" label="有效活跃直属门槛(人)" width="170" align="right" />
          <el-table-column label="团队有效投注门槛" min-width="160" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ formatAmount(row.minTeamBet) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="达标奖励金额" min-width="150" align="right">
            <template #default="{ row }">
              <span class="amount-positive font-semibold">{{ formatAmount(row.bonusAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="85" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="155" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'growth:agent:save'"
                link
                type="primary"
                :icon="Edit"
                @click="openEditTier(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'growth:agent:save'"
                link
                type="danger"
                :icon="Delete"
                @click="handleDeleteTier(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 3: 净负盈利返佣结算 -->
      <el-tab-pane label="净负盈利返佣结算" name="profit-rebate">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-date-picker
              v-model="rebateQuery.periodKey"
              type="month"
              value-format="YYYY-MM"
              placeholder="结算周期"
              style="width: 150px"
            />
            <el-input
              v-model="rebateQuery.agentAccount"
              placeholder="代理账号"
              clearable
              style="width: 180px"
              @keyup.enter="() => { rebateQuery.pageNo = 1; loadProfitRebates() }"
            />
            <el-select
              v-model="rebateQuery.status"
              placeholder="结算状态"
              clearable
              style="width: 130px"
            >
              <el-option label="已结算" value="SETTLED" />
              <el-option label="结转下期" value="CARRY_OVER" />
            </el-select>
            <el-button
              type="primary"
              :icon="Search"
              :loading="rebateLoading"
              @click="() => { rebateQuery.pageNo = 1; loadProfitRebates() }"
            >
              查询
            </el-button>
            <el-button :icon="Refresh" @click="resetRebateQuery">重置</el-button>
          </div>
          <div class="flex items-center gap-2">
            <el-button
              type="success"
              :icon="Download"
              :disabled="rebateRows.length === 0"
              @click="handleExportRebatesCsv"
            >
              导出 CSV
            </el-button>
            <el-button
              v-perm="'growth:agent:save'"
              type="warning"
              :icon="Money"
              @click="openSettleDialog"
            >
              试算 / 正式结算
            </el-button>
          </div>
        </div>

        <div class="summary-strip">
          <span>当前页汇总：</span>
          <span>团队投注 <b>{{ rebateSummary.teamBet }}</b></span>
          <span>团队派彩 <b>{{ rebateSummary.teamWin }}</b></span>
          <span>
            平台净盈亏
            <b :class="rebateSummary.netProfitRaw.gte(0) ? 'amount-positive' : 'amount-negative'">
              {{ rebateSummary.netProfit }}
            </b>
          </span>
          <span>实发佣金 <b class="amount-positive">{{ rebateSummary.rebateAmt }}</b></span>
        </div>

        <el-table v-loading="rebateLoading" :data="rebateRows" border stripe>
          <template #empty><el-empty description="暂无净负盈利返佣结算记录" /></template>
          <el-table-column prop="periodKey" label="结算周期" width="110" align="center" />
          <el-table-column label="代理账号" min-width="140">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openMemberDrawer(row.agentUserId, row.agentAccount || row.account)"
              >
                {{ row.agentAccount || row.account || `ID:${row.agentUserId}` }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="团队有效投注" min-width="130" align="right">
            <template #default="{ row }">{{ formatAmount(row.teamBet) }}</template>
          </el-table-column>
          <el-table-column label="团队总派彩" min-width="130" align="right">
            <template #default="{ row }">{{ formatAmount(row.teamWin) }}</template>
          </el-table-column>
          <el-table-column label="平台净盈亏" min-width="130" align="right">
            <template #default="{ row }">
              <span :class="Number(row.netProfitLoss) >= 0 ? 'amount-positive' : 'amount-negative'">
                {{ formatAmount(row.netProfitLoss) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="上期结转" min-width="120" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ formatAmount(row.carryOverPrev) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="分成比例" width="100" align="right">
            <template #default="{ row }">{{ formatRatePercent(row.rebateRate) }}</template>
          </el-table-column>
          <el-table-column label="实发佣金" min-width="125" align="right">
            <template #default="{ row }">
              <span class="amount-positive font-semibold">{{ formatAmount(row.rebateAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="105" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 'SETTLED' ? 'success' : 'warning'">
                {{ row.status === 'SETTLED' ? '已结算' : '结转下期' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="结算时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
        </el-table>

        <div class="mt-4 flex justify-end">
          <el-pagination
            v-model:current-page="rebateQuery.pageNo"
            v-model:page-size="rebateQuery.pageSize"
            layout="total, sizes, prev, pager, next"
            :total="rebateTotal"
            @change="loadProfitRebates"
          />
        </div>
      </el-tab-pane>

      <!-- Tab 4: 代理直属穿透查询 -->
      <el-tab-pane label="代理直属穿透查询" name="direct-query">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-input
              v-model="directAccountInput"
              placeholder="输入代理账号（精准匹配）"
              clearable
              style="width: 260px"
              @keyup.enter="handleDirectQuery"
            />
            <el-button
              type="primary"
              :icon="Search"
              :loading="directLoading"
              @click="handleDirectQuery"
            >
              穿透查询
            </el-button>
          </div>
          <el-button
            type="success"
            :icon="Download"
            :disabled="directMembers.length === 0"
            @click="handleExportDirectCsv"
          >
            导出直属明细 CSV
          </el-button>
        </div>

        <div v-loading="directLoading" class="space-y-4">
          <template v-if="directPanorama">
            <!-- 团队全景概览卡片 -->
            <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
              <div class="kpi-box">
                <div class="kpi-label">代理账号</div>
                <div class="mt-1 flex items-center gap-2">
                  <el-button
                    link
                    type="primary"
                    class="text-base font-bold"
                    @click="openMemberDrawer(directPanorama.agentUserId, directPanorama.agentAccount)"
                  >
                    {{ directPanorama.agentAccount || directAccountInput }}
                  </el-button>
                  <el-tag v-if="directPanorama.vipLevel !== undefined" size="small" type="warning">
                    VIP{{ directPanorama.vipLevel }}
                  </el-tag>
                </div>
              </div>
              <div class="kpi-box">
                <div class="kpi-label">直属人数 / 团队总人数</div>
                <div class="kpi-val text-blue-600">
                  {{ directPanorama.directCount ?? directMembers.length }} / {{ directPanorama.teamCount ?? directMembers.length }}
                </div>
              </div>
              <div class="kpi-box">
                <div class="kpi-label">团队总充值 / 总提现</div>
                <div class="mt-1 text-sm font-semibold tabular-nums">
                  <span class="amount-positive">{{ formatAmount(directPanorama.totalTeamRecharge) }}</span>
                  <span class="mx-1 text-slate-400">/</span>
                  <span class="amount-negative">{{ formatAmount(directPanorama.totalTeamWithdraw) }}</span>
                </div>
              </div>
              <div class="kpi-box">
                <div class="kpi-label">团队累计有效投注</div>
                <div class="kpi-val text-indigo-600">
                  {{ formatAmount(directPanorama.totalTeamBet) }}
                </div>
              </div>
              <div class="kpi-box">
                <div class="kpi-label">团队总派彩</div>
                <div class="kpi-val text-slate-700">
                  {{ formatAmount(directPanorama.totalTeamWin) }}
                </div>
              </div>
              <div class="kpi-box">
                <div class="kpi-label">团队平台净盈亏</div>
                <div
                  class="kpi-val"
                  :class="Number(directPanorama.netProfitLoss ?? 0) >= 0 ? 'amount-positive' : 'amount-negative'"
                >
                  {{ formatAmount(directPanorama.netProfitLoss) }}
                </div>
              </div>
              <div class="kpi-box">
                <div class="kpi-label">累计返佣总额</div>
                <div class="kpi-val text-emerald-600">
                  {{ formatAmount(directPanorama.totalRebate) }}
                </div>
              </div>
              <div class="kpi-box">
                <div class="kpi-label">直属成员数</div>
                <div class="kpi-val text-slate-700">{{ directMembers.length }} 人</div>
              </div>
            </div>

            <el-table :data="directMembers" border stripe>
              <template #empty><el-empty description="该代理暂无直属下级成员" /></template>
              <el-table-column prop="userId" label="会员ID" width="90" />
              <el-table-column label="会员账号" min-width="140">
                <template #default="{ row }">
                  <el-button
                    link
                    type="primary"
                    @click="openMemberDrawer(row.userId, row.account)"
                  >
                    {{ row.account }}
                  </el-button>
                </template>
              </el-table-column>
              <el-table-column label="层级" width="80" align="center">
                <template #default="{ row }">
                  <el-tag size="small" type="info">L{{ row.level ?? row.distance ?? 1 }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="累计充值" min-width="125" align="right">
                <template #default="{ row }">
                  <span class="amount-positive">{{ formatAmount(row.totalRecharge) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="累计提现" min-width="125" align="right">
                <template #default="{ row }">
                  <span class="amount-negative">{{ formatAmount(row.totalWithdraw) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="有效投注" min-width="125" align="right">
                <template #default="{ row }">
                  {{ formatAmount(row.validBet ?? row.totalBet) }}
                </template>
              </el-table-column>
              <el-table-column label="累计派彩" min-width="125" align="right">
                <template #default="{ row }">{{ formatAmount(row.totalWin) }}</template>
              </el-table-column>
              <el-table-column label="净盈亏" min-width="125" align="right">
                <template #default="{ row }">
                  <span :class="Number(row.netProfitLoss ?? 0) >= 0 ? 'amount-positive' : 'amount-negative'">
                    {{ formatAmount(row.netProfitLoss) }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="85" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.status === 0 ? 'danger' : 'success'" size="small">
                    {{ row.status === 0 ? '冻结' : '正常' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="注册时间" width="165">
                <template #default="{ row }">
                  {{ formatDateTime(row.registerTime || row.createTime) }}
                </template>
              </el-table-column>
            </el-table>
          </template>
          <el-empty
            v-else
            :description="directSearched ? '未找到该代理的团队数据' : '请输入代理账号后点击穿透查询，查看团队全景与直属明细'"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 审核代理申请弹窗 -->
    <el-dialog
      v-model="auditDialogVisible"
      :title="auditForm.action === 'APPROVE' ? '审核通过代理申请' : '驳回代理申请'"
      width="480px"
      destroy-on-close
    >
      <el-form label-width="90px">
        <el-form-item label="申请会员">
          <span class="font-semibold">
            {{ auditTarget?.account }} (#{{ auditTarget?.userId }})
          </span>
        </el-form-item>
        <el-form-item label="联系方式">
          <span>{{ auditTarget?.contactInfo || '-' }}</span>
        </el-form-item>
        <el-form-item label="推广计划">
          <span class="text-slate-600">{{ auditTarget?.promoPlan || '-' }}</span>
        </el-form-item>
        <el-form-item :label="auditForm.action === 'REJECT' ? '驳回原因' : '审核备注'">
          <el-input
            v-model="auditForm.auditRemark"
            type="textarea"
            :rows="3"
            :placeholder="auditForm.action === 'REJECT' ? '请填写驳回原因（必填）' : '选填，如授信等级或沟通备注'"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="auditDialogVisible = false">取消</el-button>
        <el-button
          :type="auditForm.action === 'APPROVE' ? 'success' : 'danger'"
          :loading="auditSubmitting"
          @click="submitAudit"
        >
          {{ auditForm.action === 'APPROVE' ? '确认通过' : '确认驳回' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 新增/编辑合伙人阶梯弹窗 -->
    <el-dialog
      v-model="tierDialogVisible"
      :title="tierIsEdit ? '编辑合伙人阶梯' : '新增合伙人阶梯'"
      width="500px"
      destroy-on-close
    >
      <el-form ref="tierFormRef" :model="tierForm" :rules="tierRules" label-width="140px">
        <el-form-item label="阶梯名称" prop="tierName">
          <el-input v-model="tierForm.tierName" placeholder="例如：铂金合伙人" />
        </el-form-item>
        <el-form-item label="活跃直属门槛(人)" prop="minActiveMembers">
          <el-input-number v-model="tierForm.minActiveMembers" :min="1" :max="100000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="团队有效投注门槛" prop="minTeamBet">
          <el-input-number v-model="tierForm.minTeamBet" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="达标奖励金额" prop="bonusAmount">
          <el-input-number v-model="tierForm.bonusAmount" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="排序权重" prop="sortOrder">
          <el-input-number v-model="tierForm.sortOrder" :min="0" :max="999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="启用状态" prop="status">
          <el-radio-group v-model="tierForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="tierDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="tierSubmitting" @click="submitTierForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 净负盈利返佣试算与正式结算弹窗 -->
    <el-dialog
      v-model="settleDialogVisible"
      title="净负盈利返佣试算与正式结算"
      width="860px"
      destroy-on-close
    >
      <div class="search-bar" style="margin-bottom: 14px">
        <el-date-picker
          v-model="settleForm.periodKey"
          type="month"
          value-format="YYYY-MM"
          placeholder="选择结算周期"
          :clearable="false"
          style="width: 150px"
        />
        <div class="flex items-center gap-2">
          <span class="text-sm text-slate-600">分成比例(%)</span>
          <el-input-number
            v-model="settleForm.rebateRatePercent"
            :min="1"
            :max="100"
            :precision="2"
            style="width: 120px"
          />
        </div>
        <el-input
          v-model="settleForm.agentAccount"
          placeholder="指定代理账号（留空则全部）"
          clearable
          style="width: 210px"
        />
        <el-button type="primary" :loading="previewLoading" @click="handlePreviewSettle">
          试算预览
        </el-button>
      </div>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        style="margin-bottom: 12px"
        title="结算规则：平台净盈亏 = 团队有效投注 - 团队总派彩；仅当（本期净盈亏 + 上期结转）> 0 时实发佣金，否则结转至下期（Carry-Over）。"
      />

      <div v-if="previewDone" class="summary-strip">
        <span>试算结果：共 <b>{{ previewRows.length }}</b> 位代理</span>
        <span>预计实发佣金总额 <b class="amount-positive">{{ previewTotalRebate }}</b></span>
      </div>

      <el-table v-loading="previewLoading" :data="previewRows" border stripe max-height="360">
        <template #empty>
          <el-empty :description="previewDone ? '该周期暂无符合条件的代理记录' : '点击上方「试算预览」查看结算明细'" />
        </template>
        <el-table-column label="代理账号" min-width="130">
          <template #default="{ row }">
            {{ row.agentAccount || row.account || `ID:${row.agentUserId}` }}
          </template>
        </el-table-column>
        <el-table-column label="团队投注" width="115" align="right">
          <template #default="{ row }">{{ formatAmount(row.teamBet) }}</template>
        </el-table-column>
        <el-table-column label="团队派彩" width="115" align="right">
          <template #default="{ row }">{{ formatAmount(row.teamWin) }}</template>
        </el-table-column>
        <el-table-column label="平台净盈亏" width="115" align="right">
          <template #default="{ row }">
            <span :class="Number(row.netProfitLoss) >= 0 ? 'amount-positive' : 'amount-negative'">
              {{ formatAmount(row.netProfitLoss) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="上期结转" width="110" align="right">
          <template #default="{ row }">{{ formatAmount(row.carryOverPrev) }}</template>
        </el-table-column>
        <el-table-column label="预计佣金" width="115" align="right">
          <template #default="{ row }">
            <span class="amount-positive font-semibold">{{ formatAmount(row.rebateAmount) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="95" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 'SETTLED' ? 'success' : 'warning'" size="small">
              {{ row.status === 'SETTLED' ? '实发' : '结转' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>

      <template #footer>
        <el-button @click="settleDialogVisible = false">关闭</el-button>
        <el-button
          type="warning"
          :loading="settleSubmitting"
          :disabled="!previewDone || previewRows.length === 0"
          @click="handleConfirmSettle"
        >
          确认正式结算
        </el-button>
      </template>
    </el-dialog>

    <!-- 会员全景档案抽屉 -->
    <MemberQuickDrawer
      v-model="drawerVisible"
      :user-id="drawerUserId"
      :account="drawerAccount"
    />
  </div>
</template>

<style scoped>
.summary-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  padding: 10px 14px;
  margin-bottom: 14px;
  border-radius: 6px;
  background-color: #f8fafc;
  border: 1px solid #e2e8f0;
  font-size: 13px;
  color: #334155;
}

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
  font-size: 18px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
</style>
