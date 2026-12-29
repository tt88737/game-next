<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { fetchVipConfigs, fetchVipLogs, formatRatePercent, updateVipConfig } from '@/api/growth'
import type { VipConfigRecord, VipLogRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const configLoading = ref(false)
const vipConfigs = ref<VipConfigRecord[]>([])

const vipDialogVisible = ref(false)
const vipSubmitting = ref(false)
const vipFormRef = ref<FormInstance>()
const vipForm = reactive({
  levelId: 0,
  levelName: '',
  requiredExp: 0,
  upgradeBonus: 0,
  weeklyBonus: 0,
  monthlyBonus: 0
})

const vipRules: FormRules = {
  requiredExp: [{ required: true, message: '请输入升级所需经验', trigger: 'change' }],
  upgradeBonus: [{ required: true, message: '请输入升级礼金', trigger: 'change' }],
  weeklyBonus: [{ required: true, message: '请输入周俸禄', trigger: 'change' }],
  monthlyBonus: [{ required: true, message: '请输入月俸禄', trigger: 'change' }]
}

function openEditVipDialog(row: VipConfigRecord): void {
  vipForm.levelId = row.levelId
  vipForm.levelName = row.levelName || `VIP ${row.levelId}`
  vipForm.requiredExp = Number(row.requiredExp ?? 0)
  vipForm.upgradeBonus = Number(row.upgradeBonus ?? 0)
  vipForm.weeklyBonus = Number(row.weeklyBonus ?? 0)
  vipForm.monthlyBonus = Number(row.monthlyBonus ?? 0)
  vipDialogVisible.value = true
  vipFormRef.value?.clearValidate()
}

async function handleVipSubmit(): Promise<void> {
  if (!vipFormRef.value) return
  const valid = await vipFormRef.value.validate().catch(() => false)
  if (!valid) return

  vipSubmitting.value = true
  try {
    await updateVipConfig(vipForm.levelId, {
      requiredExp: Number(vipForm.requiredExp) || 0,
      upgradeBonus: Number(vipForm.upgradeBonus).toFixed(2),
      weeklyBonus: Number(vipForm.weeklyBonus).toFixed(2),
      monthlyBonus: Number(vipForm.monthlyBonus).toFixed(2)
    })
    ElMessage.success(`VIP ${vipForm.levelId} 等级配置已更新`)
    vipDialogVisible.value = false
    await loadVipConfigs()
  } finally {
    vipSubmitting.value = false
  }
}

const logLoading = ref(false)
const logTableData = ref<VipLogRecord[]>([])
const logTotal = ref(0)

const logQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  memberAccount: '',
  sourceType: ''
})

const SOURCE_TYPE_OPTIONS = [
  { label: '下注累计（BET）', value: 'BET' },
  { label: '充值累计（RECHARGE）', value: 'RECHARGE' }
]

function formatSourceType(sourceType?: string): string {
  if (sourceType === 'BET') return '下注累计'
  if (sourceType === 'RECHARGE') return '充值累计'
  return sourceType || '-'
}

async function loadVipConfigs(): Promise<void> {
  configLoading.value = true
  try {
    const res = await fetchVipConfigs()
    vipConfigs.value = Array.isArray(res) ? res : extractPageList(res)
  } finally {
    configLoading.value = false
  }
}

async function loadVipLogs(): Promise<void> {
  logLoading.value = true
  try {
    const res = await fetchVipLogs({
      pageNo: logQuery.pageNo,
      pageSize: logQuery.pageSize,
      memberAccount: logQuery.memberAccount.trim() || undefined,
      sourceType: logQuery.sourceType || undefined
    })
    logTableData.value = extractPageList(res)
    logTotal.value = res.total ?? 0
  } finally {
    logLoading.value = false
  }
}

function handleSearchLogs(): void {
  logQuery.pageNo = 1
  void loadVipLogs()
}

function handleResetLogs(): void {
  logQuery.memberAccount = ''
  logQuery.sourceType = ''
  logQuery.pageNo = 1
  void loadVipLogs()
}

onMounted(() => {
  void loadVipConfigs()
  void loadVipLogs()
})
</script>

