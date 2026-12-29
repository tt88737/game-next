<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Refresh, RefreshRight, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchStrandedBalances,
  fetchThirdRecoveryLogs,
  recoverThirdBalance
} from '@/api/game'
import type {
  PageResult,
  StrandedBalanceRecord,
  ThirdRecoveryLogRecord
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const activeTab = ref<'stranded' | 'logs'>('stranded')

// ==================== Tab 1: 滞留余额列表 ====================
const strandedLoading = ref(false)
const strandedList = ref<StrandedBalanceRecord[]>([])
const strandedTotal = ref(0)
const selectedRows = ref<StrandedBalanceRecord[]>([])
const recovering = ref(false)

const strandedQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  providerCode: '',
  account: ''
})

async function loadStrandedBalances(): Promise<void> {
  strandedLoading.value = true
  try {
    const res = await fetchStrandedBalances({
      pageNo: strandedQuery.pageNo,
      pageSize: strandedQuery.pageSize,
      providerCode: strandedQuery.providerCode.trim() || undefined,
      account: strandedQuery.account.trim() || undefined
    })
    if (Array.isArray(res)) {
      strandedList.value = res
      strandedTotal.value = res.length
    } else {
      const pageRes = res as PageResult<StrandedBalanceRecord>
      strandedList.value = extractPageList(pageRes)
      strandedTotal.value = pageRes.total ?? strandedList.value.length
    }
  } finally {
    strandedLoading.value = false
  }
}

function handleStrandedSearch(): void {
  strandedQuery.pageNo = 1
  void loadStrandedBalances()
}

function handleStrandedReset(): void {
  strandedQuery.providerCode = ''
  strandedQuery.account = ''
  strandedQuery.pageNo = 1
  void loadStrandedBalances()
}

function handleSelectionChange(rows: StrandedBalanceRecord[]): void {
  selectedRows.value = rows
}

async function executeRecover(rows: StrandedBalanceRecord[]): Promise<void> {
  if (!rows.length) {
    ElMessage.warning('请先选择需要回收的三方余额记录')
    return
  }
  try {
    const { value: remark } = await ElMessageBox.prompt(
      `确认回收选中的 ${rows.length} 笔三方场馆滞留余额至会员主钱包吗？可填写回收备注：`,
      '三方余额回收确认',
      {
        confirmButtonText: '确认回收',
        cancelButtonText: '取消',
        inputPlaceholder: '可选，如：运营批量归集',
        type: 'warning'
      }
    )
    recovering.value = true
    await recoverThirdBalance({
      items: rows.map((row) => ({
        userId: row.userId,
        providerCode: row.providerCode
      })),
      remark: remark?.trim() || undefined
    })
    ElMessage.success(`已成功回收 ${rows.length} 笔三方滞留余额`)
    selectedRows.value = []
    await loadStrandedBalances()
    if (logsLoadedOnce.value) {
      await loadRecoveryLogs()
    }
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  } finally {
    recovering.value = false
  }
}

// ==================== Tab 2: 余额回收台账 ====================
const logsLoading = ref(false)
const logsList = ref<ThirdRecoveryLogRecord[]>([])
const logsTotal = ref(0)
const logsLoadedOnce = ref(false)

const logQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  providerCode: '',
  account: '',
  recoveryNo: '',
  status: ''
})

async function loadRecoveryLogs(): Promise<void> {
  logsLoading.value = true
  try {
    const res = await fetchThirdRecoveryLogs({
      pageNo: logQuery.pageNo,
      pageSize: logQuery.pageSize,
      providerCode: logQuery.providerCode.trim() || undefined,
      account: logQuery.account.trim() || undefined,
      recoveryNo: logQuery.recoveryNo.trim() || undefined,
      status: logQuery.status || undefined
    })
    if (Array.isArray(res)) {
      logsList.value = res
      logsTotal.value = res.length
    } else {
      const pageRes = res as PageResult<ThirdRecoveryLogRecord>
      logsList.value = extractPageList(pageRes)
      logsTotal.value = pageRes.total ?? logsList.value.length
    }
    logsLoadedOnce.value = true
  } finally {
    logsLoading.value = false
  }
}

function handleLogSearch(): void {
  logQuery.pageNo = 1
  void loadRecoveryLogs()
}

