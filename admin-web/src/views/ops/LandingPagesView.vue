<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  CopyDocument,
  Delete,
  Edit,
  Link as LinkIcon,
  Plus,
  Refresh,
  Search
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  deleteOpsLandingPage,
  deleteOpsSitePartner,
  fetchOpsLandingPages,
  fetchOpsSitePartners,
  saveOpsLandingPage,
  saveOpsSitePartner
} from '@/api/ops'
import ImageUploadButton from '@/components/ImageUploadButton.vue'
import type {
  LandingReviewItem,
  OpsLandingPageRecord,
  OpsSitePartnerRecord,
  PageResult
} from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

import { useSiteBrandStore } from '@/stores/siteBrand'
import { useAuthStore } from '@/stores/auth'
import { getSiteConfig } from '@/api/siteConfig'

type TabKey = 'landing-pages' | 'partners'

const authStore = useAuthStore()
const siteBrandStore = useSiteBrandStore()
const lpBaseUrl = computed(() => {
  const configured = (siteBrandStore.h5BaseUrl || '').trim().replace(/\/+$/, '')
  return configured ? `${configured}/lp` : 'http://localhost:5175/lp'
})
const activeTab = ref<TabKey>('landing-pages')

function unwrapList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

async function copyText(text: string, label = '推广链接'): Promise<void> {
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success(`${label}已复制：${text}`)
  } catch {
    const input = document.createElement('textarea')
    input.value = text
    document.body.appendChild(input)
    input.select()
    document.execCommand('copy')
    document.body.removeChild(input)
    ElMessage.success(`${label}已复制：${text}`)
  }
}

const TEMPLATE_OPTIONS = [
  {
    value: 'APP_STORE_IMITATION',
    label: '仿应用商店',
    desc: '高还原 Google Play / App Store 下载详情页，含评分与评论墙'
  },
  {
    value: 'BONUS_CLAIM',
    label: '首充领彩金',
    desc: '强促销利益点首屏，突出首充 100% 返现与限时领取按钮'
  },
  {
    value: 'VIP_PROMO',
    label: '尊享黑金',
    desc: '黑金奢华视觉品牌页，主打高 VIP 洗码与专属通道权益'
  }
] as const

function templateLabel(type: string): string {
  return TEMPLATE_OPTIONS.find((t) => t.value === type)?.label || type
}

function templateTagType(type: string): 'primary' | 'warning' | 'success' | 'info' {
  if (type === 'APP_STORE_IMITATION') return 'success'
  if (type === 'BONUS_CLAIM') return 'warning'
  if (type === 'VIP_PROMO') return 'primary'
  return 'info'
}

function formatCtr(row: OpsLandingPageRecord): string {
  if (row.ctr !== undefined && row.ctr !== null && row.ctr !== '') {
    const str = String(row.ctr).trim()
    return str.endsWith('%') ? str : `${Number(str).toFixed(2)}%`
  }
  const pv = Number(row.pvCount ?? 0)
  const clicks = Number(row.clickCount ?? 0)
  if (pv <= 0) return '0.00%'
  return `${((clicks / pv) * 100).toFixed(2)}%`
}

function buildLandingUrl(pageCode: string): string {
  return `${lpBaseUrl.value}/${encodeURIComponent(pageCode)}`
}

// ==================== Tab 1: 落地页模板管理 ====================
const lpLoading = ref(false)
const lpRows = ref<OpsLandingPageRecord[]>([])
const lpQuery = reactive({
  pageCode: '',
  templateType: '',
  status: '' as number | ''
})

const lpDialogVisible = ref(false)
const lpSubmitting = ref(false)
const lpIsEdit = ref(false)
const lpFormRef = ref<FormInstance>()

const lpForm = reactive({
  id: null as string | number | null,
  pageCode: '',
  pageName: '',
  templateType: 'APP_STORE_IMITATION',
  channelCode: 'default',
  title: '',
  subtitle: '',
  appIconUrl: '',
  ratingScore: 4.9,
  downloadText: '500K+ 下载',
  developerName: 'Game Next Studio',
  ctaText: '免费安装 · 立即开玩',
  targetUrl: '/login?tab=register',
  status: 1
})

