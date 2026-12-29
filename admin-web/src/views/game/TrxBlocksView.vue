<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { CopyDocument, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { fetchTrxBlocks } from '@/api/game'
import type { PageResult, TrxBlockRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<TrxBlockRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  issueNo: '',
  status: '' as number | ''
})

function parseBlockDetail(row: TrxBlockRecord): { height: string; hash: string } {
  let height = row.blockHeight ?? row.blockNumber ?? ''
  let hash = row.blockHash ?? ''
  if ((!height || !hash) && row.drawDetailJson) {
    try {
      const detail = JSON.parse(row.drawDetailJson) as Record<string, unknown>
      if (!height) {
        height = String(detail.blockHeight ?? detail.blockNumber ?? detail.height ?? '')
      }
      if (!hash) {
        hash = String(detail.blockHash ?? detail.hash ?? '')
      }
    } catch {
      // ignore invalid json
    }
  }
  return {
    height: height ? String(height) : '-',
    hash: hash || '-'
  }
}

function statusMeta(status: number): { text: string; type: 'info' | 'warning' | 'success' } {
  if (status === 2) return { text: '已开奖', type: 'success' }
  if (status === 1) return { text: '封盘中', type: 'warning' }
  return { text: '开盘中', type: 'info' }
}

async function copyHash(hash: string): Promise<void> {
  if (!hash || hash === '-') return
  try {
    await navigator.clipboard.writeText(hash)
    ElMessage.success('区块哈希已复制到剪贴板')
  } catch {
    ElMessage.error('复制失败，请手动复制')
  }
}

async function loadBlocks(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchTrxBlocks({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      issueNo: query.issueNo.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    if (Array.isArray(res)) {
      tableData.value = res
      total.value = res.length
    } else {
      const pageRes = res as PageResult<TrxBlockRecord>
      tableData.value = extractPageList(pageRes)
      total.value = pageRes.total ?? tableData.value.length
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadBlocks()
}

function handleReset(): void {
  query.issueNo = ''
  query.status = ''
  query.pageNo = 1
  void loadBlocks()
}

onMounted(() => {
  void loadBlocks()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.issueNo"
        placeholder="TRX_WINGO 期号"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.status"
        placeholder="期号状态"
        clearable
        style="width: 150px"
        @change="handleSearch"
      >
        <el-option label="开盘中" :value="0" />
        <el-option label="封盘中" :value="1" />
        <el-option label="已开奖" :value="2" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="issueNo" label="期号" min-width="180" />
      <el-table-column prop="roomCode" label="房间" width="90" align="center">
        <template #default="{ row }">{{ row.roomCode || '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="波场区块高度" width="140" align="center">
        <template #default="{ row }">
          <span class="font-mono text-xs">{{ parseBlockDetail(row).height }}</span>
        </template>
      </el-table-column>
      <el-table-column label="完整区块哈希 (Block Hash)" min-width="340">
        <template #default="{ row }">
          <div class="flex items-center gap-2">
            <span class="font-mono text-xs break-all">{{ parseBlockDetail(row).hash }}</span>
            <el-button
              v-if="parseBlockDetail(row).hash !== '-'"
              type="primary"
              link
              :icon="CopyDocument"
              @click="copyHash(parseBlockDetail(row).hash)"
            >
              复制
            </el-button>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="开奖号码" width="100" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.drawResult" type="success" effect="dark" size="small">
            {{ row.drawResult }}
          </el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="开奖时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.drawTime || row.createTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadBlocks"
        @size-change="handleSearch"
      />
    </div>
  </div>
</template>
