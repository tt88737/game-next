<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Refresh } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { fetchRebateConfigs, formatRatePercent, updateRebateConfig } from '@/api/growth'
import type { MemberRebateConfigRecord, PageResult } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<MemberRebateConfigRecord[]>([])

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const currentRow = ref<MemberRebateConfigRecord | null>(null)

const form = reactive({
  levelName: '',
  rebateRate: 0,
  status: 1
})

const rules: FormRules = {
  levelName: [{ required: true, message: '请输入层级名称', trigger: 'blur' }],
  rebateRate: [
    { required: true, message: '请输入返佣比例', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        const num = Number(value)
        if (Number.isNaN(num) || num < 0 || num > 0.1) {
          callback(new Error('返佣比例需在 0 ~ 0.1 之间（即 0% ~ 10%）'))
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
  res: MemberRebateConfigRecord[] | PageResult<MemberRebateConfigRecord>
): MemberRebateConfigRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

async function loadRebateConfigs(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchRebateConfigs()
    tableData.value = extractList(res).sort((a, b) => a.levelNo - b.levelNo)
  } finally {
    loading.value = false
  }
}

function openEditDialog(row: MemberRebateConfigRecord): void {
  currentRow.value = row
  form.levelName = row.levelName || ''
  form.rebateRate = Number(row.rebateRate ?? 0)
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
    await updateRebateConfig(currentRow.value.id, {
      levelName: form.levelName.trim(),
      rebateRate: Number(form.rebateRate),
      status: form.status
    })
    ElMessage.success(`${currentRow.value.levelNo} 级代理返佣比例已保存`)
    dialogVisible.value = false
    await loadRebateConfigs()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadRebateConfigs()
})
</script>

<template>
  <div class="page-card">
    <div class="section-header">
      <div>
        <h3 class="section-title">1 ~ 6 级代理返佣比例配置</h3>
        <span class="section-subtitle">
          返佣比例以小数存储（如 0.0060 表示 0.60%）；停用层级在结算时不发放返佣
        </span>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="loadRebateConfigs">
        刷新配置
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="levelNo" label="代理层级" width="110" align="center">
        <template #default="{ row }">
          <el-tag type="warning" effect="dark" size="small">{{ row.levelNo }} 级</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="levelName" label="层级名称" min-width="150" />
      <el-table-column label="返佣比例（小数）" width="160" align="right">
        <template #default="{ row }">{{ Number(row.rebateRate ?? 0).toFixed(4) }}</template>
      </el-table-column>
      <el-table-column label="返佣比例（百分比）" width="160" align="right">
        <template #default="{ row }">
          <span class="rate-highlight">{{ formatRatePercent(row.rebateRate) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="100" fixed="right" align="center">
        <template #default="{ row }">
          <el-button
            v-perm="'growth:rebate:save'"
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

    <el-dialog v-model="dialogVisible" title="编辑代理返佣比例" width="460px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="代理层级">
          <el-input :model-value="currentRow ? `${currentRow.levelNo} 级` : ''" disabled />
        </el-form-item>
        <el-form-item label="层级名称" prop="levelName">
          <el-input v-model="form.levelName" placeholder="如 一级直属返佣" clearable />
        </el-form-item>
        <el-form-item label="返佣比例" prop="rebateRate">
          <el-input-number
            v-model="form.rebateRate"
            :min="0"
            :max="0.1"
            :precision="4"
            :step="0.0005"
            style="width: 100%"
          />
          <div class="field-hint">
            支持 0 ~ 0.1 小数，当前百分比换算：<strong>{{ formatRatePercent(form.rebateRate) }}</strong>
          </div>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">
          保存修改
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.section-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 16px;
}

.section-title {
  margin: 0 0 4px;
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
}

.section-subtitle {
  font-size: 13px;
  color: #6b7280;
}

.rate-highlight {
  color: #059669;
  font-weight: 600;
}

.field-hint {
  margin-top: 4px;
  font-size: 12px;
  color: #6b7280;
  line-height: 1.4;
}
</style>
