<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Check, Close, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchNewUserRecords, passNewUserGift, rejectNewUserGift } from '@/api/activity'
import type { NewUserGiftRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const actionId = ref<string | number | null>(null)
const tableData = ref<NewUserGiftRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  userId: '',
  memberAccount: '',
  status: '' as number | ''
})

function statusMeta(
  status: number
): { text: string; type: 'warning' | 'primary' | 'danger' | 'success' | 'info' } {
  if (status === 2) return { text: '审核中', type: 'warning' }
  if (status === 3) return { text: '待领取', type: 'primary' }
  if (status === 4) return { text: '已拒绝', type: 'danger' }
  if (status === 5) return { text: '已领取', type: 'success' }
  return { text: `未知(${status})`, type: 'info' }
}

async function loadRecords(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchNewUserRecords({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      userId: query.userId.trim() || undefined,
      memberAccount: query.memberAccount.trim() || undefined,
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
  void loadRecords()
}

function handleReset(): void {
  query.userId = ''
  query.memberAccount = ''
  query.status = ''
  query.pageNo = 1
  void loadRecords()
}

async function handlePass(row: NewUserGiftRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认审核通过会员【${row.memberAccount || row.userId}】的第 ${row.gearNo} 档新会员礼包（奖励 ${formatAmount(row.rewardAmount, 2)}）吗？`,
      '审核通过确认',
      { confirmButtonText: '确认通过', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  actionId.value = row.id
  try {
    await passNewUserGift(row.id, { remark: '后台审核通过' })
    ElMessage.success('新会员礼包申请已审核通过，会员可前往领取')
    await loadRecords()
  } finally {
    actionId.value = null
  }
}

async function handleReject(row: NewUserGiftRecord): Promise<void> {
  try {
    const { value } = await ElMessageBox.prompt(
      `请输入拒绝会员【${row.memberAccount || row.userId}】第 ${row.gearNo} 档礼包申请的原因：`,
      '审核拒绝',
      {
        confirmButtonText: '确认拒绝',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：有效投注未达标或存在套利风险',
        inputValidator: (val) => (val && val.trim().length > 0 ? true : '拒绝原因不能为空')
      }
    )
    actionId.value = row.id
    await rejectNewUserGift(row.id, { remark: value.trim() })
    ElMessage.success('新会员礼包申请已拒绝')
    await loadRecords()
  } catch {
    // 用户取消或校验未通过
  } finally {
    actionId.value = null
  }
}

onMounted(() => {
  void loadRecords()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.userId"
        placeholder="会员ID"
        clearable
        style="width: 140px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.memberAccount"
        placeholder="会员账号"
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="审核状态" clearable style="width: 150px">
        <el-option label="审核中" :value="2" />
        <el-option label="待领取" :value="3" />
        <el-option label="已拒绝" :value="4" />
        <el-option label="已领取" :value="5" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="记录ID" width="90" />
      <el-table-column prop="userId" label="会员ID" width="100" />
      <el-table-column label="会员账号" min-width="130">
        <template #default="{ row }">{{ row.memberAccount || '-' }}</template>
      </el-table-column>
      <el-table-column label="礼包档位" width="120" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ row.gearName || `第 ${row.gearNo} 档` }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="有效投注门槛" width="140" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">
            {{ row.requiredBet !== undefined ? formatAmount(row.requiredBet, 2) : '-' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="礼包奖励" width="130" align="right">
        <template #default="{ row }">
          <span class="amount-positive">+{{ formatAmount(row.rewardAmount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="备注" min-width="150">
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="申请时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 2">
            <el-button
              type="success"
              size="small"
              :icon="Check"
              :loading="actionId === row.id"
              @click="handlePass(row)"
            >
              通过
            </el-button>
            <el-button
              type="danger"
              size="small"
              :icon="Close"
              :loading="actionId === row.id"
              @click="handleReject(row)"
            >
              拒绝
            </el-button>
          </template>
          <span v-else style="color: #94a3b8; font-size: 12px">已处理</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadRecords"
        @size-change="loadRecords"
      />
    </div>
  </div>
</template>
