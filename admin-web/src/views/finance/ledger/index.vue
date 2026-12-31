<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import Decimal from 'decimal.js'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { fetchLedgerPage } from '@/api/finance'
import type { WalletLedgerRecord } from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const exporting = ref(false)
const tableData = ref<WalletLedgerRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  userId: '',
  bizType: '',
  bizOrderNo: ''
})

const BIZ_TYPE_LABEL_MAP: Record<string, string> = {
  RECHARGE: '充值入账',
  WITHDRAW: '提现扣款',
  WITHDRAW_FREEZE: '提现冻结',
  WITHDRAW_REFUND: '提现退回',
  GAME_BET: '游戏下注',
  GAME_WIN: '游戏中奖',
  GAME_CANCEL: '游戏撤单',
  SAFE_IN: '转入保险箱',
  SAFE_OUT: '保险箱转出',
  SAFE_INTEREST: '保险箱收益',
  MANUAL_ADD: '人工加款',
  MANUAL_SUB: '人工扣款',
  REBATE: '代理返佣',
  WASH: '洗码返水',
  VIP_REWARD: 'VIP礼金',
  ACTIVITY_BONUS: '活动彩金',
  THIRD_TRANSFER_IN: '三方上分',
  THIRD_TRANSFER_OUT: '三方下分'
}

function bizTypeLabel(code?: string): string {
  if (!code) return '-'
  return BIZ_TYPE_LABEL_MAP[code.toUpperCase()] || code
}

function formatDelta(delta: string | number): { text: string; isPositive: boolean } {
  try {
    const val = new Decimal(delta)
    const formatted = val.toFixed(4)
    return {
      text: val.gt(0) ? `+${formatted}` : formatted,
      isPositive: val.gte(0)
    }
  } catch {
    return { text: String(delta), isPositive: true }
  }
}

async function loadLedger(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchLedgerPage({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      userId: query.userId.trim() || undefined,
      bizType: query.bizType.trim() || undefined,
      bizOrderNo: query.bizOrderNo.trim() || undefined
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadLedger()
}

function handleReset(): void {
  query.userId = ''
  query.bizType = ''
  query.bizOrderNo = ''
  query.pageNo = 1
  void loadLedger()
}

async function handleExportCsv(): Promise<void> {
  exporting.value = true
  try {
    await downloadCsvWithAuth(
      '/admin/finance/ledger/export',
      {
        userId: query.userId.trim() || undefined,
        bizType: query.bizType.trim() || undefined,
        bizOrderNo: query.bizOrderNo.trim() || undefined
      },
      'wallet-ledger.csv'
    )
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  void loadLedger()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.userId"
        placeholder="会员ID"
        clearable
        style="width: 150px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.bizOrderNo"
        placeholder="关联业务单号"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.bizType"
        placeholder="业务类型（如 RECHARGE / WITHDRAW）"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button
        v-perm="'finance:ledger:list'"
        :icon="Download"
        :loading="exporting"
        @click="handleExportCsv"
      >
        导出 CSV
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="ledgerNo" label="流水号" min-width="190" />
      <el-table-column prop="userId" label="会员ID" width="100" />
      <el-table-column prop="memberAccount" label="会员账号" min-width="130">
        <template #default="{ row }">{{ row.memberAccount || '-' }}</template>
      </el-table-column>
      <el-table-column prop="bizType" label="业务类型" width="150">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ bizTypeLabel(row.bizType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="bizOrderNo" label="关联单号" min-width="180">
        <template #default="{ row }">{{ row.bizOrderNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="变动金额" width="140" align="right">
        <template #default="{ row }">
          <span :class="formatDelta(row.delta).isPositive ? 'amount-positive' : 'amount-negative'">
            {{ formatDelta(row.delta).text }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="变动前余额" width="140" align="right">
        <template #default="{ row }">{{ formatAmount(row.balanceBefore, 4) }}</template>
      </el-table-column>
      <el-table-column label="变动后余额" width="140" align="right">
        <template #default="{ row }">{{ formatAmount(row.balanceAfter, 4) }}</template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="160">
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="记账时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadLedger"
        @size-change="loadLedger"
      />
    </div>
  </div>
</template>
