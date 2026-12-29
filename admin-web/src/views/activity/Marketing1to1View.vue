<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  deleteInvitationTier,
  deleteRedepositTier,
  fetchInvitationTiers,
  fetchRedepositTiers,
  saveInvitationTier,
  saveRedepositTier
} from '@/api/activity'
import type {
  ActInvitationTierRecord,
  ActRedepositTierRecord,
  PageResult,
  RedepositPeriodType
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const activeTab = ref<'invitation' | 'redeposit'>('invitation')

function extractList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function statusMeta(status?: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

function periodMeta(periodType?: string): { text: string; type: '' | 'warning' } {
  if (periodType === 'WEEKLY') {
    return { text: '每周复充（WEEKLY）', type: 'warning' }
  }
  return { text: '每日复充（DAILY）', type: '' }
}

// ==================== Tab 1: 邀请阶梯奖励 ====================
const invitationLoading = ref(false)
const invitationList = ref<ActInvitationTierRecord[]>([])

const invitationDialogVisible = ref(false)
const invitationSubmitting = ref(false)
const invitationIsEdit = ref(false)
const invitationEditId = ref<string | number | null>(null)
const invitationFormRef = ref<FormInstance>()

const invitationForm = reactive({
  invitedCount: 1,
  minRechargeAmount: 100,
  rewardAmount: 18,
  status: 1
})

const invitationRules: FormRules = {
  invitedCount: [
    { required: true, message: '请输入有效邀请人数门槛', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (!Number.isInteger(Number(value)) || Number(value) < 1) {
          callback(new Error('有效邀请人数必须为大于等于 1 的整数'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  minRechargeAmount: [
    { required: true, message: '请输入被邀请人最低充值门槛', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('最低充值门槛不能小于 0'))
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
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

async function loadInvitationTiers(): Promise<void> {
  invitationLoading.value = true
  try {
    const res = await fetchInvitationTiers()
    invitationList.value = extractList(res)
  } finally {
    invitationLoading.value = false
  }
}

function openCreateInvitation(): void {
  invitationIsEdit.value = false
  invitationEditId.value = null
  invitationForm.invitedCount = 1
  invitationForm.minRechargeAmount = 100
  invitationForm.rewardAmount = 18
  invitationForm.status = 1
  invitationDialogVisible.value = true
  invitationFormRef.value?.clearValidate()
}

function openEditInvitation(row: ActInvitationTierRecord): void {
  invitationIsEdit.value = true
  invitationEditId.value = row.id
  invitationForm.invitedCount = Number(row.invitedCount ?? 1)
  invitationForm.minRechargeAmount = Number(row.minRechargeAmount ?? 0)
  invitationForm.rewardAmount = Number(row.rewardAmount ?? 0)
  invitationForm.status = row.status ?? 1
  invitationDialogVisible.value = true
  invitationFormRef.value?.clearValidate()
}

async function submitInvitation(): Promise<void> {
  if (!invitationFormRef.value) return
  const valid = await invitationFormRef.value.validate().catch(() => false)
  if (!valid) return

  invitationSubmitting.value = true
  try {
    await saveInvitationTier({
      id: invitationIsEdit.value && invitationEditId.value !== null ? invitationEditId.value : undefined,
      invitedCount: Number(invitationForm.invitedCount),
      minRechargeAmount: Number(invitationForm.minRechargeAmount),
      rewardAmount: Number(invitationForm.rewardAmount),
      status: invitationForm.status
    })
    ElMessage.success(invitationIsEdit.value ? '邀请阶梯奖励已更新' : '邀请阶梯奖励已新增')
    invitationDialogVisible.value = false
    await loadInvitationTiers()
  } finally {
    invitationSubmitting.value = false
  }
}

async function handleDeleteInvitation(row: ActInvitationTierRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除「邀请满 ${row.invitedCount} 人」阶梯奖励吗？`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消'
      }
    )
    await deleteInvitationTier(row.id)
    ElMessage.success('邀请阶梯奖励已删除')
    await loadInvitationTiers()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

// ==================== Tab 2: 日常复充阶梯 ====================
const redepositLoading = ref(false)
const redepositList = ref<ActRedepositTierRecord[]>([])

const redepositDialogVisible = ref(false)
const redepositSubmitting = ref(false)
const redepositIsEdit = ref(false)
const redepositEditId = ref<string | number | null>(null)
const redepositFormRef = ref<FormInstance>()

const redepositForm = reactive({
  periodType: 'DAILY' as RedepositPeriodType,
  minRechargeAmount: 500,
  rewardAmount: 15,
  status: 1
})

const redepositRules: FormRules = {
  periodType: [{ required: true, message: '请选择周期类型', trigger: 'change' }],
  minRechargeAmount: [
    { required: true, message: '请输入最低复充门槛金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) <= 0) {
          callback(new Error('最低复充门槛金额必须大于 0'))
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
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

async function loadRedepositTiers(): Promise<void> {
  redepositLoading.value = true
  try {
    const res = await fetchRedepositTiers()
    redepositList.value = extractList(res)
  } finally {
    redepositLoading.value = false
  }
}

function openCreateRedeposit(): void {
  redepositIsEdit.value = false
  redepositEditId.value = null
  redepositForm.periodType = 'DAILY'
  redepositForm.minRechargeAmount = 500
  redepositForm.rewardAmount = 15
  redepositForm.status = 1
  redepositDialogVisible.value = true
  redepositFormRef.value?.clearValidate()
}

function openEditRedeposit(row: ActRedepositTierRecord): void {
  redepositIsEdit.value = true
  redepositEditId.value = row.id
  redepositForm.periodType = row.periodType === 'WEEKLY' ? 'WEEKLY' : 'DAILY'
  redepositForm.minRechargeAmount = Number(row.minRechargeAmount ?? 0)
  redepositForm.rewardAmount = Number(row.rewardAmount ?? 0)
  redepositForm.status = row.status ?? 1
  redepositDialogVisible.value = true
  redepositFormRef.value?.clearValidate()
}

async function submitRedeposit(): Promise<void> {
  if (!redepositFormRef.value) return
  const valid = await redepositFormRef.value.validate().catch(() => false)
  if (!valid) return

  redepositSubmitting.value = true
  try {
    await saveRedepositTier({
      id: redepositIsEdit.value && redepositEditId.value !== null ? redepositEditId.value : undefined,
      periodType: redepositForm.periodType,
      minRechargeAmount: Number(redepositForm.minRechargeAmount),
      rewardAmount: Number(redepositForm.rewardAmount),
      status: redepositForm.status
    })
    ElMessage.success(redepositIsEdit.value ? '日常复充阶梯已更新' : '日常复充阶梯已新增')
    redepositDialogVisible.value = false
    await loadRedepositTiers()
  } finally {
    redepositSubmitting.value = false
  }
}

async function handleDeleteRedeposit(row: ActRedepositTierRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除「${periodMeta(row.periodType).text} 满 ${formatAmount(row.minRechargeAmount, 2)}」复充阶梯吗？`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消'
      }
    )
    await deleteRedepositTier(row.id)
    ElMessage.success('日常复充阶梯已删除')
    await loadRedepositTiers()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

onMounted(() => {
  void Promise.all([loadInvitationTiers(), loadRedepositTiers()])
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="邀请阶梯奖励" name="invitation">
        <div class="table-toolbar">
          <div class="toolbar-left">
            <el-button
              v-perm="'activity:marketing:save'"
              type="primary"
              :icon="Plus"
              @click="openCreateInvitation"
            >
              新增邀请阶梯
            </el-button>
            <el-button :icon="Refresh" @click="loadInvitationTiers">刷新</el-button>
          </div>
        </div>

        <el-table v-loading="invitationLoading" :data="invitationList" border stripe>
          <el-table-column prop="id" label="ID" width="80" align="center" />
          <el-table-column prop="invitedCount" label="有效邀请人数" min-width="140" align="center">
            <template #default="{ row }">满 {{ row.invitedCount }} 人</template>
          </el-table-column>
          <el-table-column label="下级最低充值门槛" min-width="160" align="right">
            <template #default="{ row }">{{ formatAmount(row.minRechargeAmount, 2) }}</template>
          </el-table-column>
          <el-table-column label="阶梯奖励金额" min-width="140" align="right">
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
            <template #default="{ row }">
              {{ formatDateTime(row.updateTime || row.createTime) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'activity:marketing:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openEditInvitation(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'activity:marketing:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteInvitation(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="日常复充阶梯" name="redeposit">
        <div class="table-toolbar">
          <div class="toolbar-left">
            <el-button
              v-perm="'activity:marketing:save'"
              type="primary"
              :icon="Plus"
              @click="openCreateRedeposit"
            >
              新增复充阶梯
            </el-button>
            <el-button :icon="Refresh" @click="loadRedepositTiers">刷新</el-button>
          </div>
        </div>

        <el-table v-loading="redepositLoading" :data="redepositList" border stripe>
          <el-table-column prop="id" label="ID" width="80" align="center" />
          <el-table-column label="周期类型" min-width="180" align="center">
            <template #default="{ row }">
              <el-tag :type="periodMeta(row.periodType).type" size="small">
                {{ periodMeta(row.periodType).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="最低复充门槛" min-width="160" align="right">
            <template #default="{ row }">{{ formatAmount(row.minRechargeAmount, 2) }}</template>
          </el-table-column>
          <el-table-column label="奖励金额" min-width="140" align="right">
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
            <template #default="{ row }">
              {{ formatDateTime(row.updateTime || row.createTime) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'activity:marketing:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openEditRedeposit(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'activity:marketing:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteRedeposit(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 邀请阶梯编辑/新增弹窗 -->
    <el-dialog
      v-model="invitationDialogVisible"
      :title="invitationIsEdit ? '编辑邀请阶梯奖励' : '新增邀请阶梯奖励'"
      width="460px"
      destroy-on-close
    >
      <el-form
        ref="invitationFormRef"
        :model="invitationForm"
        :rules="invitationRules"
        label-width="140px"
      >
        <el-form-item label="有效邀请人数" prop="invitedCount">
          <el-input-number
            v-model="invitationForm.invitedCount"
            :min="1"
            :step="1"
            :precision="0"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="下级最低充值门槛" prop="minRechargeAmount">
          <el-input-number
            v-model="invitationForm.minRechargeAmount"
            :min="0"
            :precision="2"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="阶梯奖励金额" prop="rewardAmount">
          <el-input-number
            v-model="invitationForm.rewardAmount"
            :min="0.01"
            :precision="2"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="invitationForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="invitationDialogVisible = false">取消</el-button>
        <el-button
          v-perm="'activity:marketing:save'"
          type="primary"
          :loading="invitationSubmitting"
          @click="submitInvitation"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <!-- 日常复充阶梯编辑/新增弹窗 -->
    <el-dialog
      v-model="redepositDialogVisible"
      :title="redepositIsEdit ? '编辑日常复充阶梯' : '新增日常复充阶梯'"
      width="460px"
      destroy-on-close
    >
      <el-form
        ref="redepositFormRef"
        :model="redepositForm"
        :rules="redepositRules"
        label-width="130px"
      >
        <el-form-item label="周期类型" prop="periodType">
          <el-select v-model="redepositForm.periodType" style="width: 100%">
            <el-option label="每日复充（DAILY）" value="DAILY" />
            <el-option label="每周复充（WEEKLY）" value="WEEKLY" />
          </el-select>
        </el-form-item>
        <el-form-item label="最低复充门槛" prop="minRechargeAmount">
          <el-input-number
            v-model="redepositForm.minRechargeAmount"
            :min="0.01"
            :precision="2"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="奖励金额" prop="rewardAmount">
          <el-input-number
            v-model="redepositForm.rewardAmount"
            :min="0.01"
            :precision="2"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="redepositForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="redepositDialogVisible = false">取消</el-button>
        <el-button
          v-perm="'activity:marketing:save'"
          type="primary"
          :loading="redepositSubmitting"
          @click="submitRedeposit"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.table-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.amount-positive {
  color: #16a34a;
  font-weight: 600;
}
</style>
