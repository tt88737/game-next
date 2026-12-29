<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { fetchMessages, sendMessage } from '@/api/ops'
import type { SiteMessageRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<SiteMessageRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  account: '',
  title: ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  targetMode: 'USER' as 'ALL' | 'USER',
  account: '',
  title: '',
  content: ''
})

const rules: FormRules = {
  account: [
    {
      validator: (_rule, value: string, callback) => {
        if (form.targetMode === 'USER' && (!value || !value.trim())) {
          callback(new Error('请输入目标会员账号'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  title: [{ required: true, message: '请输入站内信标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入站内信内容', trigger: 'blur' }]
}

async function loadMessages(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchMessages({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      account: query.account.trim() || undefined,
      title: query.title.trim() || undefined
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
  void loadMessages()
}

function handleReset(): void {
  query.account = ''
  query.title = ''
  query.pageNo = 1
  void loadMessages()
}

function openSendDialog(): void {
  form.targetMode = 'USER'
  form.account = ''
  form.title = ''
  form.content = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitSend(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const isAll = form.targetMode === 'ALL'
    await sendMessage({
      targetAll: isAll,
      userId: isAll ? 0 : undefined,
      account: isAll ? undefined : form.account.trim(),
      title: form.title.trim(),
      content: form.content.trim()
    })
    ElMessage.success(isAll ? '全员站内信已发送' : '站内信发送成功')
    dialogVisible.value = false
    await loadMessages()
  } finally {
    submitting.value = false
  }
}

function isBroadcast(row: SiteMessageRecord): boolean {
  return String(row.userId) === '0'
}

onMounted(() => {
  void loadMessages()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.account"
          placeholder="接收会员账号"
          clearable
          style="width: 180px"
          @keyup.enter="handleSearch"
        />
        <el-input
          v-model="query.title"
          placeholder="站内信标题"
          clearable
          style="width: 200px"
          @keyup.enter="handleSearch"
        />
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button type="primary" :icon="Plus" @click="openSendDialog">发送站内信</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无站内信发送记录" />
      </template>

      <el-table-column prop="id" label="ID" width="80" align="center" />
      <el-table-column label="接收对象" width="160">
        <template #default="{ row }">
          <el-tag v-if="isBroadcast(row)" type="warning" size="small">全员群发</el-tag>
          <span v-else>{{ row.memberAccount || row.account || `会员 #${row.userId}` }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="消息标题" min-width="180" />
      <el-table-column prop="content" label="消息内容" min-width="260" show-overflow-tooltip />
      <el-table-column label="阅读状态" width="105" align="center">
        <template #default="{ row }">
          <el-tag v-if="isBroadcast(row)" type="info" size="small">群发通知</el-tag>
          <el-tag v-else :type="row.isRead === 1 ? 'success' : 'danger'" size="small">
            {{ row.isRead === 1 ? '已读' : '未读' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="发送时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadMessages"
        @size-change="loadMessages"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="发送站内信" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="发送范围">
          <el-radio-group v-model="form.targetMode">
            <el-radio value="USER">指定会员账号</el-radio>
            <el-radio value="ALL">全员群发</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.targetMode === 'USER'" label="会员账号" prop="account">
          <el-input v-model="form.account" placeholder="请输入接收会员账号，如 player6460" />
        </el-form-item>
        <el-form-item label="消息标题" prop="title">
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="请输入消息标题" />
        </el-form-item>
        <el-form-item label="消息内容" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="4"
            maxlength="1000"
            show-word-limit
            placeholder="请输入站内信正文内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitSend">确认发送</el-button>
      </template>
    </el-dialog>
  </div>
</template>