function handleLogReset(): void {
  logQuery.providerCode = ''
  logQuery.account = ''
  logQuery.recoveryNo = ''
  logQuery.status = ''
  logQuery.pageNo = 1
  void loadRecoveryLogs()
}

function handleTabChange(name: string | number): void {
  if (name === 'logs' && !logsLoadedOnce.value) {
    void loadRecoveryLogs()
  }
}

onMounted(() => {
  void loadStrandedBalances()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <el-tab-pane label="滞留余额列表" name="stranded">
        <div class="search-bar">
          <el-input
            v-model="strandedQuery.providerCode"
            placeholder="厂商编码 (如 PG_SOFT)"
            clearable
            style="width: 170px"
            @keyup.enter="handleStrandedSearch"
          />
          <el-input
            v-model="strandedQuery.account"
            placeholder="会员账号 / ID"
            clearable
            style="width: 160px"
            @keyup.enter="handleStrandedSearch"
          />
          <el-button type="primary" :icon="Search" @click="handleStrandedSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleStrandedReset">重置</el-button>
          <el-button
            v-perm="'game:recovery:exec'"
            type="warning"
            :icon="RefreshRight"
            :disabled="!selectedRows.length || recovering"
            :loading="recovering"
            @click="executeRecover(selectedRows)"
          >
            批量回收 ({{ selectedRows.length }})
          </el-button>
        </div>

        <el-table
          v-loading="strandedLoading"
          :data="strandedList"
          border
          stripe
          @selection-change="handleSelectionChange"
        >
          <el-table-column type="selection" width="48" align="center" />
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="会员账号 / ID" min-width="160">
            <template #default="{ row }">
              <span>{{ row.username || row.memberAccount || '-' }}</span>
              <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
            </template>
          </el-table-column>
          <el-table-column prop="providerCode" label="三方厂商" width="140" align="center">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.providerCode }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="滞留余额" width="140" align="right">
            <template #default="{ row }">
              <span class="font-semibold text-amber-600">{{ formatAmount(row.balance) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="最后更新时间" width="180">
            <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'game:recovery:exec'"
                type="primary"
                link
                :icon="RefreshRight"
                :loading="recovering"
                @click="executeRecover([row])"
              >
                单笔回收
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="strandedQuery.pageNo"
            v-model:page-size="strandedQuery.pageSize"
            :total="strandedTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadStrandedBalances"
            @size-change="handleStrandedSearch"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="余额回收台账" name="logs">
        <div class="search-bar">
          <el-input
            v-model="logQuery.recoveryNo"
            placeholder="回收单号"
            clearable
            style="width: 180px"
            @keyup.enter="handleLogSearch"
          />
          <el-input
            v-model="logQuery.providerCode"
            placeholder="厂商编码"
            clearable
            style="width: 150px"
            @keyup.enter="handleLogSearch"
          />
          <el-input
            v-model="logQuery.account"
            placeholder="会员账号 / ID"
            clearable
            style="width: 150px"
            @keyup.enter="handleLogSearch"
          />
          <el-select
            v-model="logQuery.status"
            placeholder="状态"
            clearable
            style="width: 130px"
            @change="handleLogSearch"
          >
            <el-option label="成功 (SUCCESS)" value="SUCCESS" />
            <el-option label="失败 (FAILED)" value="FAILED" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleLogSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleLogReset">重置</el-button>
        </div>

        <el-table v-loading="logsLoading" :data="logsList" border stripe>
          <el-table-column prop="recoveryNo" label="回收单号" min-width="180" show-overflow-tooltip />
          <el-table-column label="会员账号 / ID" min-width="150">
            <template #default="{ row }">
              <span>{{ row.username || '-' }}</span>
              <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
            </template>
          </el-table-column>
          <el-table-column prop="providerCode" label="厂商" width="120" align="center">
            <template #default="{ row }">
              <el-tag size="small" type="info">{{ row.providerCode }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="回收金额" width="120" align="right">
            <template #default="{ row }">
              <span class="font-semibold text-emerald-600">{{ formatAmount(row.amount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 'SUCCESS' ? 'success' : 'danger'" size="small">
                {{ row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="operatorName" label="操作人" width="120" />
          <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">{{ row.remark || '-' }}</template>
          </el-table-column>
          <el-table-column label="回收时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="logQuery.pageNo"
            v-model:page-size="logQuery.pageSize"
            :total="logsTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadRecoveryLogs"
            @size-change="handleLogSearch"
          />
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>
