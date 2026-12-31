<script setup lang="ts">
import type { BatchActionResultVO } from '@/types/api'

defineProps<{
  modelValue: boolean
  title?: string
  result: BatchActionResultVO | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', val: boolean): void
}>()
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="title || '批量操作结果明细'"
    width="560px"
    destroy-on-close
    @update:model-value="emit('update:modelValue', $event)"
  >
    <template v-if="result">
      <div class="mb-4 flex flex-wrap items-center gap-3 rounded-lg border border-slate-200 bg-slate-50 px-4 py-3 dark:border-slate-700 dark:bg-slate-800/70">
        <span class="text-sm text-slate-600 dark:text-slate-300">
          共处理 <strong class="text-slate-900 dark:text-white">{{ result.total }}</strong> 条
        </span>
        <el-tag type="success" size="small" effect="dark">
          成功 {{ result.successCount }} 条
        </el-tag>
        <el-tag :type="result.failCount > 0 ? 'danger' : 'info'" size="small" effect="dark">
          失败 {{ result.failCount }} 条
        </el-tag>
      </div>

      <el-table :data="result.results || []" border stripe max-height="320" size="small">
        <el-table-column prop="id" label="目标 ID" width="120" show-overflow-tooltip />
        <el-table-column label="执行状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.success ? 'success' : 'danger'" size="small">
              {{ row.success ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="结果说明" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.message || (row.success ? '操作成功' : '操作失败') }}
          </template>
        </el-table-column>
      </el-table>
    </template>
    <template #footer>
      <el-button type="primary" @click="emit('update:modelValue', false)">我知道了</el-button>
    </template>
  </el-dialog>
</template>
