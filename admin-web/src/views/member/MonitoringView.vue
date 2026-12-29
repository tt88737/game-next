<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { Plus, Refresh, Search, Warning } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import {
  createMonitoringPenalty,
  fetchBrushMonitoring,
  fetchLargePayoutMonitoring,
  fetchMonitoringPenalties
} from '@/api/member'
import type {
  BrushMonitorRecord,
  LargePayoutMonitorRecord,
  PageResult,
  RiskPenaltyRecord,
  RiskPenaltyType
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const activeTab = ref<'brush' | 'payouts' | 'penalties'>('brush')

// Tab 1: 反刷监控
const brushLoading = ref(false)
const brushData = ref<BrushMonitorRecord[]>([])

// Tab 2: 大额派奖监控
const payoutLoading = ref(false)
const payoutData = ref<LargePayoutMonitorRecord[]>([])
const payoutQuery = reactive({
  minAmount: 500
})

// Tab 3: 处罚记录
const penaltyLoading = ref(false)
const penaltyData = ref<RiskPenaltyRecord[]>([])
const penaltyTotal = ref(0)
const penaltyQuery = reactive({
  page: 1,
  size: 15
})

// 下发/新增处罚弹窗
const penaltyDialogVisible = ref(false)
const penaltySubmitting = ref(false)
const penaltyFormRef = ref<FormInstance>()
const penaltyForm = reactive({
  userId: '',
  penaltyType: 'DEDUCT_BALANCE' as RiskPenaltyType | string,
  amountDeducted: 0,
  reason: '',
  addToBlacklist: false
})

const penaltyRules: FormRules = {
  userId: [{ required: true, message: '请输入会员ID', trigger: 'blur' }],
  penaltyType: [{ required: true, message: '请选择处罚类型', trigger: 'change' }],
  amountDeducted: [
    {
      validator: (_rule, value, callback) => {
        if (penaltyForm.penaltyType === 'DEDUCT_BALANCE' && Number(value) <= 0) {
          callback(new Error('选择扣减余额时，扣减金额必须大于 0'))
          return
        }
        callback()
      },
      trigger: ['blur', 'change']
    }
  ],
  reason: [{ required: true, message: '请输入处罚原因', trigger: 'blur' }]
}

function unwrapList<T>(res: T[] | PageResult<T>): { list: T[]; total: number } {
  if (Array.isArray(res)) {
    return { list: res, total: res.length }
  }
  const list = extractPageList(res)
  return { list, total: res.total ?? list.length }
}

function resolveAccount(row: {
  username?: string
  memberAccount?: string
  account?: string
}): string {
  return row.username || row.memberAccount || row.account || '-'
}

function resolvePayoutAmount(row: LargePayoutMonitorRecord): string | number {
  return row.payoutAmount ?? row.winAmount ?? row.prizeAmount ?? row.amount ?? 0
}

function penaltyTypeMeta(type: string): {
  label: string
  tagType: 'danger' | 'warning' | 'info'
} {
  if (type === 'DEDUCT_BALANCE') return { label: '扣减余额', tagType: 'danger' }
  if (type === 'FREEZE') return { label: '冻结账号', tagType: 'danger' }
  if (type === 'BLACKLIST') return { label: '加入黑名单', tagType: 'warning' }
  if (type === 'WARNING') return { label: '违规警告', tagType: 'info' }
  return { label: type || '-', tagType: 'info' }
}

async function loadBrushMonitoring(): Promise<void> {
  brushLoading.value = true
  try {
    const res = await fetchBrushMonitoring()
    brushData.value = unwrapList(res).list
  } finally {
    brushLoading.value = false
  }
}

async function loadPayoutMonitoring(): Promise<void> {
  payoutLoading.value = true
  try {
    const res = await fetchLargePayoutMonitoring({
      minAmount: payoutQuery.minAmount
    })
    payoutData.value = unwrapList(res).list
  } finally {
    payoutLoading.value = false
  }
}

function handlePayoutSearch(): void {
  void loadPayoutMonitoring()
}

function handlePayoutReset(): void {
  payoutQuery.minAmount = 500
  void loadPayoutMonitoring()
}

async function loadPenalties(): Promise<void> {
  penaltyLoading.value = true
  try {
    const res = await fetchMonitoringPenalties({
      page: penaltyQuery.page,
      size: penaltyQuery.size
    })
    const { list, total } = unwrapList(res)
    penaltyData.value = list
    penaltyTotal.value = total
  } finally {
    penaltyLoading.value = false
  }
}

function openPenaltyDialog(prefill?: { userId?: string | number; reason?: string }): void {
  penaltyForm.userId =
    prefill?.userId !== undefined && prefill?.userId !== null ? String(prefill.userId) : ''
  penaltyForm.penaltyType = 'DEDUCT_BALANCE'
  penaltyForm.amountDeducted = 0
  penaltyForm.reason = prefill?.reason || ''
  penaltyForm.addToBlacklist = false
  penaltyDialogVisible.value = true
}

function handleQuickPenaltyFromBrush(row: BrushMonitorRecord): void {
  const riskDesc = row.riskTag || '反刷监控异常'
  openPenaltyDialog({
    userId: row.userId,
    reason: `反刷监控触发处罚：${riskDesc}`
  })
}

function handleQuickPenaltyFromPayout(row: LargePayoutMonitorRecord): void {
  const orderRef = row.betId ?? row.orderNo ?? row.betNo ?? row.id
  const suffix = orderRef ? `（注单：${orderRef}）` : ''
  openPenaltyDialog({
    userId: row.userId,
    reason: `大额派奖异常核查处罚${suffix}`
  })
}

watch(
  () => penaltyForm.penaltyType,
  (nextType) => {
    if (nextType !== 'DEDUCT_BALANCE') {
      penaltyForm.amountDeducted = 0
      penaltyFormRef.value?.clearValidate('amountDeducted')
    }
  }
)

async function handleSubmitPenalty(): Promise<void> {
  if (!penaltyFormRef.value) return
  const valid = await penaltyFormRef.value.validate().catch(() => false)
  if (!valid) return

  const rawUserId = penaltyForm.userId.trim()
  const numericUserId = Number(rawUserId)
  const userIdPayload = Number.isInteger(numericUserId) && numericUserId > 0 ? numericUserId : rawUserId

  penaltySubmitting.value = true
  try {
    await createMonitoringPenalty({
      userId: userIdPayload,
      penaltyType: penaltyForm.penaltyType,
      amountDeducted: Number(penaltyForm.amountDeducted || 0),
      reason: penaltyForm.reason.trim(),
      addToBlacklist: penaltyForm.addToBlacklist
    })
    ElMessage.success('违规处罚已下发')
    penaltyDialogVisible.value = false
    if (activeTab.value === 'penalties') {
      penaltyQuery.page = 1
      await loadPenalties()
    } else {
      penaltyQuery.page = 1
      void loadPenalties()
    }
  } finally {
    penaltySubmitting.value = false
  }
}

watch(activeTab, (tab) => {
  if (tab === 'brush' && brushData.value.length === 0) {
    void loadBrushMonitoring()
  } else if (tab === 'payouts' && payoutData.value.length === 0) {
    void loadPayoutMonitoring()
  } else if (tab === 'penalties' && penaltyData.value.length === 0) {
    void loadPenalties()
  }
})

onMounted(() => {
  void loadBrushMonitoring()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="反刷监控" name="brush">
        <div class="search-bar">
          <el-button :icon="Refresh" :loading="brushLoading" @click="loadBrushMonitoring">
            刷新监控
          </el-button>
        </div>

        <el-table v-loading="brushLoading" :data="brushData" border stripe>
          <el-table-column prop="userId" label="会员ID" width="110" />
          <el-table-column label="会员账号" min-width="140">
            <template #default="{ row }">{{ row.username || '-' }}</template>
          </el-table-column>
          <el-table-column label="登录IP" min-width="150">
            <template #default="{ row }">{{ row.loginIp || '-' }}</template>
          </el-table-column>
          <el-table-column label="近期订单数" width="120" align="right">
            <template #default="{ row }">{{ row.recentOrderCount ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="累计活动礼金" width="140" align="right">
            <template #default="{ row }">
              <span class="amount-positive">{{ formatAmount(row.totalBonus ?? 0, 2) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="风险标签" min-width="180">
            <template #default="{ row }">
              <el-tag type="danger" effect="plain">
                {{ row.riskTag || '疑似异常' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'member:monitor:save'"
                type="danger"
                link
                :icon="Warning"
                @click="handleQuickPenaltyFromBrush(row)"
              >
                下发处罚
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="大额派奖监控" name="payouts">
        <div class="search-bar">
          <span class="text-sm text-slate-600">最小派奖金额阈值：</span>
          <el-input-number
            v-model="payoutQuery.minAmount"
            :min="0"
            :precision="2"
            :step="100"
            style="width: 170px"
          />
          <el-button type="primary" :icon="Search" @click="handlePayoutSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handlePayoutReset">重置</el-button>
        </div>

        <el-table v-loading="payoutLoading" :data="payoutData" border stripe>
          <el-table-column label="注单号" min-width="180">
            <template #default="{ row }">
              {{ row.betId ?? row.orderNo ?? row.betNo ?? row.id ?? '-' }}
            </template>
          </el-table-column>
          <el-table-column prop="userId" label="会员ID" width="100" />
          <el-table-column label="会员账号" min-width="130">
            <template #default="{ row }">{{ resolveAccount(row) }}</template>
          </el-table-column>
          <el-table-column label="游戏 / 玩法" min-width="150">
            <template #default="{ row }">
              {{ row.gameName || row.roomName || row.gameCode || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="投注金额" width="130" align="right">
            <template #default="{ row }">{{ formatAmount(row.betAmount ?? 0, 2) }}</template>
          </el-table-column>
          <el-table-column label="派奖金额" width="140" align="right">
            <template #default="{ row }">
              <span class="font-semibold text-rose-600">
                {{ formatAmount(resolvePayoutAmount(row), 2) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="派奖时间" width="175">
            <template #default="{ row }">
              {{ formatDateTime(row.createdAt || row.settleTime || row.createTime) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'member:monitor:save'"
                type="danger"
                link
                :icon="Warning"
                @click="handleQuickPenaltyFromPayout(row)"
              >
                下发处罚
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="处罚记录" name="penalties">
        <div class="search-bar">
          <el-button :icon="Refresh" :loading="penaltyLoading" @click="loadPenalties">
            刷新记录
          </el-button>
          <el-button
            v-perm="'member:monitor:save'"
            type="primary"
            :icon="Plus"
            @click="openPenaltyDialog()"
          >
            新增处罚
          </el-button>
        </div>

        <el-table v-loading="penaltyLoading" :data="penaltyData" border stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column prop="userId" label="会员ID" width="100" />
          <el-table-column label="会员账号" min-width="130">
            <template #default="{ row }">{{ resolveAccount(row) }}</template>
          </el-table-column>
          <el-table-column label="处罚类型" width="130">
            <template #default="{ row }">
              <el-tag :type="penaltyTypeMeta(row.penaltyType).tagType">
                {{ penaltyTypeMeta(row.penaltyType).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="扣减金额" width="130" align="right">
            <template #default="{ row }">
              <span class="amount-negative">{{ formatAmount(row.amountDeducted ?? 0, 2) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="reason" label="处罚原因" min-width="220">
            <template #default="{ row }">{{ row.reason || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作人" width="120">
            <template #default="{ row }">
              {{ row.operatorName || row.operator || row.adminName || row.createdBy || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="处罚时间" width="175">
            <template #default="{ row }">
              {{ formatDateTime(row.createTime || row.createdAt) }}
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="penaltyQuery.page"
            v-model:page-size="penaltyQuery.size"
            :total="penaltyTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadPenalties"
            @size-change="loadPenalties"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="penaltyDialogVisible" title="下发违规处罚" width="480px" destroy-on-close>
      <el-form ref="penaltyFormRef" :model="penaltyForm" :rules="penaltyRules" label-width="110px">
        <el-form-item label="会员ID" prop="userId">
          <el-input v-model="penaltyForm.userId" placeholder="请输入会员ID" />
        </el-form-item>
        <el-form-item label="处罚类型" prop="penaltyType">
          <el-select v-model="penaltyForm.penaltyType" style="width: 100%">
            <el-option label="扣减余额" value="DEDUCT_BALANCE" />
            <el-option label="违规警告" value="WARNING" />
            <el-option label="冻结账号" value="FREEZE" />
            <el-option label="加入黑名单" value="BLACKLIST" />
          </el-select>
        </el-form-item>
        <el-form-item label="扣减金额" prop="amountDeducted">
          <el-input-number
            v-model="penaltyForm.amountDeducted"
            :min="0"
            :precision="2"
            :step="50"
            :disabled="penaltyForm.penaltyType !== 'DEDUCT_BALANCE'"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="加入黑名单" prop="addToBlacklist">
          <el-switch v-model="penaltyForm.addToBlacklist" />
        </el-form-item>
        <el-form-item label="处罚原因" prop="reason">
          <el-input
            v-model="penaltyForm.reason"
            type="textarea"
            :rows="3"
            placeholder="请输入详细违规原因（将记入处罚台账）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="penaltyDialogVisible = false">取消</el-button>
        <el-button type="danger" :loading="penaltySubmitting" @click="handleSubmitPenalty">
          确认下发处罚
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