const lpScreenshots = ref<string[]>([])
const lpReviews = ref<LandingReviewItem[]>([])

const lpRules: FormRules = {
  pageCode: [
    { required: true, message: '请输入落地页编码', trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_-]{2,64}$/,
      message: '仅支持 2-64 位字母、数字、下划线或中划线',
      trigger: 'blur'
    }
  ],
  pageName: [{ required: true, message: '请输入落地页名称', trigger: 'blur' }],
  templateType: [{ required: true, message: '请选择落地页模板', trigger: 'change' }],
  channelCode: [{ required: true, message: '请输入绑定渠道码', trigger: 'blur' }],
  title: [{ required: true, message: '请输入主标题/应用名', trigger: 'blur' }]
}

const totalPv = computed(() => lpRows.value.reduce((s, r) => s + Number(r.pvCount ?? 0), 0))
const totalClicks = computed(() => lpRows.value.reduce((s, r) => s + Number(r.clickCount ?? 0), 0))

function safeParseScreenshots(json?: string): string[] {
  if (!json) return []
  try {
    const arr = JSON.parse(json)
    return Array.isArray(arr) ? arr.map((item) => String(item || '')).filter(Boolean) : []
  } catch {
    return []
  }
}

function safeParseReviews(json?: string): LandingReviewItem[] {
  if (!json) return []
  try {
    const arr = JSON.parse(json)
    if (!Array.isArray(arr)) return []
    return arr.map((item) => ({
      user: String((item as Partial<LandingReviewItem>)?.user ?? ''),
      score: Number((item as Partial<LandingReviewItem>)?.score ?? 5),
      content: String((item as Partial<LandingReviewItem>)?.content ?? ''),
      time: String((item as Partial<LandingReviewItem>)?.time ?? '')
    }))
  } catch {
    return []
  }
}

function addScreenshot(): void {
  lpScreenshots.value.push('')
}

function removeScreenshot(idx: number): void {
  lpScreenshots.value.splice(idx, 1)
}

function addReview(): void {
  const today = new Date().toISOString().slice(0, 10)
  lpReviews.value.push({
    user: '玩家*',
    score: 5,
    content: '',
    time: today
  })
}

function removeReview(idx: number): void {
  lpReviews.value.splice(idx, 1)
}

async function loadLandingPages(): Promise<void> {
  lpLoading.value = true
  try {
    lpRows.value = unwrapList(
      await fetchOpsLandingPages({
        pageCode: lpQuery.pageCode.trim() || undefined,
        templateType: lpQuery.templateType || undefined,
        status: lpQuery.status === '' ? undefined : lpQuery.status
      })
    )
  } finally {
    lpLoading.value = false
  }
}

function resetLpQuery(): void {
  lpQuery.pageCode = ''
  lpQuery.templateType = ''
  lpQuery.status = ''
  void loadLandingPages()
}

function openCreateLp(): void {
  lpIsEdit.value = false
  lpForm.id = null
  lpForm.pageCode = ''
  lpForm.pageName = ''
  lpForm.templateType = 'APP_STORE_IMITATION'
  lpForm.channelCode = 'default'
  lpForm.title = 'Game Next · 黑金娱乐城'
  lpForm.subtitle = '安全合规 · 极速出款 · 20+热门场馆'
  lpForm.appIconUrl = '/assets/banners/welcome.svg'
  lpForm.ratingScore = 4.9
  lpForm.downloadText = '500K+ 下载'
  lpForm.developerName = 'Game Next Entertainment'
  lpForm.ctaText = '免费安装 · 立即注册领礼金'
  lpForm.targetUrl = '/login?tab=register&channel=default'
  lpForm.status = 1
  lpScreenshots.value = ['/assets/games/aviator.svg']
  lpReviews.value = [
    {
      user: '陈*明',
      score: 5,
      content: '开奖透明流畅，提现几分钟到账。',
      time: new Date().toISOString().slice(0, 10)
    }
  ]
  lpDialogVisible.value = true
  lpFormRef.value?.clearValidate()
}

