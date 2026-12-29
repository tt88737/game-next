<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import Decimal from 'decimal.js'
import { Edit, Refresh } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { fetchLotteryWinRates, formatGameKindLabel, updateLotteryWinRate } from '@/api/game'
import type { LotteryControlMode, LotteryWinRateConfigRecord, PageResult } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<LotteryWinRateConfigRecord[]>([])

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const currentRow = ref<LotteryWinRateConfigRecord | null>(null)

const form = reactive({
  controlMode: 'RANDOM' as LotteryControlMode,
  targetKillRate: 0.05,
  minPoolBet: 0,
  status: 1
})

const CONTROL_MODE_OPTIONS: Array<{
  value: LotteryControlMode
  label: string
  tagType: 'info' | 'danger' | 'warning'
}> = [
  { value: 'RANDOM', label: '纯随机开奖', tagType: 'info' },
  { value: 'KILL_PROFIT', label: '最大杀率（最小赔付）', tagType: 'danger' },
  { value: 'TARGET_RATE', label: '目标杀率控盘', tagType: 'warning' }
]

const rules: FormRules = {
  controlMode: [{ required: true, message: '请选择控盘模式', trigger: 'change' }],
  targetKillRate: [
    { required: true, message: '请输入目标杀率', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        const num = Number(value)
        if (Number.isNaN(num) || num < 0 || num > 0.5) {
          callback(new Error('目标杀率需在 0 ~ 0.5 之间（即 0% ~ 50%）'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  minPoolBet: [
    { required: true, message: '请输入触发奖池门槛', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        const num = Number(value)
        if (Number.isNaN(num) || num < 0) {
          callback(new Error('触发奖池门槛不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function extractList(
  res: LotteryWinRateConfigRecord[] | PageResult<LotteryWinRateConfigRecord>
): LotteryWinRateConfigRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function controlModeMeta(mode: LotteryControlMode): {
  label: string
  tagType: 'info' | 'danger' | 'warning'
} {
  return (
    CONTROL_MODE_OPTIONS.find((item) => item.value === mode) ?? {
      label: mode || '-',
      tagType: 'info'
    }
  )
}

function formatKillRatePercent(rate: string | number | undefined): string {
  if (rate === undefined || rate === null || rate === '') return '0.00%'
  try {
    return `${new Decimal(rate).times(100).toFixed(2)}%`
  } catch {
    return String(rate)
  }
}

async function loadWinRates(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchLotteryWinRates()
    tableData.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function openEditDialog(row: LotteryWinRateConfigRecord): void {
  currentRow.value = row
  form.controlMode = row.controlMode || 'RANDOM'
  form.targetKillRate = Number(row.targetKillRate ?? 0)
  form.minPoolBet = Number(row.minPoolBet ?? 0)
  form.status = row.status ?? 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value || !currentRow.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await updateLotteryWinRate(currentRow.value.id, {
      controlMode: form.controlMode,
      targetKillRate: Number(form.targetKillRate),
      minPoolBet: Number(form.minPoolBet),
      status: form.status
    })
    ElMessage.success(`${formatGameKindLabel(currentRow.value.gameKind)} 自动控盘配置已保存`)
    dialogVisible.value = false
    await loadWinRates()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadWinRates()
})
</script>

<template>
  <div class="page-card">
    <div class="section-header">
      <div>
        <h3 class="section-title">彩票自动控盘配置</h3>
        <p class="section-desc">
          开奖优先级：手动预设开奖号 &gt; 启用自动控盘且本期总投注 &ge; 触发奖池门槛 &gt; 纯随机开奖。
        </p>
      </div>
      <el-button :icon="Refresh" @click="loadWinRates">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column label="彩种" min-width="150">
        <template #default="{ row }">
          <span class="kind-name">{{ formatGameKindLabel(row.gameKind) }}</span>
          <span class="kind-code">({{ row.gameKind }})</span>
        </template>
      </el-table-column>
      <el-table-column label="控盘模式" min-width="170">
        <template #default="{ row }">
          <el-tag :type="controlModeMeta(row.controlMode).tagType">
            {{ controlModeMeta(row.controlMode).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="目标杀率" min-width="130" align="right">
        <template #default="{ row }">
          <span class="rate-text">{{ formatKillRatePercent(row.targetKillRate) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="触发奖池门槛" min-width="150" align="right">
        <template #default="{ row }">
          {{ formatAmount(row.minPoolBet, 2) }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perm="'game:winrate:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEditDialog(row)"
          >
            编辑
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" title="编辑自动控盘配置" width="500px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="120px">
        <el-form-item label="彩种">
          <el-input
            :model-value="`${formatGameKindLabel(currentRow?.gameKind)} (${currentRow?.gameKind || ''})`"
            disabled
          />
        </el-form-item>
        <el-form-item label="控盘模式" prop="controlMode">
          <el-select v-model="form.controlMode" style="width: 100%">
            <el-option
              v-for="item in CONTROL_MODE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="目标杀率" prop="targetKillRate">
          <div class="rate-input-wrap">
            <el-input-number
              v-model="form.targetKillRate"
              :min="0"
              :max="0.5"
              :step="0.01"
              :precision="4"
              style="width: 200px"
            />
            <span class="rate-hint">即 {{ formatKillRatePercent(form.targetKillRate) }}</span>
          </div>
        </el-form-item>
        <el-form-item label="触发奖池门槛" prop="minPoolBet">
          <el-input-number
            v-model="form.minPoolBet"
            :min="0"
            :step="100"
            :precision="2"
            style="width: 200px"
          />
        </el-form-item>
        <el-form-item label="启停状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.section-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.section-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
}

.section-desc {
  margin: 6px 0 0;
  font-size: 13px;
  color: #6b7280;
}

.kind-name {
  font-weight: 600;
  color: #1f2937;
}

.kind-code {
  margin-left: 6px;
  font-size: 12px;
  color: #6b7280;
}

.rate-text {
  font-weight: 600;
  color: #d97706;
}

.rate-input-wrap {
  display: flex;
  align-items: center;
  gap: 12px;
}

.rate-hint {
  font-size: 13px;
  color: #6b7280;
}
</style>
