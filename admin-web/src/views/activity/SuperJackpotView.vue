<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  deleteSuperJackpotRule,
  fetchSuperJackpotRecords,
  fetchSuperJackpotRules,
  saveSuperJackpotRule
} from '@/api/activity'
import type {
  PageResult,
  SuperJackpotRecord,
  SuperJackpotRuleRecord
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const activeTab = ref<'rules' | 'records'>('rules')

// ==================== Tab 1: 超级大奖触发规则配置 ====================
const rulesLoading = ref(false)
const rulesList = ref<SuperJackpotRuleRecord[]>([])

const ruleDialogVisible = ref(false)
const ruleSubmitting = ref(false)
const ruleIsEdit = ref(false)
const ruleFormRef = ref<FormInstance>()

const ruleForm = reactive({
  id: undefined as string | number | undefined,
  ruleName: '',
  gameCode: 'ALL',
  minBetAmount: 10,
  minMultiplier: 20,
  bonusAmount: 50,
  sortOrder: 0,
  status: 1
})

const ruleFormRules: FormRules = {
  ruleName: [{ required: true, message: '请输入规则名称', trigger: 'blur' }],
  gameCode: [{ required: true, message: '请输入适用游戏编码 (ALL表示全部)', trigger: 'blur' }],
  minBetAmount: [{ required: true, message: '请输入最低投注额', trigger: 'change' }],
  minMultiplier: [{ required: true, message: '请输入最低中奖倍数', trigger: 'change' }],
  bonusAmount: [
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
  ]
}

async function loadRules(): Promise<void> {
  rulesLoading.value = true
  try {
    const res = await fetchSuperJackpotRules()
    rulesList.value = Array.isArray(res)
      ? res
      : extractPageList(res as PageResult<SuperJackpotRuleRecord>)
  } finally {
    rulesLoading.value = false
  }
}

function openCreateRule(): void {
  ruleIsEdit.value = false
  ruleForm.id = undefined
  ruleForm.ruleName = ''
  ruleForm.gameCode = 'ALL'
  ruleForm.minBetAmount = 10
  ruleForm.minMultiplier = 20
  ruleForm.bonusAmount = 50
  ruleForm.sortOrder = 0
  ruleForm.status = 1
  ruleDialogVisible.value = true
  ruleFormRef.value?.clearValidate()
}

function openEditRule(row: SuperJackpotRuleRecord): void {
  ruleIsEdit.value = true
  ruleForm.id = row.id
  ruleForm.ruleName = row.ruleName
  ruleForm.gameCode = row.gameCode || 'ALL'
  ruleForm.minBetAmount = Number(row.minBetAmount ?? 0)
  ruleForm.minMultiplier = Number(row.minMultiplier ?? 0)
  ruleForm.bonusAmount = Number(row.bonusAmount ?? 0)
  ruleForm.sortOrder = Number(row.sortOrder ?? 0)
  ruleForm.status = row.status ?? 1
  ruleDialogVisible.value = true
  ruleFormRef.value?.clearValidate()
}

async function submitRule(): Promise<void> {
  if (!ruleFormRef.value) return
  const valid = await ruleFormRef.value.validate().catch(() => false)
  if (!valid) return

  ruleSubmitting.value = true
  try {
    await saveSuperJackpotRule({
      id: ruleIsEdit.value ? ruleForm.id : undefined,
      ruleName: ruleForm.ruleName.trim(),
      gameCode: ruleForm.gameCode.trim() || 'ALL',
      minBetAmount: Number(ruleForm.minBetAmount),
      minMultiplier: Number(ruleForm.minMultiplier),
      bonusAmount: Number(ruleForm.bonusAmount),
      sortOrder: Number(ruleForm.sortOrder),
      status: ruleForm.status
    })
    ElMessage.success(ruleIsEdit.value ? '超级大奖规则已更新' : '超级大奖规则已新增')
    ruleDialogVisible.value = false
    await loadRules()
  } finally {
    ruleSubmitting.value = false
  }
}

async function handleDeleteRule(row: SuperJackpotRuleRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除规则「${row.ruleName}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
    await deleteSuperJackpotRule(row.id)
    ElMessage.success('超级大奖规则已删除')
    await loadRules()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

// ==================== Tab 2: 中奖与领取记录 ====================
const recordsLoading = ref(false)
const recordsList = ref<SuperJackpotRecord[]>([])
const recordsTotal = ref(0)
const recordsLoadedOnce = ref(false)

const recordQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  userId: '',
  gameCode: '',
  status: ''
})

async function loadRecords(): Promise<void> {
  recordsLoading.value = true
  try {
    const res = await fetchSuperJackpotRecords({
      pageNo: recordQuery.pageNo,
      pageSize: recordQuery.pageSize,
      userId: recordQuery.userId.trim() || undefined,
      gameCode: recordQuery.gameCode.trim() || undefined,
      status: recordQuery.status || undefined
    })
    if (Array.isArray(res)) {
      recordsList.value = res
      recordsTotal.value = res.length
    } else {
      const pageRes = res as PageResult<SuperJackpotRecord>
      recordsList.value = extractPageList(pageRes)
      recordsTotal.value = pageRes.total ?? recordsList.value.length
    }
    recordsLoadedOnce.value = true
  } finally {
    recordsLoading.value = false
  }
}

