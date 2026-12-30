<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Delete, Edit, MagicStick, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  createActivityTask,
  createReliefConfig,
  deleteReliefConfig,
  fetchActivityTasks,
  fetchReliefConfigs,
  updateActivityTask,
  updateReliefConfig
} from '@/api/activity'
import type {
  ActReliefConfigRecord,
  ActTaskConfigRecord,
  ActTaskType,
  PageResult
} from '@/types/api'
import { extractPageList, formatAmount } from '@/utils/format'

const TASK_TYPE_OPTIONS: Array<{ label: string; value: ActTaskType; tagType: 'primary' | 'warning' }> = [
  { label: '每日任务（DAILY）', value: 'DAILY', tagType: 'primary' },
  { label: '每周任务（WEEKLY）', value: 'WEEKLY', tagType: 'warning' }
]

const activeTab = ref<'tasks' | 'relief'>('tasks')

// 打码任务配置
const taskLoading = ref(false)
const rawTasks = ref<ActTaskConfigRecord[]>([])
const taskQuery = reactive({
  taskType: '' as ActTaskType | '',
  status: '' as number | ''
})

const taskData = computed(() => {
  return rawTasks.value.filter((item) => {
    if (taskQuery.taskType && item.taskType !== taskQuery.taskType) return false
    if (taskQuery.status !== '' && item.status !== taskQuery.status) return false
    return true
  })
})

const taskDialogVisible = ref(false)
const taskSubmitting = ref(false)
const taskFormRef = ref<FormInstance>()
const editingTask = ref<ActTaskConfigRecord | null>(null)
const taskForm = reactive({
  taskCode: '',
  taskType: 'DAILY' as ActTaskType,
  title: '',
  targetBet: 0,
  rewardAmount: 0,
  turnoverMultiplier: 1,
  dailyBudgetLimit: 0,
  sortOrder: 1,
  status: 1
})

