<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import Decimal from 'decimal.js'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { fetchThirdBets, fetchThirdTxs } from '@/api/game'
import type { PageResult, ThirdBetRecord, ThirdTxRecord } from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const activeTab = ref<'bets' | 'txs'>('bets')

const CATEGORY_OPTIONS = [
  { label: '电子老虎机 (SLOT)', value: 'SLOT' },
  { label: '爆点游戏 (CRASH)', value: 'CRASH' },
  { label: '扫雷 (MINES)', value: 'MINES' },
  { label: '捕鱼 (FISHING)', value: 'FISHING' },
  { label: '真人视讯 (LIVE)', value: 'LIVE' },
  { label: '体育赛事 (SPORTS)', value: 'SPORTS' },
  { label: '棋牌游戏 (CHESS)', value: 'CHESS' }
] as const

const TX_ACTION_OPTIONS = [
  { label: '查余额 (balance)', value: 'balance' },
  { label: '下注 (bet)', value: 'bet' },
  { label: '结算 (settle)', value: 'settle' },
  { label: '下注并结算 (bet_and_settle)', value: 'bet_and_settle' },
  { label: '撤单 (cancel)', value: 'cancel' }
] as const

// ==================== Tab 1: 三方游戏注单明细 ====================
const betsLoading = ref(false)
const betsExporting = ref(false)
const betsList = ref<ThirdBetRecord[]>([])
const betsTotal = ref(0)

const betQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  categoryCode: '',
  providerCode: '',
  gameCode: '',
  account: '',
  roundOrderNo: '',
  outcome: ''
})

function calcNetProfit(row: ThirdBetRecord): Decimal {
  if (row.netProfit !== undefined && row.netProfit !== null && row.netProfit !== '') {
    try {
      return new Decimal(row.netProfit)
    } catch {
      return new Decimal(0)
    }
  }
  try {
    return new Decimal(row.winAmount || 0).minus(new Decimal(row.betAmount || 0))
  } catch {
    return new Decimal(0)
  }
}

function netProfitMeta(row: ThirdBetRecord): { text: string; type: 'success' | 'danger' | 'info' } {
  const net = calcNetProfit(row)
  if (net.gt(0)) {
    return { text: `+${net.toFixed(2)}`, type: 'success' }
  }
  if (net.lt(0)) {
    return { text: net.toFixed(2), type: 'danger' }
  }
  return { text: '0.00', type: 'info' }
}

async function loadBets(): Promise<void> {
  betsLoading.value = true
  try {
    const res = await fetchThirdBets({
      pageNo: betQuery.pageNo,
      pageSize: betQuery.pageSize,
      categoryCode: betQuery.categoryCode || undefined,
      providerCode: betQuery.providerCode.trim() || undefined,
      gameCode: betQuery.gameCode.trim() || undefined,
      account: betQuery.account.trim() || undefined,
      roundOrderNo: betQuery.roundOrderNo.trim() || undefined,
      outcome: betQuery.outcome || undefined
    })
    if (Array.isArray(res)) {
      betsList.value = res
      betsTotal.value = res.length
    } else {
      const pageRes = res as PageResult<ThirdBetRecord>
      betsList.value = extractPageList(pageRes)
      betsTotal.value = pageRes.total ?? betsList.value.length
    }
  } finally {
    betsLoading.value = false
  }
}

function handleBetSearch(): void {
  betQuery.pageNo = 1
  void loadBets()
}

function handleBetReset(): void {
  betQuery.categoryCode = ''
  betQuery.providerCode = ''
  betQuery.gameCode = ''
  betQuery.account = ''
  betQuery.roundOrderNo = ''
  betQuery.outcome = ''
  betQuery.pageNo = 1
  void loadBets()
}

