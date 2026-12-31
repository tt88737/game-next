<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import Decimal from 'decimal.js'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { GAME_KIND_OPTIONS, fetchLotteryBets, formatGameKindLabel } from '@/api/game'
import type { LotteryBetRecord } from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const exporting = ref(false)
const tableData = ref<LotteryBetRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  gameKind: '',
  memberAccount: '',
  issueNo: ''
})

function betStatusMeta(status: number): { text: string; type: 'warning' | 'success' | 'info' } {
  if (status === 0) return { text: '待开奖', type: 'warning' }
  if (status === 1) return { text: '已中奖', type: 'success' }
  return { text: '未中奖', type: 'info' }
}

function hasWinAmount(winAmount: string | number): boolean {
  try {
    return new Decimal(winAmount).gt(0)
  } catch {
    return false
  }
}

async function loadBets(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchLotteryBets({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      gameKind: query.gameKind || undefined,
      memberAccount: query.memberAccount.trim() || undefined,
      issueNo: query.issueNo.trim() || undefined
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadBets()
}

function handleReset(): void {
  query.gameKind = ''
  query.memberAccount = ''
  query.issueNo = ''
  query.pageNo = 1
  void loadBets()
}

async function handleExportCsv(): Promise<void> {
  exporting.value = true
  try {
    await downloadCsvWithAuth(
      '/admin/game/lottery/bets/export',
      {
        gameKind: query.gameKind || undefined,
        memberAccount: query.memberAccount.trim() || undefined,
        issueNo: query.issueNo.trim() || undefined
      },
      'lottery-bets.csv'
    )
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  void loadBets()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-select v-model="query.gameKind" placeholder="全部彩种" clearable style="width: 150px">
        <el-option
          v-for="item in GAME_KIND_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-input
        v-model="query.memberAccount"
        placeholder="会员账号"
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.issueNo"
        placeholder="期号"
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button
        v-perm="'game:bet:list'"
        :icon="Download"
        :loading="exporting"
        @click="handleExportCsv"
      >
        导出 CSV
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="orderNo" label="注单号" min-width="190" />
      <el-table-column label="会员账号" min-width="130">
        <template #default="{ row }">
          {{ row.memberAccount || `ID:${row.userId}` }}
        </template>
      </el-table-column>
      <el-table-column label="彩种 / 房间" width="140">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ formatGameKindLabel(row.gameKind) }}</el-tag>
          <span style="margin-left: 6px; color: #64748b">{{ row.roomCode }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="issueNo" label="期号" min-width="165" />
      <el-table-column label="玩法 / 投注内容" min-width="160">
        <template #default="{ row }">
          <span>{{ row.playCode }}</span>
          <el-tag size="small" type="info" style="margin-left: 6px">{{ row.betContent }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="注单金额" width="125" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ formatAmount(row.betAmount, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="2% 抽水" width="115" align="right">
        <template #default="{ row }">{{ formatAmount(row.feeAmount, 4) }}</template>
      </el-table-column>
      <el-table-column label="有效投注" width="125" align="right">
        <template #default="{ row }">{{ formatAmount(row.realBetAmount, 4) }}</template>
      </el-table-column>
      <el-table-column label="赔率" width="90" align="right">
        <template #default="{ row }">{{ formatAmount(row.odds, 2) }}x</template>
      </el-table-column>
      <el-table-column label="中奖金额" width="130" align="right">
        <template #default="{ row }">
          <span :class="hasWinAmount(row.winAmount) ? 'amount-positive' : 'amount-neutral'">
            {{ formatAmount(row.winAmount, 4) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="95">
        <template #default="{ row }">
          <el-tag :type="betStatusMeta(row.status).type" size="small">
            {{ betStatusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="下注时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="结算时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.settleTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadBets"
        @size-change="loadBets"
      />
    </div>
  </div>
</template>
