<script setup lang="ts">
import { onActivated, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ChatLineRound, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { fetchWorkOrders, replyWorkOrder } from '@/api/ops'
import type { WorkOrderRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

defineOptions({ name: 'OpsWorkOrders' })

const route = useRoute()
const loading = ref(false)
const tableData = ref<WorkOrderRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  orderNo: '',
  account: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const activeOrder = ref<WorkOrderRecord | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  replyContent: ''
})

const rules: FormRules = {
  replyContent: [{ required: true, message: '请输入客服回复内容', trigger: 'blur' }]
}

async function loadWorkOrders(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchWorkOrders({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      orderNo: query.orderNo.trim() || undefined,
      account: query.account.trim() || undefined,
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
  void loadWorkOrders()
}

function handleReset(): void {
  query.orderNo = ''
  query.account = ''
  query.status = ''
  query.pageNo = 1
  void loadWorkOrders()
}

function openReplyDialog(row: WorkOrderRecord): void {
  activeOrder.value = row
  form.replyContent = row.replyContent || ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitReply(): Promise<void> {
  if (!activeOrder.value || !formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await replyWorkOrder(activeOrder.value.id, {
      replyContent: form.replyContent.trim()
    })
    ElMessage.success('工单回复成功')
    dialogVisible.value = false
    await loadWorkOrders()
  } finally {
    submitting.value = false
  }
}

function applyRouteStatus(): boolean {
  const rawStatus = route.query.status
  if (typeof rawStatus === 'string' && rawStatus.trim() !== '' && !Number.isNaN(Number(rawStatus))) {
    query.status = Number(rawStatus)
    query.pageNo = 1
    return true
  }
  return false
}

watch(
  () => route.query.status,
  (val) => {
    if (typeof val === 'string' && val.trim() !== '' && !Number.isNaN(Number(val))) {
      query.status = Number(val)
      query.pageNo = 1
      void loadWorkOrders()
    }
  }
)

onMounted(() => {
  applyRouteStatus()
  void loadWorkOrders()
})

onActivated(() => {
  if (applyRouteStatus()) {
    void loadWorkOrders()
  }
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.orderNo"
        placeholder="工单编号"
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.account"
        placeholder="提交会员账号"
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.status"
        placeholder="处理状态"
        clearable
        style="width: 140px"
        @change="handleSearch"
      >
        <el-option label="待处理" :value="0" />
        <el-option label="已回复" :value="1" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无自助工单记录" />
      </template>

      <el-table-column prop="orderNo" label="工单号" min-width="175" />
      <el-table-column label="提交会员" min-width="135">
        <template #default="{ row }">{{ row.account || row.memberAccount || `会员 #${row.userId}` }}</template>
      </el-table-column>
      <el-table-column prop="category" label="问题分类" width="120" align="center" />
      <el-table-column prop="content" label="问题描述" min-width="230" show-overflow-tooltip />
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'warning'" size="small">
            {{ row.status === 1 ? '已回复' : '待处理' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="replyContent" label="客服回复" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">{{ row.replyContent || '-' }}</template>
      </el-table-column>
      <el-table-column label="提交时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="120" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 0"
            type="primary"
            link
            :icon="ChatLineRound"
            @click="openReplyDialog(row)"
          >
            回复
          </el-button>
          <el-button v-else type="info" link @click="openReplyDialog(row)">
            查看详情
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadWorkOrders"
        @size-change="loadWorkOrders"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="activeOrder?.status === 0 ? '回复自助工单' : '工单详情'"
      width="560px"
      destroy-on-close
    >
      <div v-if="activeOrder" class="order-detail-box">
        <div class="detail-row">
          <span class="detail-label">工单编号：</span>
          <span>{{ activeOrder.orderNo }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">提交会员：</span>
          <span>{{ activeOrder.account || activeOrder.memberAccount || `会员 #${activeOrder.userId}` }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">问题分类：</span>
          <span>{{ activeOrder.category }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">问题描述：</span>
          <span class="detail-content">{{ activeOrder.content }}</span>
        </div>
        <div v-if="activeOrder.status === 1" class="detail-row">
          <span class="detail-label">处理人 / 时间：</span>
          <span>{{ activeOrder.replyBy || '-' }} / {{ formatDateTime(activeOrder.replyTime) }}</span>
        </div>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="客服回复" prop="replyContent">
          <el-input
            v-model="form.replyContent"
            type="textarea"
            :rows="4"
            :disabled="activeOrder?.status === 1"
            maxlength="1000"
            show-word-limit
            placeholder="请输入详细的客服处理说明"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button
          v-if="activeOrder?.status === 0"
          type="primary"
          :loading="submitting"
          @click="submitReply"
        >
          提交回复
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.order-detail-box {
  background-color: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 12px 14px;
  margin-bottom: 16px;
  font-size: 13px;
  color: #334155;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.detail-row {
  display: flex;
  line-height: 1.5;
}

.detail-label {
  color: #64748b;
  flex-shrink: 0;
  width: 100px;
}

.detail-content {
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
