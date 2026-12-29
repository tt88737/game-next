<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Edit, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import {
  fetchActivityTiers,
  fetchTurntableSlots,
  updateActivityTier,
  updateTurntableSlot
} from '@/api/activity'
import type {
  ActCodeType,
  ActTierConfigRecord,
  ActTurntableSlotRecord,
  PageResult
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const ACT_CODE_OPTIONS: Array<{ label: string; value: ActCodeType; tagType: '' | 'success' | 'warning' }> = [
  { label: '每日签到（CHECK_IN）', value: 'CHECK_IN', tagType: '' },
  { label: '首充活动（FIRST_RECHARGE）', value: 'FIRST_RECHARGE', tagType: 'success' },
  { label: '新人礼包（NEW_USER）', value: 'NEW_USER', tagType: 'warning' }
]

const activeTab = ref<'tiers' | 'turntable'>('tiers')

// 活动档位配置
const tierLoading = ref(false)
const rawTiers = ref<ActTierConfigRecord[]>([])
const tierQuery = reactive({
  actCode: '' as ActCodeType | '',
  status: '' as number | ''
})

const tierData = computed(() => {
  return rawTiers.value.filter((item) => {
    if (tierQuery.actCode && item.actCode !== tierQuery.actCode) return false
    if (tierQuery.status !== '' && item.status !== tierQuery.status) return false
    return true
  })
})

const tierDialogVisible = ref(false)
const tierSubmitting = ref(false)
const tierFormRef = ref<FormInstance>()
const currentTier = ref<ActTierConfigRecord | null>(null)
const tierForm = reactive({
  tierName: '',
  thresholdAmount: 0,
  rewardAmount: 0,
  status: 1
})

const tierRules: FormRules = {
  tierName: [{ required: true, message: '请输入档位名称', trigger: 'blur' }],
  thresholdAmount: [
    { required: true, message: '请输入达标门槛金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('达标门槛金额不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  rewardAmount: [
    { required: true, message: '请输入奖励金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('奖励金额不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

// 大转盘奖池配置
const slotLoading = ref(false)
const slotData = ref<ActTurntableSlotRecord[]>([])

const totalActiveWeight = computed(() => {
  return slotData.value
    .filter((item) => item.status === 1)
    .reduce((sum, item) => sum + Math.max(0, Number(item.weight || 0)), 0)
})

const slotDialogVisible = ref(false)
const slotSubmitting = ref(false)
const slotFormRef = ref<FormInstance>()
const currentSlot = ref<ActTurntableSlotRecord | null>(null)
const slotForm = reactive({
  label: '',
  rewardAmount: 0,
  weight: 0,
  status: 1
})

const slotRules: FormRules = {
  label: [{ required: true, message: '请输入奖品名称', trigger: 'blur' }],
  rewardAmount: [
    { required: true, message: '请输入奖励金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('奖励金额不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  weight: [
    { required: true, message: '请输入抽奖权重', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('抽奖权重不能为负数'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function extractList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function actCodeMeta(code: ActCodeType) {
  return (
    ACT_CODE_OPTIONS.find((item) => item.value === code) ?? {
      label: code,
      value: code,
      tagType: '' as const
    }
  )
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

function calcSlotProbability(row: ActTurntableSlotRecord): string {
  if (row.status !== 1 || totalActiveWeight.value <= 0) return '0.00%'
  const pct = (Math.max(0, Number(row.weight || 0)) / totalActiveWeight.value) * 100
  return `${pct.toFixed(2)}%`
}

async function loadTiers(): Promise<void> {
  tierLoading.value = true
  try {
    const res = await fetchActivityTiers({
      actCode: tierQuery.actCode || undefined,
      status: tierQuery.status === '' ? undefined : tierQuery.status
    })
    rawTiers.value = extractList(res)
  } finally {
    tierLoading.value = false
  }
}

async function loadSlots(): Promise<void> {
  slotLoading.value = true
  try {
    const res = await fetchTurntableSlots()
    slotData.value = extractList(res)
  } finally {
    slotLoading.value = false
  }
}

function handleTierSearch(): void {
  void loadTiers()
}

function handleTierReset(): void {
  tierQuery.actCode = ''
  tierQuery.status = ''
  void loadTiers()
}

function openTierEditDialog(row: ActTierConfigRecord): void {
  currentTier.value = row
  tierForm.tierName = row.tierName || ''
  tierForm.thresholdAmount = Number(row.thresholdAmount ?? 0)
  tierForm.rewardAmount = Number(row.rewardAmount ?? 0)
  tierForm.status = row.status ?? 1
  tierDialogVisible.value = true
  tierFormRef.value?.clearValidate()
}

async function submitTierEdit(): Promise<void> {
  if (!tierFormRef.value || !currentTier.value) return
  const valid = await tierFormRef.value.validate().catch(() => false)
  if (!valid) return

  tierSubmitting.value = true
  try {
    await updateActivityTier(currentTier.value.id, {
      tierName: tierForm.tierName.trim(),
      thresholdAmount: Number(tierForm.thresholdAmount),
      rewardAmount: Number(tierForm.rewardAmount),
      status: tierForm.status
    })
    ElMessage.success(`活动档位【${tierForm.tierName.trim()}】配置已保存`)
    tierDialogVisible.value = false
    await loadTiers()
  } finally {
    tierSubmitting.value = false
  }
}

function openSlotEditDialog(row: ActTurntableSlotRecord): void {
  currentSlot.value = row
  slotForm.label = row.label || ''
  slotForm.rewardAmount = Number(row.rewardAmount ?? 0)
  slotForm.weight = Number(row.weight ?? 0)
  slotForm.status = row.status ?? 1
  slotDialogVisible.value = true
  slotFormRef.value?.clearValidate()
}

async function submitSlotEdit(): Promise<void> {
  if (!slotFormRef.value || !currentSlot.value) return
  const valid = await slotFormRef.value.validate().catch(() => false)
  if (!valid) return

  slotSubmitting.value = true
  try {
    await updateTurntableSlot(currentSlot.value.id, {
      label: slotForm.label.trim(),
      rewardAmount: Number(slotForm.rewardAmount),
      weight: Number(slotForm.weight),
      status: slotForm.status
    })
    ElMessage.success(`转盘奖格【#${currentSlot.value.slotNo} ${slotForm.label.trim()}】已保存`)
    slotDialogVisible.value = false
    await loadSlots()
  } finally {
    slotSubmitting.value = false
  }
}

onMounted(() => {
  void Promise.all([loadTiers(), loadSlots()])
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="活动档位配置" name="tiers">
        <div class="search-bar">
          <el-select
            v-model="tierQuery.actCode"
            placeholder="全部活动类型"
            clearable
            style="width: 220px"
            @change="handleTierSearch"
          >
            <el-option
              v-for="item in ACT_CODE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-select
            v-model="tierQuery.status"
            placeholder="全部状态"
            clearable
            style="width: 130px"
            @change="handleTierSearch"
          >
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleTierSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleTierReset">重置</el-button>
        </div>

        <el-table v-loading="tierLoading" :data="tierData" border stripe>
          <el-table-column label="活动类型" min-width="190">
            <template #default="{ row }">
              <el-tag :type="actCodeMeta(row.actCode).tagType" size="small">
                {{ actCodeMeta(row.actCode).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="tierNo" label="档位序号" width="95" align="center">
            <template #default="{ row }">第 {{ row.tierNo }} 档</template>
          </el-table-column>
          <el-table-column prop="tierName" label="档位名称" min-width="150" />
          <el-table-column label="达标门槛" width="140" align="right">
            <template #default="{ row }">{{ formatAmount(row.thresholdAmount, 2) }}</template>
          </el-table-column>
          <el-table-column label="奖励金额" width="140" align="right">
            <template #default="{ row }">
              <span class="amount-positive">{{ formatAmount(row.rewardAmount, 2) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="95" align="center">
            <template #default="{ row }">
              <el-tag :type="statusMeta(row.status).type" size="small">
                {{ statusMeta(row.status).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'activity:rule:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openTierEditDialog(row)"
              >
                编辑
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="大转盘奖池配置" name="turntable">
        <div class="search-bar toolbar-between">
          <span class="pool-summary">
            当前启用奖池总权重：<strong>{{ totalActiveWeight }}</strong>
          </span>
          <el-button :icon="Refresh" :loading="slotLoading" @click="loadSlots">
            刷新奖池
          </el-button>
        </div>

        <el-table v-loading="slotLoading" :data="slotData" border stripe>
          <el-table-column prop="slotNo" label="格子序号" width="100" align="center">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">#{{ row.slotNo }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="label" label="奖品文案" min-width="160" />
          <el-table-column label="奖励金额" width="140" align="right">
            <template #default="{ row }">
              <span :class="Number(row.rewardAmount) > 0 ? 'amount-positive' : 'muted-text'">
                {{ formatAmount(row.rewardAmount, 2) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="weight" label="抽奖权重" width="110" align="right" />
          <el-table-column label="预计中奖概率" width="130" align="right">
            <template #default="{ row }">{{ calcSlotProbability(row) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="95" align="center">
            <template #default="{ row }">
              <el-tag :type="statusMeta(row.status).type" size="small">
                {{ statusMeta(row.status).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'activity:rule:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openSlotEditDialog(row)"
              >
                编辑
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 编辑活动档位弹窗 -->
    <el-dialog v-model="tierDialogVisible" title="编辑活动档位配置" width="460px" destroy-on-close>
      <el-form ref="tierFormRef" :model="tierForm" :rules="tierRules" label-width="100px">
        <el-form-item label="活动类型">
          <el-input
            :model-value="currentTier ? actCodeMeta(currentTier.actCode).label : ''"
            disabled
          />
        </el-form-item>
        <el-form-item label="档位序号">
          <el-input :model-value="currentTier ? `第 ${currentTier.tierNo} 档` : ''" disabled />
        </el-form-item>
        <el-form-item label="档位名称" prop="tierName">
          <el-input v-model="tierForm.tierName" placeholder="请输入档位名称" clearable />
        </el-form-item>
        <el-form-item label="达标门槛" prop="thresholdAmount">
          <el-input-number
            v-model="tierForm.thresholdAmount"
            :min="0"
            :precision="2"
            :step="10"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="奖励金额" prop="rewardAmount">
          <el-input-number
            v-model="tierForm.rewardAmount"
            :min="0"
            :precision="2"
            :step="1"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="tierForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="tierDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="tierSubmitting" @click="submitTierEdit">
          保存修改
        </el-button>
      </template>
    </el-dialog>

    <!-- 编辑转盘奖格弹窗 -->
    <el-dialog v-model="slotDialogVisible" title="编辑大转盘奖格" width="460px" destroy-on-close>
      <el-form ref="slotFormRef" :model="slotForm" :rules="slotRules" label-width="100px">
        <el-form-item label="格子序号">
          <el-input :model-value="currentSlot ? `#${currentSlot.slotNo}` : ''" disabled />
        </el-form-item>
        <el-form-item label="奖品文案" prop="label">
          <el-input v-model="slotForm.label" placeholder="如 8.88 元彩金 / 谢谢参与" clearable />
        </el-form-item>
        <el-form-item label="奖励金额" prop="rewardAmount">
          <el-input-number
            v-model="slotForm.rewardAmount"
            :min="0"
            :precision="2"
            :step="1"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="抽奖权重" prop="weight">
          <el-input-number
            v-model="slotForm.weight"
            :min="0"
            :max="100000"
            :step="10"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="slotForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="slotDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="slotSubmitting" @click="submitSlotEdit">
          保存修改
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar-between {
  justify-content: space-between;
  align-items: center;
}

.pool-summary {
  font-size: 13px;
  color: #4b5563;
}

.amount-positive {
  color: #059669;
  font-weight: 600;
}

.muted-text {
  color: #9ca3af;
}
</style>