function handleRecordSearch(): void {
  recordQuery.pageNo = 1
  void loadRecords()
}

function handleRecordReset(): void {
  recordQuery.userId = ''
  recordQuery.gameCode = ''
  recordQuery.status = ''
  recordQuery.pageNo = 1
  void loadRecords()
}

function handleTabChange(name: string | number): void {
  if (name === 'records' && !recordsLoadedOnce.value) {
    void loadRecords()
  }
}

onMounted(() => {
  void loadRules()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <el-tab-pane label="超级大奖触发规则配置" name="rules">
        <div class="search-bar">
          <el-button
            v-perm="'activity:jackpot:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateRule"
          >
            新增触发规则
          </el-button>
          <el-button :icon="Refresh" @click="loadRules">刷新</el-button>
        </div>

        <el-table v-loading="rulesLoading" :data="rulesList" border stripe>
          <el-table-column prop="id" label="ID" width="75" />
          <el-table-column prop="ruleName" label="规则名称" min-width="180" />
          <el-table-column prop="gameCode" label="适用游戏" width="130" align="center">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.gameCode || 'ALL' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="最低投注额" width="130" align="right">
            <template #default="{ row }">{{ formatAmount(row.minBetAmount) }}</template>
          </el-table-column>
          <el-table-column label="最低中奖倍数" width="130" align="center">
            <template #default="{ row }">{{ row.minMultiplier }}x</template>
          </el-table-column>
          <el-table-column label="奖励金额" width="130" align="right">
            <template #default="{ row }">
              <span class="font-semibold text-amber-600">{{ formatAmount(row.bonusAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="140" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'activity:jackpot:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openEditRule(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'activity:jackpot:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteRule(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="中奖与领取记录" name="records">
        <div class="search-bar">
          <el-input
            v-model="recordQuery.userId"
            placeholder="会员 ID"
            clearable
            style="width: 140px"
            @keyup.enter="handleRecordSearch"
          />
          <el-input
            v-model="recordQuery.gameCode"
            placeholder="游戏编码"
            clearable
            style="width: 160px"
            @keyup.enter="handleRecordSearch"
          />
          <el-select
            v-model="recordQuery.status"
            placeholder="领取状态"
            clearable
            style="width: 160px"
            @change="handleRecordSearch"
          >
            <el-option label="待领取 (CLAIMABLE)" value="CLAIMABLE" />
            <el-option label="已领取 (CLAIMED)" value="CLAIMED" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleRecordSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleRecordReset">重置</el-button>
        </div>

        <el-table v-loading="recordsLoading" :data="recordsList" border stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="会员账号 / ID" min-width="140">
            <template #default="{ row }">
              <span>{{ row.username || '-' }}</span>
              <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
            </template>
          </el-table-column>
          <el-table-column prop="gameCode" label="游戏编码" min-width="140" />
          <el-table-column label="投注金额" width="120" align="right">
            <template #default="{ row }">{{ formatAmount(row.betAmount) }}</template>
          </el-table-column>
          <el-table-column label="中奖倍数" width="110" align="center">
            <template #default="{ row }">
              <el-tag type="warning" size="small">{{ row.winMultiplier }}x</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="大奖金额" width="120" align="right">
            <template #default="{ row }">
              <span class="font-semibold text-emerald-600">{{ formatAmount(row.bonusAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="110" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 'CLAIMED' ? 'success' : 'warning'" size="small">
                {{ row.status === 'CLAIMED' ? '已领取' : '待领取' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="中奖时间" width="170">
            <template #default="{ row }">
              {{ formatDateTime(row.createdAt || row.createTime) }}
            </template>
          </el-table-column>
          <el-table-column label="领取时间" width="170">
            <template #default="{ row }">
              {{ formatDateTime(row.claimedAt || row.claimTime) }}
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="recordQuery.pageNo"
            v-model:page-size="recordQuery.pageSize"
            :total="recordsTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadRecords"
            @size-change="handleRecordSearch"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="ruleDialogVisible"
      :title="ruleIsEdit ? '编辑超级大奖规则' : '新增超级大奖规则'"
      width="520px"
      destroy-on-close
    >
      <el-form ref="ruleFormRef" :model="ruleForm" :rules="ruleFormRules" label-width="115px">
        <el-form-item label="规则名称" prop="ruleName">
          <el-input v-model="ruleForm.ruleName" placeholder="如 高倍入门大奖 (20x+)" />
        </el-form-item>
        <el-form-item label="适用游戏编码" prop="gameCode">
          <el-input v-model="ruleForm.gameCode" placeholder="输入游戏编码，ALL 表示全部游戏" />
        </el-form-item>
        <el-form-item label="最低投注额" prop="minBetAmount">
          <el-input-number v-model="ruleForm.minBetAmount" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="最低中奖倍数" prop="minMultiplier">
          <el-input-number v-model="ruleForm.minMultiplier" :min="1" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="奖励金额" prop="bonusAmount">
          <el-input-number v-model="ruleForm.bonusAmount" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="ruleForm.sortOrder" :min="0" style="width: 180px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="ruleForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="ruleSubmitting" @click="submitRule">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
