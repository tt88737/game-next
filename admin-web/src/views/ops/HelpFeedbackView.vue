<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ChatLineRound, Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  deleteHelpArticle,
  fetchFeedbacks,
  fetchHelpArticles,
  replyFeedback,
  saveHelpArticle
} from '@/api/ops'
import type {
  HelpArticleCategory,
  OpsFeedbackRecord,
  OpsFeedbackStatus,
  OpsHelpArticleRecord,
  PageResult
} from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const activeTab = ref<'articles' | 'feedbacks'>('articles')

// Tab 1: 帮助文章
const articleLoading = ref(false)
const articleData = ref<OpsHelpArticleRecord[]>([])
const articleQuery = reactive({
  category: '' as HelpArticleCategory | '',
  title: ''
})

const articleDialogVisible = ref(false)
const articleSubmitting = ref(false)
const isEditArticle = ref(false)
const editingArticleId = ref<string | number | null>(null)
const articleFormRef = ref<FormInstance>()

const articleForm = reactive({
  category: 'GUIDE' as HelpArticleCategory,
  title: '',
  content: '',
  sortOrder: 0,
  status: 1
})

const articleRules: FormRules = {
  category: [{ required: true, message: '请选择文章分类', trigger: 'change' }],
  title: [{ required: true, message: '请输入文章标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入文章内容', trigger: 'blur' }]
}

const categoryOptions: Array<{ label: string; value: HelpArticleCategory }> = [
  { label: '新手指南 (GUIDE)', value: 'GUIDE' },
  { label: '关于我们 (ABOUT)', value: 'ABOUT' },
  { label: '隐私政策 (PRIVACY)', value: 'PRIVACY' }
]

// Tab 2: 意见反馈
const feedbackLoading = ref(false)
const feedbackData = ref<OpsFeedbackRecord[]>([])
const feedbackQuery = reactive({
  username: '',
  status: '' as OpsFeedbackStatus | ''
})

const replyDialogVisible = ref(false)
const replySubmitting = ref(false)
const activeFeedback = ref<OpsFeedbackRecord | null>(null)
const replyFormRef = ref<FormInstance>()
const replyForm = reactive({
  replyContent: ''
})

const replyRules: FormRules = {
  replyContent: [{ required: true, message: '请输入回复内容', trigger: 'blur' }]
}

function unwrapList<T>(res: T[] | PageResult<T>): { list: T[]; total: number } {
  if (Array.isArray(res)) {
    return { list: res, total: res.length }
  }
  const list = extractPageList(res)
  return { list, total: res.total ?? list.length }
}

function getCategoryLabel(cat: string): string {
  if (cat === 'GUIDE') return '新手指南'
  if (cat === 'ABOUT') return '关于我们'
  if (cat === 'PRIVACY') return '隐私政策'
  return cat || '-'
}

async function loadArticles(): Promise<void> {
  articleLoading.value = true
  try {
    const res = await fetchHelpArticles({
      category: articleQuery.category || undefined,
      title: articleQuery.title.trim() || undefined
    })
    articleData.value = unwrapList(res).list
  } finally {
    articleLoading.value = false
  }
}

function handleArticleSearch(): void {
  void loadArticles()
}

function handleArticleReset(): void {
  articleQuery.category = ''
  articleQuery.title = ''
  void loadArticles()
}

function openCreateArticle(): void {
  isEditArticle.value = false
  editingArticleId.value = null
  articleForm.category = 'GUIDE'
  articleForm.title = ''
  articleForm.content = ''
  articleForm.sortOrder = 0
  articleForm.status = 1
  articleDialogVisible.value = true
  articleFormRef.value?.clearValidate()
}

function openEditArticle(row: OpsHelpArticleRecord): void {
  isEditArticle.value = true
  editingArticleId.value = row.id
  articleForm.category = row.category || 'GUIDE'
  articleForm.title = row.title
  articleForm.content = row.content
  articleForm.sortOrder = Number(row.sortOrder ?? 0)
  articleForm.status = row.status ?? 1
  articleDialogVisible.value = true
  articleFormRef.value?.clearValidate()
}

async function submitArticle(): Promise<void> {
  if (!articleFormRef.value) return
  const valid = await articleFormRef.value.validate().catch(() => false)
  if (!valid) return

  articleSubmitting.value = true
  try {
    await saveHelpArticle({
      id: isEditArticle.value && editingArticleId.value !== null ? editingArticleId.value : undefined,
      category: articleForm.category,
      title: articleForm.title.trim(),
      content: articleForm.content.trim(),
      sortOrder: articleForm.sortOrder,
      status: articleForm.status
    })
    ElMessage.success(isEditArticle.value ? '文章更新成功' : '文章发布成功')
    articleDialogVisible.value = false
    await loadArticles()
  } finally {
    articleSubmitting.value = false
  }
}

