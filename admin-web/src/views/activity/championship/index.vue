<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Delete, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { createChampionship, fetchChampionshipList } from '@/api/activity'
import type { ChampionshipRecord, ChampionshipRewardTier } from '@/types/api'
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

const DEFAULT_REWARD_TIERS: ChampionshipRewardTier[] = [
  { rank: 1, rate: 50 },
  { rank: 2, rate: 30 },
  { rank: 3, rate: 20 }
]

const form = reactive({
  title: '',
  prizePool: '',
  timeRange: [] as string[],
  rewardTiers: DEFAULT_REWARD_TIERS.map((item) => ({ ...item })),
  fillVirtualBots: true
})

const totalRewardRate = computed(() =>
  Number(form.rewardTiers.reduce((sum, item) => sum + Number(item.rate || 0), 0).toFixed(2))
)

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

function formatRewardTiers(raw?: string | null): string {
  if (!raw || !raw.trim()) return '未配置'
  try {
    const parsed = JSON.parse(raw) as Array<Record<string, unknown>>
    if (!Array.isArray(parsed) || parsed.length === 0) return '未配置'
    return parsed
      .map((item, idx) => {
        const rank = Number(item.rank ?? idx + 1)
        const rawRate = Number(item.rate ?? item.percent ?? item.ratio ?? 0)
        const pct = rawRate > 0 && rawRate <= 1 ? Number((rawRate * 100).toFixed(2)) : rawRate
        return `第${rank}名 ${pct}%`
      })
      .join(' / ')
  } catch {
    return raw
  }
}

function isVirtualBotsEnabled(val?: boolean | number | null): boolean {
  return val === true || val === 1
}

function applyRewardTemplate(type: 'top3' | 'top5'): void {
  if (type === 'top3') {
    form.rewardTiers = [
      { rank: 1, rate: 50 },
      { rank: 2, rate: 30 },
      { rank: 3, rate: 20 }
    ]
    return
  }
  form.rewardTiers = [
    { rank: 1, rate: 40 },
    { rank: 2, rate: 25 },
    { rank: 3, rate: 15 },
    { rank: 4, rate: 12 },
    { rank: 5, rate: 8 }
  ]
}

function addRewardTier(): void {
  form.rewardTiers.push({
    rank: form.rewardTiers.length + 1,
    rate: 0
  })
}

function removeRewardTier(index: number): void {
  if (form.rewardTiers.length <= 1) return
  form.rewardTiers.splice(index, 1)
  form.rewardTiers.forEach((item, idx) => {
    item.rank = idx + 1
  })
}

function openCreateDialog(): void {
  form.title = ''
  form.prizePool = ''
  form.timeRange = []
  form.rewardTiers = DEFAULT_REWARD_TIERS.map((item) => ({ ...item }))
  form.fillVirtualBots = true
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

  if (form.rewardTiers.length === 0) {
    ElMessage.warning('请至少配置 1 档名次奖励比例')
    return
  }
  if (Math.abs(totalRewardRate.value - 100) > 0.01) {
    ElMessage.warning(`名次奖励比例合计必须为 100%，当前为 ${totalRewardRate.value}%`)
    return
  }

  const rewardTiersJson = JSON.stringify(
    form.rewardTiers.map((item, idx) => ({
      rank: idx + 1,
      rate: Number(item.rate)
    }))
  )

  submitting.value = true
  try {
    await createChampionship({
      title: form.title.trim(),
      prizePool: form.prizePool.trim(),
      startTime,
      endTime,
      rewardTiersJson,
      fillVirtualBots: form.fillVirtualBots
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
      <el-table-column label="总奖池" width="140" align="right">
        <template #default="{ row }">
          <span class="amount-positive">{{ formatAmount(row.rewardPool ?? row.prizePool, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="名次奖励阶梯" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span>{{ formatRewardTiers(row.rewardTiersJson) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="热场陪跑" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="isVirtualBotsEnabled(row.fillVirtualBots) ? 'success' : 'info'" size="small">
            {{ isVirtualBotsEnabled(row.fillVirtualBots) ? '已开启' : '未开启' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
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

    <el-dialog v-model="dialogVisible" title="新建锦标赛" width="600px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="120px">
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
        <el-form-item label="名次奖励阶梯" required>
          <div style="width: 100%">
            <div style="display: flex; align-items: center; gap: 8px; margin-bottom: 10px; flex-wrap: wrap">
              <el-button size="small" @click="applyRewardTemplate('top3')">
                默认 1/2/3 名 (50%/30%/20%)
              </el-button>
              <el-button size="small" @click="applyRewardTemplate('top5')">
                前 5 名 (40%/25%/15%/12%/8%)
              </el-button>
              <el-button size="small" type="primary" plain :icon="Plus" @click="addRewardTier">
                新增名次
              </el-button>
            </div>
            <div
              v-for="(tier, index) in form.rewardTiers"
              :key="index"
              style="display: flex; align-items: center; gap: 10px; margin-bottom: 8px"
            >
              <span style="width: 64px; color: var(--el-text-color-regular)">
                第 {{ index + 1 }} 名
              </span>
              <el-input-number
                v-model="tier.rate"
                :min="0"
                :max="100"
                :precision="2"
                :step="5"
                style="width: 160px"
              />
              <span>%</span>
              <el-button
                v-if="form.rewardTiers.length > 1"
                type="danger"
                link
                :icon="Delete"
                @click="removeRewardTier(index)"
              >
                移除
              </el-button>
            </div>
            <el-text :type="Math.abs(totalRewardRate - 100) <= 0.01 ? 'success' : 'danger'" size="small">
              当前合计比例：{{ totalRewardRate }}%（需等于 100%）
            </el-text>
          </div>
        </el-form-item>
        <el-form-item label="冷启动热场陪跑">
          <div style="display: flex; align-items: center; gap: 12px">
            <el-switch v-model="form.fillVirtualBots" />
            <el-text type="info" size="small">
              开启后，榜单不足 5 人时自动补充合规热场陪跑展示
            </el-text>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">确认创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>
