<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createNotice, fetchNotices, updateNotice, updateNoticeStatus } from '@/api/ops'
import type { NoticeType, SysNoticeRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<SysNoticeRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  title: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const isEdit = ref(false)
const editId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const noticeTypeOptions: Array<{ label: string; value: NoticeType }> = [
  { label: '普通公告', value: 'NORMAL' },
  { label: '首页图片弹窗', value: 'POPUP_IMAGE' },
  { label: '顶部跑马灯', value: 'MARQUEE' }
]

const form = reactive({
  title: '',
  noticeType: 'NORMAL' as NoticeType,
  imageUrl: '',
  content: '',
  sortOrder: 0,
  status: 1
})

const rules: FormRules = {
  title: [{ required: true, message: '请输入公告标题', trigger: 'blur' }],
  noticeType: [{ required: true, message: '请选择公告类型', trigger: 'change' }],
  imageUrl: [
    {
      validator: (_rule, value: string, callback) => {
        if (form.noticeType !== 'POPUP_IMAGE') {
          callback()
          return
        }
        const trimmed = (value || '').trim()
        if (!trimmed) {
          callback(new Error('首页图片弹窗必须填写图片 URL'))
          return
        }
        if (!/^https?:\/\/.+/i.test(trimmed) && !trimmed.startsWith('/')) {
          callback(new Error('请输入合法的图片 URL（http(s):// 或 / 开头）'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ],
  content: [{ required: true, message: '请输入公告内容', trigger: 'blur' }]
}

function noticeTypeLabel(type?: string): string {
  switch (type) {
    case 'POPUP_IMAGE':
      return '首页图片弹窗'
    case 'MARQUEE':
      return '顶部跑马灯'
    default:
      return '普通公告'
  }
}

function noticeTypeTag(type?: string): 'info' | 'warning' | 'success' {
  switch (type) {
    case 'POPUP_IMAGE':
      return 'warning'
    case 'MARQUEE':
      return 'success'
    default:
      return 'info'
  }
}

async function loadNotices(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchNotices({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      title: query.title.trim() || undefined,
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
  void loadNotices()
}

function handleReset(): void {
  query.title = ''
  query.status = ''
  query.pageNo = 1
  void loadNotices()
}

function openCreateDialog(): void {
  isEdit.value = false
  editId.value = null
  form.title = ''
  form.noticeType = 'NORMAL'
  form.imageUrl = ''
  form.content = ''
  form.sortOrder = 0
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: SysNoticeRecord): void {
  isEdit.value = true
  editId.value = row.id
  form.title = row.title || ''
  form.noticeType = (row.noticeType as NoticeType) || 'NORMAL'
  form.imageUrl = row.imageUrl || ''
  form.content = row.content || ''
  form.sortOrder = row.sortOrder ?? 0
  form.status = row.status ?? 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitCreate(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const payload = {
      title: form.title.trim(),
      noticeType: form.noticeType,
      imageUrl: form.noticeType === 'POPUP_IMAGE' ? form.imageUrl.trim() : undefined,
      content: form.content.trim(),
      sortOrder: form.sortOrder,
      status: form.status
    }
    if (isEdit.value && editId.value !== null) {
      await updateNotice(editId.value, payload)
      ElMessage.success('公告更新成功')
    } else {
      await createNotice(payload)
      ElMessage.success('公告创建成功')
    }
    dialogVisible.value = false
    await loadNotices()
  } finally {
    submitting.value = false
  }
}

async function handleToggleStatus(row: SysNoticeRecord): Promise<void> {
  const nextStatus = row.status === 1 ? 0 : 1
  const actionLabel = nextStatus === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(`确认要${actionLabel}公告「${row.title}」吗？`, '状态切换确认', {
      confirmButtonText: `确认${actionLabel}`,
      cancelButtonText: '取消',
      type: nextStatus === 1 ? 'success' : 'warning'
    })
    await updateNoticeStatus(row.id, nextStatus)
    ElMessage.success(`公告已${actionLabel}`)
    await loadNotices()
  } catch {
    // 取消或请求失败
  }
}

onMounted(() => {
  void loadNotices()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.title"
          placeholder="公告标题"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-model="query.status"
          placeholder="公告状态"
          clearable
          style="width: 140px"
          @change="handleSearch"
        >
          <el-option label="已启用" :value="1" />
          <el-option label="已停用" :value="0" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreateDialog">新建公告</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无站点公告" />
      </template>

      <el-table-column prop="id" label="ID" width="80" align="center" />
      <el-table-column label="公告类型" width="130" align="center">
        <template #default="{ row }">
          <el-tag :type="noticeTypeTag(row.noticeType)" size="small">
            {{ noticeTypeLabel(row.noticeType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="公告标题" min-width="180" />
      <el-table-column prop="content" label="公告内容" min-width="240" show-overflow-tooltip />
      <el-table-column prop="sortOrder" label="排序" width="85" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '已启用' : '已停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="center" fixed="right">
        <template #default="{ row }">
          <el-button type="primary" link :icon="Edit" @click="openEditDialog(row)">
            编辑
          </el-button>
          <el-button
            :type="row.status === 1 ? 'warning' : 'success'"
            link
            @click="handleToggleStatus(row)"
          >
            {{ row.status === 1 ? '停用' : '启用' }}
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
        @current-change="loadNotices"
        @size-change="loadNotices"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑站点公告' : '新建站点公告'"
      width="540px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="公告类型" prop="noticeType">
          <el-select v-model="form.noticeType" style="width: 100%">
            <el-option
              v-for="item in noticeTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="公告标题" prop="title">
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="请输入公告标题" />
        </el-form-item>
        <el-form-item v-if="form.noticeType === 'POPUP_IMAGE'" label="弹窗图片URL" prop="imageUrl">
          <el-input
            v-model="form.imageUrl"
            maxlength="500"
            placeholder="请输入首页图片弹窗 URL（https://...）"
          />
        </el-form-item>
        <el-form-item label="公告内容" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="4"
            maxlength="1000"
            show-word-limit
            placeholder="请输入公告正文内容"
          />
        </el-form-item>
        <el-form-item label="排序权重">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="发布状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">立即启用</el-radio>
            <el-radio :value="0">暂存停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">确认发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>