<template>
  <div class="vip-growth-page">
    <div class="page-card">
      <div class="section-header">
        <div>
          <h3 class="section-title">VIP 0 ~ 10 等级配置表</h3>
          <span class="section-subtitle">
            经验规则：有效投注 1 元 = 1 经验，充值审批通过 1 元 = 10 经验（只升不降）
          </span>
        </div>
        <el-button :icon="Refresh" :loading="configLoading" @click="loadVipConfigs">
          刷新配置
        </el-button>
      </div>

      <el-table v-loading="configLoading" :data="vipConfigs" border stripe size="small">
        <el-table-column label="VIP 等级" width="110" align="center">
          <template #default="{ row }">
            <el-tag type="warning" effect="dark" size="small">VIP {{ row.levelId }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="等级名称" min-width="120">
          <template #default="{ row }">{{ row.levelName || `VIP ${row.levelId}` }}</template>
        </el-table-column>
        <el-table-column label="升级所需经验" width="140" align="right">
          <template #default="{ row }">{{ row.requiredExp }}</template>
        </el-table-column>
        <el-table-column label="升级礼金" width="130" align="right">
          <template #default="{ row }">
            <span class="amount-positive">{{ formatAmount(row.upgradeBonus, 2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="周俸禄" width="130" align="right">
          <template #default="{ row }">
            <span class="amount-positive">{{ formatAmount(row.weeklyBonus, 2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="月俸禄" width="130" align="right">
          <template #default="{ row }">
            <span class="amount-positive">{{ formatAmount(row.monthlyBonus, 2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="洗码比例" width="120" align="right">
          <template #default="{ row }">{{ formatRatePercent(row.washRate) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-perm="'growth:vip:save'"
              type="primary"
              link
              :icon="Edit"
              @click="openEditVipDialog(row)"
            >
              编辑
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog
      v-model="vipDialogVisible"
      :title="`编辑 VIP ${vipForm.levelId} 等级配置`"
      width="440px"
      destroy-on-close
    >
      <el-form ref="vipFormRef" :model="vipForm" :rules="vipRules" label-width="110px">
        <el-form-item label="VIP 等级">
          <el-input :model-value="`VIP ${vipForm.levelId} (${vipForm.levelName})`" disabled />
        </el-form-item>
        <el-form-item label="升级所需经验" prop="requiredExp">
          <el-input-number
            v-model="vipForm.requiredExp"
            :min="0"
            :precision="0"
            :step="100"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="升级礼金" prop="upgradeBonus">
          <el-input-number
            v-model="vipForm.upgradeBonus"
            :min="0"
            :precision="2"
            :step="10"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="周俸禄" prop="weeklyBonus">
          <el-input-number
            v-model="vipForm.weeklyBonus"
            :min="0"
            :precision="2"
            :step="10"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="月俸禄" prop="monthlyBonus">
          <el-input-number
            v-model="vipForm.monthlyBonus"
            :min="0"
            :precision="2"
            :step="10"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="vipDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="vipSubmitting" @click="handleVipSubmit">
          保存修改
        </el-button>
      </template>
    </el-dialog>

    <div class="page-card">
      <div class="section-header">
        <h3 class="section-title">会员 VIP 升级日志</h3>
      </div>

      <div class="search-bar">
        <el-input
          v-model="logQuery.memberAccount"
          placeholder="会员账号"
          clearable
          style="width: 190px"
          @keyup.enter="handleSearchLogs"
        />
        <el-select
          v-model="logQuery.sourceType"
          placeholder="经验来源"
          clearable
          style="width: 180px"
          @change="handleSearchLogs"
        >
          <el-option
            v-for="item in SOURCE_TYPE_OPTIONS"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearchLogs">查询</el-button>
        <el-button :icon="Refresh" @click="handleResetLogs">重置</el-button>
      </div>

      <el-table v-loading="logLoading" :data="logTableData" border stripe>
        <el-table-column prop="id" label="日志ID" width="90" />
        <el-table-column label="会员账号" min-width="140">
          <template #default="{ row }">{{ row.memberAccount || row.userId || '-' }}</template>
        </el-table-column>
        <el-table-column label="等级变更" width="180" align="center">
          <template #default="{ row }">
            <el-tag size="small" type="info">VIP {{ row.levelBefore }}</el-tag>
            <span class="arrow-sep">→</span>
            <el-tag size="small" type="success">VIP {{ row.levelAfter }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="新增经验" width="120" align="right">
          <template #default="{ row }">
            <span class="amount-positive">+{{ row.expDelta }}</span>
          </template>
        </el-table-column>
        <el-table-column label="变更后经验" width="130" align="right">
          <template #default="{ row }">{{ row.expAfter }}</template>
        </el-table-column>
        <el-table-column label="经验来源" width="120" align="center">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ formatSourceType(row.sourceType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="来源单号" min-width="175">
          <template #default="{ row }">{{ row.sourceOrderNo || '-' }}</template>
        </el-table-column>
        <el-table-column label="升级时间" width="175">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          v-model:current-page="logQuery.pageNo"
          v-model:page-size="logQuery.pageSize"
          :total="logTotal"
          :page-sizes="[15, 30, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadVipLogs"
          @size-change="loadVipLogs"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.vip-growth-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.section-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: #0f172a;
}

.section-subtitle {
  display: inline-block;
  margin-top: 4px;
  font-size: 12px;
  color: #64748b;
}

.arrow-sep {
  margin: 0 6px;
  color: #64748b;
}
</style>