const taskRules: FormRules = {
  taskCode: [
    { required: true, message: '请输入任务编码', trigger: 'blur' },
    { min: 2, max: 32, message: '任务编码长度需在 2~32 个字符之间', trigger: 'blur' }
  ],
  taskType: [{ required: true, message: '请选择任务类型', trigger: 'change' }],
  title: [{ required: true, message: '请输入任务标题', trigger: 'blur' }],
  targetBet: [
    { required: true, message: '请输入目标打码量', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) <= 0) {
          callback(new Error('目标打码量必须大于 0'))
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
        if (Number.isNaN(Number(value)) || Number(value) <= 0) {
          callback(new Error('奖励金额必须大于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  turnoverMultiplier: [
    { required: true, message: '请输入奖励打码倍数', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('打码倍数不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  dailyBudgetLimit: [
    { required: true, message: '请输入单日预算上限（0 为不限）', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('单日预算上限不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  sortOrder: [{ required: true, message: '请输入排序值', trigger: 'change' }],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

// 亏损救济金配置
const reliefLoading = ref(false)
const reliefData = ref<ActReliefConfigRecord[]>([])

const reliefDialogVisible = ref(false)
const reliefSubmitting = ref(false)
const reliefFormRef = ref<FormInstance>()
const currentRelief = ref<ActReliefConfigRecord | null>(null)
const reliefForm = reactive({
  minLossAmount: 0,
  rewardAmount: 0,
  sortOrder: 1,
  status: 1
})

const reliefRules: FormRules = {
  minLossAmount: [
    { required: true, message: '请输入最低亏损门槛', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) <= 0) {
          callback(new Error('最低亏损门槛必须大于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  rewardAmount: [
    { required: true, message: '请输入救济金金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) <= 0) {
          callback(new Error('救济金金额必须大于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  sortOrder: [{ required: true, message: '请输入排序值', trigger: 'change' }],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function extractList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function taskTypeMeta(type?: string): { label: string; tagType: 'primary' | 'warning' | 'info' } {
  const normalized = String(type || '').trim().toUpperCase()
  const matched = TASK_TYPE_OPTIONS.find((item) => item.value === normalized)
  if (matched) return matched
  return {
    label: normalized || '未分类',
    tagType: 'info'
  }
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

async function loadTasks(): Promise<void> {
  taskLoading.value = true
  try {
    const res = await fetchActivityTasks({
      taskType: taskQuery.taskType || undefined,
      status: taskQuery.status === '' ? undefined : taskQuery.status
    })
    rawTasks.value = extractList(res)
  } finally {
    taskLoading.value = false
  }
}

async function loadReliefConfigs(): Promise<void> {
  reliefLoading.value = true
  try {
    const res = await fetchReliefConfigs()
    reliefData.value = extractList(res)
  } finally {
    reliefLoading.value = false
  }
}

function handleTaskSearch(): void {
  void loadTasks()
}

function handleTaskReset(): void {
  taskQuery.taskType = ''
  taskQuery.status = ''
  void loadTasks()
}

function generateTaskCode(): void {
  const prefix = taskForm.taskType || 'DAILY'
  const target = Math.max(0, Math.round(Number(taskForm.targetBet) || 0))
  const base = `${prefix}_BET_${target}`
  const exists = rawTasks.value.some((item) => item.taskCode?.toUpperCase() === base)
  taskForm.taskCode = exists ? `${base}_${rawTasks.value.length + 1}` : base
  void taskFormRef.value?.validateField('taskCode').catch(() => undefined)
}

function openCreateTaskDialog(): void {
  editingTask.value = null
  taskForm.taskType = 'DAILY'
  taskForm.title = ''
  taskForm.targetBet = 1000
  taskForm.rewardAmount = 10
  taskForm.turnoverMultiplier = 1
  taskForm.dailyBudgetLimit = 0
  taskForm.sortOrder = rawTasks.value.length + 1
  taskForm.status = 1
  generateTaskCode()
  taskDialogVisible.value = true
  taskFormRef.value?.clearValidate()
}

function openEditTaskDialog(row: ActTaskConfigRecord): void {
  editingTask.value = row
  taskForm.taskCode = row.taskCode || ''
  taskForm.taskType = row.taskType || 'DAILY'
  taskForm.title = row.title || ''
  taskForm.targetBet = Number(row.targetBet ?? 0)
  taskForm.rewardAmount = Number(row.rewardAmount ?? 0)
  taskForm.turnoverMultiplier = Number(row.turnoverMultiplier ?? 1)
  taskForm.dailyBudgetLimit = Number(row.dailyBudgetLimit ?? 0)
  taskForm.sortOrder = Number(row.sortOrder ?? 0)
  taskForm.status = row.status ?? 1
  taskDialogVisible.value = true
  taskFormRef.value?.clearValidate()
}

async function submitTask(): Promise<void> {
  if (!taskFormRef.value) return
  const valid = await taskFormRef.value.validate().catch(() => false)
  if (!valid) return

  const payload = {
    taskCode: taskForm.taskCode.trim().toUpperCase(),
    taskType: taskForm.taskType,
    title: taskForm.title.trim(),
    targetBet: Number(taskForm.targetBet),
    rewardAmount: Number(taskForm.rewardAmount),
    turnoverMultiplier: Number(taskForm.turnoverMultiplier ?? 1),
    dailyBudgetLimit: Number(taskForm.dailyBudgetLimit ?? 0),
    sortOrder: Number(taskForm.sortOrder),
    status: taskForm.status
  }

  taskSubmitting.value = true
  try {
    if (editingTask.value) {
      await updateActivityTask(editingTask.value.id, payload)
      ElMessage.success(`打码任务【${payload.title}】已更新`)
    } else {
      await createActivityTask(payload)
      ElMessage.success(`打码任务【${payload.title}】已创建`)
    }
    taskDialogVisible.value = false
    await loadTasks()
  } finally {
    taskSubmitting.value = false
  }
}

function openReliefCreateDialog(): void {
  currentRelief.value = null
  reliefForm.minLossAmount = 1000
  reliefForm.rewardAmount = 20
  reliefForm.sortOrder = reliefData.value.length + 1
  reliefForm.status = 1
  reliefDialogVisible.value = true
  reliefFormRef.value?.clearValidate()
}

function openReliefEditDialog(row: ActReliefConfigRecord): void {
  currentRelief.value = row
  reliefForm.minLossAmount = Number(row.minLossAmount ?? 0)
  reliefForm.rewardAmount = Number(row.rewardAmount ?? 0)
  reliefForm.sortOrder = Number(row.sortOrder ?? 0)
  reliefForm.status = row.status ?? 1
  reliefDialogVisible.value = true
  reliefFormRef.value?.clearValidate()
}

async function submitReliefEdit(): Promise<void> {
  if (!reliefFormRef.value) return
  const valid = await reliefFormRef.value.validate().catch(() => false)
  if (!valid) return

  const payload = {
    minLossAmount: Number(reliefForm.minLossAmount),
    rewardAmount: Number(reliefForm.rewardAmount),
    sortOrder: Number(reliefForm.sortOrder),
    status: reliefForm.status
  }

  reliefSubmitting.value = true
  try {
    if (currentRelief.value) {
      await updateReliefConfig(currentRelief.value.id, payload)
      ElMessage.success(`救济金阶梯 #${currentRelief.value.id} 配置已保存`)
    } else {
      await createReliefConfig(payload)
      ElMessage.success('救济金阶梯已新增')
    }
    reliefDialogVisible.value = false
    await loadReliefConfigs()
  } finally {
    reliefSubmitting.value = false
  }
}

async function handleDeleteRelief(row: ActReliefConfigRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除救济金阶梯 #${row.id}（最低亏损 ${formatAmount(row.minLossAmount, 2)} / 救济金 ${formatAmount(row.rewardAmount, 2)}）吗？`,
      '删除救济金阶梯',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消'
      }
    )
  } catch {
    return
  }

  await deleteReliefConfig(row.id)
  ElMessage.success(`救济金阶梯 #${row.id} 已删除`)
  await loadReliefConfigs()
}

onMounted(() => {
  void Promise.all([loadTasks(), loadReliefConfigs()])
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="打码任务配置" name="tasks">
        <div class="search-bar toolbar-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-select
              v-model="taskQuery.taskType"
              placeholder="全部任务类型"
              clearable
              style="width: 190px"
              @change="handleTaskSearch"
            >
              <el-option
                v-for="item in TASK_TYPE_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-select
              v-model="taskQuery.status"
              placeholder="全部状态"
              clearable
              style="width: 130px"
              @change="handleTaskSearch"
            >
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
            <el-button type="primary" :icon="Search" @click="handleTaskSearch">查询</el-button>
            <el-button :icon="Refresh" @click="handleTaskReset">重置</el-button>
          </div>
          <el-button
            v-perm="'activity:task:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateTaskDialog"
          >
            新增任务
          </el-button>
        </div>

        <el-table v-loading="taskLoading" :data="taskData" border stripe>
          <el-table-column prop="id" label="ID" width="65" align="center" />
          <el-table-column prop="taskCode" label="任务编码" min-width="125" show-overflow-tooltip />
          <el-table-column label="任务类型" width="165" align="center">
            <template #default="{ row }">
              <el-tag :type="taskTypeMeta(row.taskType).tagType" size="small">
                {{ taskTypeMeta(row.taskType).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="title" label="任务名称" min-width="140" show-overflow-tooltip />
          <el-table-column label="目标打码量" width="115" align="right">
            <template #default="{ row }">{{ formatAmount(row.targetBet, 2) }}</template>
          </el-table-column>
          <el-table-column label="奖励金额" width="105" align="right">
            <template #default="{ row }">
              <span class="amount-positive">{{ formatAmount(row.rewardAmount, 2) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="打码倍数" width="95" align="center">
            <template #default="{ row }">{{ Number(row.turnoverMultiplier ?? 1) }}x</template>
          </el-table-column>
          <el-table-column label="单日预算上限" width="125" align="right">
            <template #default="{ row }">
              {{ Number(row.dailyBudgetLimit ?? 0) > 0 ? formatAmount(row.dailyBudgetLimit, 2) : '不限' }}
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="65" align="center" />
          <el-table-column label="状态" width="80" align="center">
            <template #default="{ row }">
              <el-tag :type="statusMeta(row.status).type" size="small">
                {{ statusMeta(row.status).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="85" align="center" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'activity:task:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openEditTaskDialog(row)"
              >
                编辑
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="亏损救济金配置" name="relief">
        <div class="search-bar toolbar-between">
          <span class="pool-summary">
            按昨日净亏损（总投注 - 总派奖）匹配最高达标阶梯，每日限领 1 次
          </span>
          <div class="flex items-center gap-2">
            <el-button :icon="Refresh" :loading="reliefLoading" @click="loadReliefConfigs">
              刷新配置
            </el-button>
            <el-button
              v-perm="'activity:task:save'"
              type="primary"
              :icon="Plus"
              @click="openReliefCreateDialog"
            >
              + 新增阶梯
            </el-button>
          </div>
        </div>

        <el-table v-loading="reliefLoading" :data="reliefData" border stripe>
          <el-table-column prop="id" label="阶梯ID" width="95" align="center" />
          <el-table-column label="最低亏损门槛" min-width="160" align="right">
            <template #default="{ row }">{{ formatAmount(row.minLossAmount, 2) }}</template>
          </el-table-column>
          <el-table-column label="救济金金额" min-width="160" align="right">
            <template #default="{ row }">
              <span class="amount-positive">{{ formatAmount(row.rewardAmount, 2) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="100" align="center" />
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="statusMeta(row.status).type" size="small">
                {{ statusMeta(row.status).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'activity:task:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openReliefEditDialog(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'activity:task:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteRelief(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 新增/编辑打码任务弹窗 -->
    <el-dialog
      v-model="taskDialogVisible"
      :title="editingTask ? '编辑打码任务' : '新增打码任务'"
      width="520px"
      destroy-on-close
    >
      <el-form ref="taskFormRef" :model="taskForm" :rules="taskRules" label-width="118px">
        <el-form-item label="任务编码" prop="taskCode">
          <div class="flex w-full items-center gap-2">
            <el-input
              v-model="taskForm.taskCode"
              :disabled="Boolean(editingTask)"
              placeholder="例如：DAILY_BET_1000"
              maxlength="32"
              clearable
            />
            <el-button
              v-if="!editingTask"
              :icon="MagicStick"
              @click="generateTaskCode"
            >
              自动生成编码
            </el-button>
          </div>
        </el-form-item>
        <el-form-item label="任务类型" prop="taskType">
          <el-select v-model="taskForm.taskType" style="width: 100%">
            <el-option
              v-for="item in TASK_TYPE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="任务名称" prop="title">
          <el-input v-model="taskForm.title" placeholder="例如：每日打码满 1000" maxlength="64" clearable />
        </el-form-item>
        <el-form-item label="目标打码量" prop="targetBet">
          <el-input-number
            v-model="taskForm.targetBet"
            :min="1"
            :precision="2"
            :step="100"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="奖励金额" prop="rewardAmount">
          <el-input-number
            v-model="taskForm.rewardAmount"
            :min="0.01"
            :precision="2"
            :step="5"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="奖励打码倍数" prop="turnoverMultiplier">
          <el-input-number
            v-model="taskForm.turnoverMultiplier"
            :min="0"
            :max="100"
            :precision="2"
            :step="1"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="单日预算上限" prop="dailyBudgetLimit">
          <div class="w-full">
            <el-input-number
              v-model="taskForm.dailyBudgetLimit"
              :min="0"
              :precision="2"
              :step="1000"
              style="width: 100%"
            />
            <div class="mt-1 text-xs text-slate-400">0 为不限每日总发放预算</div>
          </div>
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number
            v-model="taskForm.sortOrder"
            :min="0"
            :max="9999"
            :step="1"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="taskForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="taskDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="taskSubmitting" @click="submitTask">
          {{ editingTask ? '保存修改' : '确认创建' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 新增/编辑亏损救济金弹窗 -->
    <el-dialog
      v-model="reliefDialogVisible"
      :title="currentRelief ? '编辑亏损救济金配置' : '新增亏损救济金阶梯'"
      width="460px"
      destroy-on-close
    >
      <el-form ref="reliefFormRef" :model="reliefForm" :rules="reliefRules" label-width="115px">
        <el-form-item v-if="currentRelief" label="阶梯ID">
          <el-input :model-value="`#${currentRelief.id}`" disabled />
        </el-form-item>
        <el-form-item label="最低亏损门槛" prop="minLossAmount">
          <el-input-number
            v-model="reliefForm.minLossAmount"
            :min="1"
            :precision="2"
            :step="100"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="救济金金额" prop="rewardAmount">
          <el-input-number
            v-model="reliefForm.rewardAmount"
            :min="0.01"
            :precision="2"
            :step="5"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number
            v-model="reliefForm.sortOrder"
            :min="0"
            :max="9999"
            :step="1"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="reliefForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reliefDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="reliefSubmitting" @click="submitReliefEdit">
          {{ currentRelief ? '保存修改' : '确认新增' }}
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
</style>