async function handleDeleteArticle(row: OpsHelpArticleRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除帮助文章「${row.title}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
    await deleteHelpArticle(row.id)
    ElMessage.success('文章已删除')
    await loadArticles()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

async function loadFeedbacks(): Promise<void> {
  feedbackLoading.value = true
  try {
    const res = await fetchFeedbacks({
      username: feedbackQuery.username.trim() || undefined,
      status: feedbackQuery.status === '' ? undefined : feedbackQuery.status
    })
    feedbackData.value = unwrapList(res).list
  } finally {
    feedbackLoading.value = false
  }
}

function handleFeedbackSearch(): void {
  void loadFeedbacks()
}

function handleFeedbackReset(): void {
  feedbackQuery.username = ''
  feedbackQuery.status = ''
  void loadFeedbacks()
}

function openReplyDialog(row: OpsFeedbackRecord): void {
  activeFeedback.value = row
  replyForm.replyContent = row.replyContent || ''
  replyDialogVisible.value = true
  replyFormRef.value?.clearValidate()
}

async function submitReply(): Promise<void> {
  if (!activeFeedback.value || !replyFormRef.value) return
  const valid = await replyFormRef.value.validate().catch(() => false)
  if (!valid) return

  replySubmitting.value = true
  try {
    await replyFeedback(activeFeedback.value.id, {
      replyContent: replyForm.replyContent.trim()
    })
    ElMessage.success('反馈回复成功')
    replyDialogVisible.value = false
    await loadFeedbacks()
  } finally {
    replySubmitting.value = false
  }
}

watch(activeTab, (tab) => {
  if (tab === 'articles' && articleData.value.length === 0) {
    void loadArticles()
  } else if (tab === 'feedbacks' && feedbackData.value.length === 0) {
    void loadFeedbacks()
  }
})

onMounted(() => {
  void loadArticles()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="帮助文章" name="articles">
        <div class="search-bar">
          <el-select
            v-model="articleQuery.category"
            placeholder="文章分类"
            clearable
            style="width: 170px"
          >
            <el-option
              v-for="item in categoryOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-input
            v-model="articleQuery.title"
            placeholder="文章标题"
            clearable
            style="width: 210px"
            @keyup.enter="handleArticleSearch"
          />
          <el-button type="primary" :icon="Search" @click="handleArticleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleArticleReset">重置</el-button>
          <el-button
            v-perm="'ops:help:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateArticle"
          >
            新增文章
          </el-button>
        </div>

        <el-table v-loading="articleLoading" :data="articleData" border stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="分类" width="120" align="center">
            <template #default="{ row }">
              <el-tag size="small" type="info">{{ getCategoryLabel(row.category) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="title" label="文章标题" min-width="200" show-overflow-tooltip />
          <el-table-column prop="content" label="正文摘要" min-width="260" show-overflow-tooltip />
          <el-table-column prop="sortOrder" label="排序" width="90" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 0 ? 'info' : 'success'" size="small">
                {{ row.status === 0 ? '停用' : '启用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.updateTime || row.updatedAt || row.createTime || row.createdAt) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'ops:help:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openEditArticle(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'ops:help:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteArticle(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="意见反馈" name="feedbacks">
        <div class="search-bar">
          <el-input
            v-model="feedbackQuery.username"
            placeholder="会员账号"
            clearable
            style="width: 190px"
            @keyup.enter="handleFeedbackSearch"
          />
          <el-select
            v-model="feedbackQuery.status"
            placeholder="处理状态"
            clearable
            style="width: 140px"
          >
            <el-option label="待回复" value="PENDING" />
            <el-option label="已回复" value="REPLIED" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleFeedbackSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleFeedbackReset">重置</el-button>
        </div>

        <el-table v-loading="feedbackLoading" :data="feedbackData" border stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="会员账号" min-width="130">
            <template #default="{ row }">
              {{ row.username || row.account || '-' }}
            </template>
          </el-table-column>
          <el-table-column prop="content" label="反馈内容" min-width="260" show-overflow-tooltip />
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 'REPLIED' ? 'success' : 'warning'" size="small">
                {{ row.status === 'REPLIED' ? '已回复' : '待回复' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="回复内容" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.replyContent || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="提交时间" width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.createTime || row.createdAt) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'ops:help:save'"
                type="primary"
                link
                :icon="ChatLineRound"
                @click="openReplyDialog(row)"
              >
                {{ row.status === 'REPLIED' ? '修改回复' : '回复' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="articleDialogVisible"
      :title="isEditArticle ? '编辑帮助文章' : '新增帮助文章'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="articleFormRef" :model="articleForm" :rules="articleRules" label-width="90px">
        <el-form-item label="文章分类" prop="category">
          <el-select v-model="articleForm.category" style="width: 100%">
            <el-option
              v-for="item in categoryOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="文章标题" prop="title">
          <el-input v-model="articleForm.title" placeholder="请输入文章标题" />
        </el-form-item>
        <el-form-item label="排序权重" prop="sortOrder">
          <el-input-number v-model="articleForm.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="articleForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="正文内容" prop="content">
          <el-input
            v-model="articleForm.content"
            type="textarea"
            :rows="6"
            placeholder="请输入帮助中心文章正文内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="articleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="articleSubmitting" @click="submitArticle">
          确认保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="replyDialogVisible" title="回复意见反馈" width="500px" destroy-on-close>
      <el-form ref="replyFormRef" :model="replyForm" :rules="replyRules" label-width="90px">
        <el-form-item label="会员账号">
          <el-input
            :model-value="activeFeedback?.username || activeFeedback?.account || '-'"
            disabled
          />
        </el-form-item>
        <el-form-item label="反馈内容">
          <el-input :model-value="activeFeedback?.content || ''" type="textarea" :rows="3" disabled />
        </el-form-item>
        <el-form-item label="回复内容" prop="replyContent">
          <el-input
            v-model="replyForm.replyContent"
            type="textarea"
            :rows="4"
            placeholder="请输入官方回复内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="replyDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="replySubmitting" @click="submitReply">
          确认回复
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
