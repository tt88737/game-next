<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { createChampionship, fetchChampionshipList } from '@/api/activity'
import type { ChampionshipRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime, isValidPositiveAmount } from '@/utils/format'

const loading = ref(false)
const tableData = ref<ChampionshipRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  title: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  title: '',
  prizePool: '',
  timeRange: [] as string[]
})

const rules: FormRules = {
  title: [{ required: true, message: '请输入锦标赛名称', trigger: 'blur' }],
  prizePool: [
    { required: true, message: '请输入总奖池金额', trigger: 'blur' },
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
  timeRange: [{ required: true, message: '请选择比赛起止时间', trigger: 'change' }]
}

function statusMeta(
  status?: number
): { text: string; type: 'info' | 'success' | 'warning' } {
  if (status === 0) return { text: '未开始', type: 'info' }
  if (status === 1) return { text: '进行中', type: 'success' }
  if (status === 2) return { text: '已结束', type: 'warning' }
  return { text: '进行中', type: 'success' }
}

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchChampionshipList({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      title: query.title.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    if (Array.isArray(res)) {
      tableData.value = res
      total.value = res.length
    } else {
      tableData.value = extractPageList(res)
      total.value = res.total ?? tableData.value.length
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadList()
}

function handleReset(): void {
  query.title = ''
  query.status = ''
  query.pageNo = 1
  void loadList()
}

function openCreateDialog(): void {
  form.title = ''
  form.prizePool = ''
  form.timeRange = []
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitCreate(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const [startTime, endTime] = form.timeRange
  if (!startTime || !endTime) {
    ElMessage.warning('请选择完整的起止时间')
    return
  }

  submitting.value = true
  try {
    await createChampionship({
      title: form.title.trim(),
      prizePool: form.prizePool.trim(),
      startTime,
      endTime
    })
    ElMessage.success('锦标赛创建成功')
    dialogVisible.value = false
    await loadList()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadList()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.title"
          placeholder="锦标赛名称"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
        <el-select v-model="query.status" placeholder="赛事状态" clearable style="width: 140px">
          <el-option label="未开始" :value="0" />
          <el-option label="进行中" :value="1" />
          <el-option label="已结束" :value="2" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreateDialog">新建锦标赛</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="赛事ID" width="90" />
      <el-table-column prop="title" label="锦标赛名称" min-width="200" />
      <el-table-column label="总奖池" width="150" align="right">
        <template #default="{ row }">
          <span class="amount-positive">{{ formatAmount(row.rewardPool ?? row.prizePool, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="开始时间" width="180">
        <template #default="{ row }">{{ formatDateTime(row.startTime) }}</template>
      </el-table-column>
      <el-table-column label="结束时间" width="180">
        <template #default="{ row }">{{ formatDateTime(row.endTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadList"
        @size-change="loadList"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="新建锦标赛" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="锦标赛名称" prop="title">
          <el-input v-model="form.title" placeholder="例如：周末争霸赛" maxlength="64" />
        </el-form-item>
        <el-form-item label="总奖池金额" prop="prizePool">
          <el-input v-model="form.prizePool" placeholder="例如：10000.00" />
        </el-form-item>
        <el-form-item label="起止时间" prop="timeRange">
          <el-date-picker
            v-model="form.timeRange"
            type="datetimerange"
            value-format="YYYY-MM-DD HH:mm:ss"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">确认创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>