function openEditLp(row: OpsLandingPageRecord): void {
  lpIsEdit.value = true
  lpForm.id = row.id
  lpForm.pageCode = row.pageCode
  lpForm.pageName = row.pageName
  lpForm.templateType = row.templateType || 'APP_STORE_IMITATION'
  lpForm.channelCode = row.channelCode || 'default'
  lpForm.title = row.title
  lpForm.subtitle = row.subtitle || ''
  lpForm.appIconUrl = row.appIconUrl || ''
  lpForm.ratingScore = Number(row.ratingScore ?? 4.9)
  lpForm.downloadText = row.downloadText || ''
  lpForm.developerName = row.developerName || ''
  lpForm.ctaText = row.ctaText || ''
  lpForm.targetUrl = row.targetUrl || '/login?tab=register'
  lpForm.status = Number(row.status ?? 1)
  lpScreenshots.value = safeParseScreenshots(row.screenshotsJson)
  lpReviews.value = safeParseReviews(row.reviewsJson)
  lpDialogVisible.value = true
  lpFormRef.value?.clearValidate()
}

async function submitLpForm(): Promise<void> {
  if (!lpFormRef.value) return
  const valid = await lpFormRef.value.validate().catch(() => false)
  if (!valid) return

  const cleanScreenshots = lpScreenshots.value.map((s) => s.trim()).filter(Boolean)
  const cleanReviews = lpReviews.value
    .filter((r) => r.user.trim() || r.content.trim())
    .map((r) => ({
      user: r.user.trim() || '匿名玩家',
      score: Math.min(5, Math.max(1, Number(r.score || 5))),
      content: r.content.trim(),
      time: r.time.trim() || new Date().toISOString().slice(0, 10)
    }))

  lpSubmitting.value = true
  try {
    await saveOpsLandingPage({
      id: lpIsEdit.value && lpForm.id !== null ? lpForm.id : undefined,
      pageCode: lpForm.pageCode.trim(),
      pageName: lpForm.pageName.trim(),
      templateType: lpForm.templateType,
      channelCode: lpForm.channelCode.trim(),
      title: lpForm.title.trim(),
      subtitle: lpForm.subtitle.trim(),
      appIconUrl: lpForm.appIconUrl.trim(),
      ratingScore: Number(lpForm.ratingScore || 4.9),
      downloadText: lpForm.downloadText.trim(),
      developerName: lpForm.developerName.trim(),
      screenshotsJson: JSON.stringify(cleanScreenshots),
      reviewsJson: JSON.stringify(cleanReviews),
      ctaText: lpForm.ctaText.trim(),
      targetUrl: lpForm.targetUrl.trim(),
      status: lpForm.status
    })
    ElMessage.success(lpIsEdit.value ? '落地页配置已更新' : '落地页已创建')
    lpDialogVisible.value = false
    await loadLandingPages()
  } finally {
    lpSubmitting.value = false
  }
}

async function handleDeleteLp(row: OpsLandingPageRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除落地页「${row.pageName} (${row.pageCode})」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deleteOpsLandingPage(row.id)
    ElMessage.success('落地页已删除')
    await loadLandingPages()
  } catch (err) {
    if (err !== 'cancel') return
  }
}

// ==================== Tab 2: 首页合作伙伴徽标 ====================
const partnerLoading = ref(false)
const partnerLoaded = ref(false)
const partnerRows = ref<OpsSitePartnerRecord[]>([])
const partnerQuery = reactive({
  name: '',
  status: '' as number | ''
})

const partnerDialogVisible = ref(false)
const partnerSubmitting = ref(false)
const partnerIsEdit = ref(false)
const partnerFormRef = ref<FormInstance>()

const partnerForm = reactive({
  id: null as string | number | null,
  name: '',
  logoUrl: '',
  linkUrl: '',
  sortOrder: 1,
  status: 1
})

const partnerRules: FormRules = {
  name: [{ required: true, message: '请输入合作伙伴名称', trigger: 'blur' }]
}