async function handleExportThirdBetsCsv(): Promise<void> {
  betsExporting.value = true
  try {
    await downloadCsvWithAuth(
      '/admin/game/third/bets/export',
      {
        categoryCode: betQuery.categoryCode || undefined,
        providerCode: betQuery.providerCode.trim() || undefined,
        gameCode: betQuery.gameCode.trim() || undefined,
        username: betQuery.account.trim() || undefined,
        roundOrderNo: betQuery.roundOrderNo.trim() || undefined,
        outcome: betQuery.outcome || undefined
      },
      'third-bets.csv'
    )
  } finally {
    betsExporting.value = false
  }
}

// ==================== Tab 2: 无缝钱包交易流水 ====================
const txsLoading = ref(false)
const txsList = ref<ThirdTxRecord[]>([])
const txsTotal = ref(0)
const txsLoadedOnce = ref(false)

const txQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  providerCode: '',
  gameCode: '',
  account: '',
  roundOrderNo: '',
  externalTxId: '',
  action: ''
})

async function loadTxs(): Promise<void> {
  txsLoading.value = true
  try {
    const res = await fetchThirdTxs({
      pageNo: txQuery.pageNo,
      pageSize: txQuery.pageSize,
      providerCode: txQuery.providerCode.trim() || undefined,
      gameCode: txQuery.gameCode.trim() || undefined,
      account: txQuery.account.trim() || undefined,
      roundOrderNo: txQuery.roundOrderNo.trim() || undefined,
      externalTxId: txQuery.externalTxId.trim() || undefined,
      action: txQuery.action || undefined
    })
    if (Array.isArray(res)) {
      txsList.value = res
      txsTotal.value = res.length
    } else {
      const pageRes = res as PageResult<ThirdTxRecord>
      txsList.value = extractPageList(pageRes)
      txsTotal.value = pageRes.total ?? txsList.value.length
    }
    txsLoadedOnce.value = true
  } finally {
    txsLoading.value = false
  }
}

function handleTxSearch(): void {
  txQuery.pageNo = 1
  void loadTxs()
}

function handleTxReset(): void {
  txQuery.providerCode = ''
  txQuery.gameCode = ''
  txQuery.account = ''
  txQuery.roundOrderNo = ''
  txQuery.externalTxId = ''
  txQuery.action = ''
  txQuery.pageNo = 1
  void loadTxs()
}

function handleTabChange(name: string | number): void {
  if (name === 'txs' && !txsLoadedOnce.value) {
    void loadTxs()
  }
}