async function loadPartners(): Promise<void> {
  partnerLoading.value = true
  try {
    partnerRows.value = unwrapList(
      await fetchOpsSitePartners({
        name: partnerQuery.name.trim() || undefined,
        status: partnerQuery.status === '' ? undefined : partnerQuery.status
      })
    )
    partnerLoaded.value = true
  } finally {
    partnerLoading.value = false
  }
}

function resetPartnerQuery(): void {
  partnerQuery.name = ''
  partnerQuery.status = ''
  void loadPartners()
}

function openCreatePartner(): void {
  partnerIsEdit.value = false
  partnerForm.id = null
  partnerForm.name = ''
  partnerForm.logoUrl = ''
  partnerForm.linkUrl = ''
  partnerForm.sortOrder = partnerRows.value.length + 1
  partnerForm.status = 1
  partnerDialogVisible.value = true
  partnerFormRef.value?.clearValidate()
}

function openEditPartner(row: OpsSitePartnerRecord): void {
  partnerIsEdit.value = true
  partnerForm.id = row.id
  partnerForm.name = row.name
  partnerForm.logoUrl = row.logoUrl || ''
  partnerForm.linkUrl = row.linkUrl || ''
  partnerForm.sortOrder = Number(row.sortOrder ?? 0)
  partnerForm.status = Number(row.status ?? 1)
  partnerDialogVisible.value = true
  partnerFormRef.value?.clearValidate()
}

async function submitPartnerForm(): Promise<void> {
  if (!partnerFormRef.value) return
  const valid = await partnerFormRef.value.validate().catch(() => false)
  if (!valid) return
  partnerSubmitting.value = true
  try {
    await saveOpsSitePartner({
      id: partnerIsEdit.value && partnerForm.id !== null ? partnerForm.id : undefined,
      name: partnerForm.name.trim(),
      logoUrl: partnerForm.logoUrl.trim(),
      linkUrl: partnerForm.linkUrl.trim(),
      sortOrder: Number(partnerForm.sortOrder ?? 0),
      status: partnerForm.status
    })
    ElMessage.success(partnerIsEdit.value ? '合作伙伴徽标已更新' : '合作伙伴徽标已新增')
    partnerDialogVisible.value = false
    await loadPartners()
  } finally {
    partnerSubmitting.value = false
  }
}