onMounted(() => {
  void loadBets()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <el-tab-pane label="三方游戏注单明细" name="bets">
        <div class="search-bar">
          <el-select
            v-model="betQuery.categoryCode"
            placeholder="游戏分类"
            clearable
            style="width: 170px"
            @change="handleBetSearch"
          >
            <el-option
              v-for="item in CATEGORY_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-input
            v-model="betQuery.providerCode"
            placeholder="厂商编码 (如 PG_SOFT)"
            clearable
            style="width: 160px"
            @keyup.enter="handleBetSearch"
          />
          <el-input
            v-model="betQuery.gameCode"
            placeholder="游戏编码"
            clearable
            style="width: 150px"
            @keyup.enter="handleBetSearch"
          />
          <el-input
            v-model="betQuery.account"
            placeholder="会员账号 / ID"
            clearable
            style="width: 150px"
            @keyup.enter="handleBetSearch"
          />
          <el-input
            v-model="betQuery.roundOrderNo"
            placeholder="局号"
            clearable
            style="width: 180px"
            @keyup.enter="handleBetSearch"
          />
          <el-select
            v-model="betQuery.outcome"
            placeholder="注单结果"
            clearable
            style="width: 120px"
            @change="handleBetSearch"
          >
            <el-option label="中奖 (WIN)" value="WIN" />
            <el-option label="未中 (LOSE)" value="LOSE" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleBetSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleBetReset">重置</el-button>
          <el-button
            v-perm="'game:thirdbet:list'"
            :icon="Download"
            :loading="betsExporting"
            @click="handleExportThirdBetsCsv"
          >
            导出 CSV
          </el-button>
        </div>

        <el-table v-loading="betsLoading" :data="betsList" border stripe>
          <el-table-column prop="roundOrderNo" label="平台局号" min-width="180" show-overflow-tooltip />
          <el-table-column label="会员账号 / ID" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ row.username || row.memberAccount || '-' }}</span>
              <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
            </template>
          </el-table-column>
          <el-table-column prop="categoryCode" label="分类" width="100" align="center">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.categoryCode || '-' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="providerCode" label="厂商" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small" type="info">{{ row.providerCode }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="游戏" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.gameName || row.gameCode }}
            </template>
          </el-table-column>
          <el-table-column label="下注金额" width="115" align="right">
            <template #default="{ row }">{{ formatAmount(row.betAmount) }}</template>
          </el-table-column>
          <el-table-column label="派奖金额" width="115" align="right">
            <template #default="{ row }">{{ formatAmount(row.winAmount) }}</template>
          </el-table-column>
          <el-table-column label="净盈亏" width="120" align="right">
            <template #default="{ row }">
              <el-tag :type="netProfitMeta(row).type" size="small" effect="light">
                {{ netProfitMeta(row).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="结果" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.outcome === 'WIN' ? 'success' : 'info'" size="small">
                {{ row.outcome || '-' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.createTime || row.settleTime) }}</template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="betQuery.pageNo"
            v-model:page-size="betQuery.pageSize"
            :total="betsTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadBets"
            @size-change="handleBetSearch"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="无缝钱包交易流水" name="txs">
        <div class="search-bar">
          <el-input
            v-model="txQuery.providerCode"
            placeholder="厂商编码"
            clearable
            style="width: 140px"
            @keyup.enter="handleTxSearch"
          />
          <el-input
            v-model="txQuery.gameCode"
            placeholder="游戏编码"
            clearable
            style="width: 140px"
            @keyup.enter="handleTxSearch"
          />
          <el-input
            v-model="txQuery.account"
            placeholder="会员账号 / ID"
            clearable
            style="width: 140px"
            @keyup.enter="handleTxSearch"
          />
          <el-input
            v-model="txQuery.roundOrderNo"
            placeholder="平台局号"
            clearable
            style="width: 170px"
            @keyup.enter="handleTxSearch"
          />
          <el-input
            v-model="txQuery.externalTxId"
            placeholder="厂商交易流水号"
            clearable
            style="width: 170px"
            @keyup.enter="handleTxSearch"
          />
          <el-select
            v-model="txQuery.action"
            placeholder="交易动作"
            clearable
            style="width: 180px"
            @change="handleTxSearch"
          >
            <el-option
              v-for="item in TX_ACTION_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleTxSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleTxReset">重置</el-button>
        </div>

        <el-table v-loading="txsLoading" :data="txsList" border stripe>
          <el-table-column prop="externalTxId" label="厂商交易流水号" min-width="180" show-overflow-tooltip />
          <el-table-column prop="roundOrderNo" label="平台局号" min-width="170" show-overflow-tooltip />
          <el-table-column label="会员账号 / ID" min-width="135" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ row.username || row.memberAccount || '-' }}</span>
              <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
            </template>
          </el-table-column>
          <el-table-column prop="providerCode" label="厂商" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small" type="info">{{ row.providerCode }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="gameCode" label="游戏编码" width="130" show-overflow-tooltip />
          <el-table-column prop="action" label="动作" width="130" align="center">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.action }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="交易金额" width="115" align="right">
            <template #default="{ row }">{{ formatAmount(row.amount) }}</template>
          </el-table-column>
          <el-table-column label="交易后余额" width="120" align="right">
            <template #default="{ row }">{{ formatAmount(row.balanceAfter) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
                {{ row.status === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="txQuery.pageNo"
            v-model:page-size="txQuery.pageSize"
            :total="txsTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadTxs"
            @size-change="handleTxSearch"
          />
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>