async function handleDeletePartner(row: OpsSitePartnerRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除合作伙伴「${row.name}」吗？`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deleteOpsSitePartner(row.id)
    ElMessage.success('合作伙伴徽标已删除')
    await loadPartners()
  } catch (err) {
    if (err !== 'cancel') return
  }
}

watch(activeTab, (tab) => {
  if (tab === 'partners' && !partnerLoaded.value) void loadPartners()
})

onMounted(() => {
  if (authStore.hasPermission('system:site-config:view') && !siteBrandStore.h5BaseUrl) {
    void getSiteConfig()
      .then((cfg) => siteBrandStore.applyFromBundle(cfg))
      .catch(() => {})
  }
  void loadLandingPages()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <!-- Tab 1: 落地页模板管理 -->
      <el-tab-pane label="落地页模板管理" name="landing-pages">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-input
              v-model="lpQuery.pageCode"
              placeholder="落地页编码 / pageCode"
              clearable
              style="width: 200px"
              @keyup.enter="loadLandingPages"
            />
            <el-select
              v-model="lpQuery.templateType"
              placeholder="全部模板"
              clearable
              style="width: 150px"
              @change="loadLandingPages"
            >
              <el-option
                v-for="tpl in TEMPLATE_OPTIONS"
                :key="tpl.value"
                :label="tpl.label"
                :value="tpl.value"
              />
            </el-select>
            <el-select
              v-model="lpQuery.status"
              placeholder="状态"
              clearable
              style="width: 110px"
              @change="loadLandingPages"
            >
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
            <el-button type="primary" :icon="Search" :loading="lpLoading" @click="loadLandingPages">
              查询
            </el-button>
            <el-button :icon="Refresh" @click="resetLpQuery">重置</el-button>
          </div>
          <div class="flex items-center gap-3">
            <el-tag type="info" effect="plain">
              总 PV：{{ totalPv }} ｜ 总点击：{{ totalClicks }}
            </el-tag>
            <el-button
              v-perm="'ops:landing:save'"
              type="primary"
              :icon="Plus"
              @click="openCreateLp"
            >
              新建落地页
            </el-button>
          </div>
        </div>

        <el-table v-loading="lpLoading" :data="lpRows" border stripe>
          <template #empty><el-empty description="暂无投放落地页配置" /></template>
          <el-table-column prop="id" label="ID" width="65" />
          <el-table-column label="落地页信息" min-width="200">
            <template #default="{ row }">
              <div class="font-semibold">{{ row.pageName }}</div>
              <div class="mt-0.5 flex items-center gap-1.5 text-xs text-slate-500">
                <el-tag size="small" type="info" effect="plain">{{ row.pageCode }}</el-tag>
                <span>渠道：{{ row.channelCode || 'default' }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="模板类型" width="125" align="center">
            <template #default="{ row }">
              <el-tag :type="templateTagType(row.templateType)">
                {{ templateLabel(row.templateType) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="标题 / 评分" min-width="190" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="truncate font-medium">{{ row.title }}</div>
              <div class="text-xs text-amber-500">★ {{ row.ratingScore }} ｜ {{ row.downloadText || '-' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="PV / 点击 / CTR" width="175" align="center">
            <template #default="{ row }">
              <div class="text-xs tabular-nums">
                <span class="font-semibold">{{ row.pvCount ?? 0 }}</span>
                <span class="mx-1 text-slate-400">/</span>
                <span class="font-semibold text-blue-600">{{ row.clickCount ?? 0 }}</span>
                <span class="mx-1 text-slate-400">/</span>
                <el-tag size="small" type="success" effect="plain">{{ formatCtr(row) }}</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="推广链接" width="145" align="center">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                :icon="CopyDocument"
                @click="copyText(buildLandingUrl(row.pageCode), '推广链接')"
              >
                一键复制
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="85" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="160">
            <template #default="{ row }">{{ formatDateTime(row.updateTime || row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="145" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'ops:landing:save'"
                link
                type="primary"
                :icon="Edit"
                @click="openEditLp(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'ops:landing:save'"
                link
                type="danger"
                :icon="Delete"
                @click="handleDeleteLp(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 2: 首页合作伙伴徽标 -->
      <el-tab-pane label="首页合作伙伴徽标" name="partners">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-input
              v-model="partnerQuery.name"
              placeholder="合作方名称"
              clearable
              style="width: 200px"
              @keyup.enter="loadPartners"
            />
            <el-select
              v-model="partnerQuery.status"
              placeholder="状态"
              clearable
              style="width: 120px"
              @change="loadPartners"
            >
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
            <el-button type="primary" :icon="Search" :loading="partnerLoading" @click="loadPartners">
              查询
            </el-button>
            <el-button :icon="Refresh" @click="resetPartnerQuery">重置</el-button>
          </div>
          <el-button
            v-perm="'ops:landing:save'"
            type="primary"
            :icon="Plus"
            @click="openCreatePartner"
          >
            新增徽标
          </el-button>
        </div>

        <el-table v-loading="partnerLoading" :data="partnerRows" border stripe>
          <template #empty><el-empty description="暂无首页合作伙伴徽标" /></template>
          <el-table-column prop="id" label="ID" width="75" />
          <el-table-column label="徽标预览" width="110" align="center">
            <template #default="{ row }">
              <img
                v-if="row.logoUrl"
                :src="row.logoUrl"
                :alt="row.name"
                class="mx-auto h-9 w-20 rounded border border-slate-200 bg-slate-50 object-contain p-1"
              />
              <span v-else class="text-xs text-slate-400">无图</span>
            </template>
          </el-table-column>
          <el-table-column prop="name" label="合作方名称" min-width="150" />
          <el-table-column label="Logo URL" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">{{ row.logoUrl || '-' }}</template>
          </el-table-column>
          <el-table-column label="跳转链接" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">{{ row.linkUrl || '-' }}</template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="85" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'ops:landing:save'"
                link
                type="primary"
                :icon="Edit"
                @click="openEditPartner(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'ops:landing:save'"
                link
                type="danger"
                :icon="Delete"
                @click="handleDeletePartner(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 落地页可视化编辑弹窗 -->
    <el-dialog
      v-model="lpDialogVisible"
      :title="lpIsEdit ? '可视化编辑落地页模板' : '新建落地页模板'"
      width="820px"
      destroy-on-close
      top="5vh"
    >
      <el-form ref="lpFormRef" :model="lpForm" :rules="lpRules" label-width="105px">
        <!-- 模板选择卡片 -->
        <el-form-item label="选择模板" prop="templateType">
          <div class="grid w-full grid-cols-3 gap-3">
            <button
              v-for="tpl in TEMPLATE_OPTIONS"
              :key="tpl.value"
              type="button"
              class="tpl-card"
              :class="{ 'is-active': lpForm.templateType === tpl.value }"
              @click="lpForm.templateType = tpl.value"
            >
              <div class="flex items-center justify-between">
                <span class="font-semibold">{{ tpl.label }}</span>
                <el-tag v-if="lpForm.templateType === tpl.value" size="small" type="primary">已选</el-tag>
              </div>
              <div class="mt-1 text-left text-xs leading-relaxed text-slate-500">
                {{ tpl.desc }}
              </div>
            </button>
          </div>
        </el-form-item>

        <div class="grid grid-cols-2 gap-x-4">
          <el-form-item label="页面编码" prop="pageCode">
            <el-input
              v-model="lpForm.pageCode"
              placeholder="如 store-main"
              :disabled="lpIsEdit"
            />
          </el-form-item>
          <el-form-item label="落地页名称" prop="pageName">
            <el-input v-model="lpForm.pageName" placeholder="如 仿应用商店主投放页" />
          </el-form-item>
          <el-form-item label="绑定渠道码" prop="channelCode">
            <el-input v-model="lpForm.channelCode" placeholder="default" />
          </el-form-item>
          <el-form-item label="评分 (0~5)">
            <div class="flex items-center gap-3">
              <el-input-number
                v-model="lpForm.ratingScore"
                :min="0"
                :max="5"
                :step="0.1"
                :precision="1"
                style="width: 130px"
              />
              <el-rate v-model="lpForm.ratingScore" allow-half disabled />
            </div>
          </el-form-item>
          <el-form-item label="主标题" prop="title">
            <el-input v-model="lpForm.title" placeholder="应用名或核心卖点标题" />
          </el-form-item>
          <el-form-item label="副标题">
            <el-input v-model="lpForm.subtitle" placeholder="简短利益点说明" />
          </el-form-item>
          <el-form-item label="下载量文案">
            <el-input v-model="lpForm.downloadText" placeholder="如 500K+ 下载" />
          </el-form-item>
          <el-form-item label="开发者名称">
            <el-input v-model="lpForm.developerName" placeholder="如 Game Next Entertainment" />
          </el-form-item>
          <el-form-item label="按钮文案">
            <el-input v-model="lpForm.ctaText" placeholder="免费安装 · 立即开玩" />
          </el-form-item>
          <el-form-item label="跳转地址">
            <el-input v-model="lpForm.targetUrl" placeholder="/login?tab=register" />
          </el-form-item>
        </div>

        <el-form-item label="应用图标">
          <div class="flex w-full items-center gap-2">
            <el-input v-model="lpForm.appIconUrl" placeholder="/assets/banners/welcome.svg" />
            <ImageUploadButton v-model="lpForm.appIconUrl" />
          </div>
        </el-form-item>

        <el-form-item v-if="lpForm.pageCode" label="预览链接">
          <div class="flex items-center gap-2 text-sm text-blue-600">
            <el-icon><LinkIcon /></el-icon>
            <span>{{ buildLandingUrl(lpForm.pageCode) }}</span>
            <el-button
              link
              type="primary"
              :icon="CopyDocument"
              @click="copyText(buildLandingUrl(lpForm.pageCode), '推广链接')"
            >
              复制
            </el-button>
          </div>
        </el-form-item>

        <!-- 可视化截图列表编辑 -->
        <el-form-item label="截图列表">
          <div class="w-full space-y-2 rounded border border-slate-200 bg-slate-50/70 p-3">
            <div
              v-for="(shot, idx) in lpScreenshots"
              :key="idx"
              class="flex items-center gap-2"
            >
              <el-input v-model="lpScreenshots[idx]" placeholder="输入截图 URL" />
              <ImageUploadButton v-model="lpScreenshots[idx]" button-text="上传" />
              <el-button link type="danger" :icon="Delete" @click="removeScreenshot(idx)" />
            </div>
            <el-button type="primary" plain size="small" :icon="Plus" @click="addScreenshot">
              添加截图
            </el-button>
          </div>
        </el-form-item>

        <!-- 可视化玩家好评编辑 -->
        <el-form-item label="玩家好评">
          <div class="w-full space-y-2 rounded border border-slate-200 bg-slate-50/70 p-3">
            <div
              v-for="(rev, idx) in lpReviews"
              :key="idx"
              class="rounded border border-slate-200 bg-white p-2.5"
            >
              <div class="mb-2 flex flex-wrap items-center gap-2">
                <el-input v-model="rev.user" placeholder="玩家昵称" style="width: 130px" />
                <el-input-number v-model="rev.score" :min="1" :max="5" style="width: 105px" />
                <el-input v-model="rev.time" placeholder="2026-12-28" style="width: 135px" />
                <el-button
                  link
                  type="danger"
                  :icon="Delete"
                  class="ml-auto"
                  @click="removeReview(idx)"
                >
                  移除
                </el-button>
              </div>
              <el-input
                v-model="rev.content"
                type="textarea"
                :rows="2"
                placeholder="请输入玩家好评文案"
              />
            </div>
            <el-button type="primary" plain size="small" :icon="Plus" @click="addReview">
              添加评论
            </el-button>
          </div>
        </el-form-item>

        <el-form-item label="启停状态">
          <el-radio-group v-model="lpForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="lpDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="lpSubmitting" @click="submitLpForm">
          保存落地页
        </el-button>
      </template>
    </el-dialog>

    <!-- 合作伙伴徽标弹窗 -->
    <el-dialog
      v-model="partnerDialogVisible"
      :title="partnerIsEdit ? '编辑合作伙伴徽标' : '新增合作伙伴徽标'"
      width="520px"
      destroy-on-close
    >
      <el-form
        ref="partnerFormRef"
        :model="partnerForm"
        :rules="partnerRules"
        label-width="100px"
      >
        <el-form-item label="合作方名称" prop="name">
          <el-input v-model="partnerForm.name" placeholder="例如：PG Soft / JILI Games" />
        </el-form-item>
        <el-form-item label="Logo URL">
          <div class="flex w-full items-center gap-2">
            <el-input v-model="partnerForm.logoUrl" placeholder="输入或上传 Logo 地址" />
            <ImageUploadButton v-model="partnerForm.logoUrl" button-text="上传" />
          </div>
        </el-form-item>
        <el-form-item label="跳转链接">
          <el-input v-model="partnerForm.linkUrl" placeholder="选填，点击徽标跳转地址" />
        </el-form-item>
        <el-form-item label="排序权重">
          <el-input-number v-model="partnerForm.sortOrder" :min="0" :max="999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="启停状态">
          <el-radio-group v-model="partnerForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="partnerDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="partnerSubmitting" @click="submitPartnerForm">
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.tpl-card {
  display: flex;
  flex-direction: column;
  padding: 10px 12px;
  border-radius: 8px;
  border: 1px solid #cbd5e1;
  background-color: #ffffff;
  cursor: pointer;
  transition: all 0.15s ease;
  text-align: left;
}

.tpl-card:hover {
  border-color: #3b82f6;
  background-color: #eff6ff;
}

.tpl-card.is-active {
  border-color: #2563eb;
  background-color: #eff6ff;
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.15);
}
</style>
