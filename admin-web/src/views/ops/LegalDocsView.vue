<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Check, Document, Edit, Refresh, View } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { fetchLegalDocs, saveLegalDoc } from '@/api/ops'
import { useAuthStore } from '@/stores/auth'
import type { LegalDocType, LegalDocumentRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const authStore = useAuthStore()
const canSave = computed(
  () => authStore.hasPermission('ops:legal:save') || authStore.hasPermission('ops:legal:edit')
)

const DOC_TYPES: Array<{ code: LegalDocType; label: string; desc: string }> = [
  { code: 'TERMS', label: '服务条款 (TERMS)', desc: '注册 18+ 勾选与平台使用协议' },
  { code: 'PRIVACY', label: '隐私政策 (PRIVACY)', desc: '用户数据收集、存储与保护说明' },
  { code: 'RESPONSIBLE_GAMING', label: '负责任博彩 (RESPONSIBLE_GAMING)', desc: '理性娱乐、限额与自我排除政策' },
  { code: 'COOKIE', label: 'Cookie 政策 (COOKIE)', desc: '浏览器 Cookie 与偏好存储披露' }
]

const LOCALES = [
  { code: 'zh-CN', label: '简体中文 (zh-CN)' },
  { code: 'en-US', label: 'English (en-US)' },
  { code: 'pt-BR', label: 'Português (pt-BR)' },
  { code: 'vi-VN', label: 'Tiếng Việt (vi-VN)' },
  { code: 'hi-IN', label: 'हिन्दी (hi-IN)' }
]

const VERSION_REGEX = /^[0-9]+(\.[0-9]+){1,2}$/

const loading = ref(false)
const saving = ref(false)
const allDocs = ref<LegalDocumentRecord[]>([])
const activeDocType = ref<LegalDocType>('TERMS')
const activeLocale = ref<string>('zh-CN')
const editorTab = ref<'edit' | 'preview' | 'split'>('split')

const formRef = ref<FormInstance>()
const form = reactive({
  id: undefined as string | number | undefined,
  docType: 'TERMS' as LegalDocType,
  locale: 'zh-CN',
  version: '1.0.0',
  title: '',
  contentMd: '',
  requireReconsent: false,
  published: true,
  updateTime: ''
})

const formRules: FormRules = {
  title: [{ required: true, message: '请输入协议标题', trigger: 'blur' }],
  version: [
    { required: true, message: '请输入版本号', trigger: 'blur' },
    {
      pattern: VERSION_REGEX,
      message: '版本号格式须为 1.0 或 1.0.0（数字点分 2~3 段）',
      trigger: 'blur'
    }
  ],
  contentMd: [{ required: true, message: '请输入协议 Markdown 正文', trigger: 'blur' }]
}

function docKey(docType: string, locale: string): string {
  return `${docType}::${locale}`
}

const docMap = computed(() => {
  const map = new Map<string, LegalDocumentRecord>()
  for (const doc of allDocs.value) {
    map.set(docKey(doc.docType, doc.locale), doc)
  }
  return map
})

function findDoc(docType: string, locale: string): LegalDocumentRecord | undefined {
  return docMap.value.get(docKey(docType, locale))
}

function selectDoc(docType: LegalDocType, locale: string): void {
  activeDocType.value = docType
  activeLocale.value = locale
  const existing = findDoc(docType, locale)
  const typeMeta = DOC_TYPES.find((t) => t.code === docType)
  if (existing) {
    form.id = existing.id
    form.docType = docType
    form.locale = locale
    form.version = existing.version || '1.0.0'
    form.title = existing.title || ''
    form.contentMd = existing.contentMd || ''
    form.requireReconsent = Boolean(Number(existing.requireReconsent) || existing.requireReconsent === true)
    form.published = Boolean(Number(existing.published) || existing.published === true)
    form.updateTime = existing.updateTime || ''
  } else {
    form.id = undefined
    form.docType = docType
    form.locale = locale
    form.version = '1.0.0'
    form.title = `${typeMeta?.label.split(' ')[0] || docType} (${locale})`
    form.contentMd = ''
    form.requireReconsent = false
    form.published = true
    form.updateTime = ''
  }
  formRef.value?.clearValidate()
}

async function loadAllDocs(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchLegalDocs()
    if (Array.isArray(res)) {
      allDocs.value = res
    } else {
      allDocs.value = extractPageList(res)
    }
    selectDoc(activeDocType.value, activeLocale.value)
  } finally {
    loading.value = false
  }
}

async function handleSave(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    await saveLegalDoc({
      id: form.id,
      docType: form.docType,
      locale: form.locale,
      version: form.version.trim(),
      title: form.title.trim(),
      contentMd: form.contentMd,
      requireReconsent: Boolean(form.requireReconsent),
      published: Boolean(form.published)
    })
    ElMessage.success(
      `已保存 ${form.docType} / ${form.locale}（v${form.version.trim()}）`
    )
    await loadAllDocs()
  } finally {
    saving.value = false
  }
}

/**
 * 纯安全 Markdown 块级 + 行内分词解析器（零 v-html，完全避免 XSS 注入）
 */
interface InlineToken {
  type: 'text' | 'bold' | 'code' | 'link'
  text: string
  href?: string
}

interface PreviewBlock {
  type: 'h1' | 'h2' | 'h3' | 'ul' | 'ol' | 'quote' | 'code' | 'hr' | 'p'
  text?: string
  items?: InlineToken[][]
  tokens?: InlineToken[]
}

function isSafeHref(rawUrl: string): boolean {
  const url = rawUrl.trim()
  if (url.startsWith('/') && !url.startsWith('//')) return true
  try {
    const parsed = new URL(url)
    return parsed.protocol === 'https:' || parsed.protocol === 'http:' || parsed.protocol === 'mailto:'
  } catch {
    return false
  }
}

function parseInlineTokens(line: string): InlineToken[] {
  const tokens: InlineToken[] = []
  const pattern = /(\*\*[^*]+\*\*|`[^`]+`|\[[^\]]+\]\([^)\s]+\))/g
  let lastIndex = 0
  let match: RegExpExecArray | null = pattern.exec(line)

  while (match !== null) {
    if (match.index > lastIndex) {
      tokens.push({ type: 'text', text: line.slice(lastIndex, match.index) })
    }
    const raw = match[0]
    if (raw.startsWith('**') && raw.endsWith('**')) {
      tokens.push({ type: 'bold', text: raw.slice(2, -2) })
    } else if (raw.startsWith('`') && raw.endsWith('`')) {
      tokens.push({ type: 'code', text: raw.slice(1, -1) })
    } else if (raw.startsWith('[')) {
      const linkMatch = raw.match(/^\[([^\]]+)\]\(([^)\s]+)\)$/)
      if (linkMatch && isSafeHref(linkMatch[2])) {
        tokens.push({ type: 'link', text: linkMatch[1], href: linkMatch[2] })
      } else {
        tokens.push({ type: 'text', text: raw })
      }
    } else {
      tokens.push({ type: 'text', text: raw })
    }
    lastIndex = pattern.lastIndex
    match = pattern.exec(line)
  }

  if (lastIndex < line.length) {
    tokens.push({ type: 'text', text: line.slice(lastIndex) })
  }
  return tokens
}

const previewBlocks = computed<PreviewBlock[]>(() => {
  const source = form.contentMd || ''
  if (!source.trim()) return []

  const lines = source.replace(/\r\n/g, '\n').split('\n')
  const blocks: PreviewBlock[] = []
  let i = 0

  while (i < lines.length) {
    const line = lines[i]
    const trimmed = line.trim()

    if (!trimmed) {
      i += 1
      continue
    }

    if (trimmed.startsWith('```')) {
      const codeLines: string[] = []
      i += 1
      while (i < lines.length && !lines[i].trim().startsWith('```')) {
        codeLines.push(lines[i])
        i += 1
      }
      i += 1
      blocks.push({ type: 'code', text: codeLines.join('\n') })
      continue
    }

    if (/^---+$/.test(trimmed) || /^\*\*\*+$/.test(trimmed)) {
      blocks.push({ type: 'hr' })
      i += 1
      continue
    }

    if (trimmed.startsWith('### ')) {
      blocks.push({ type: 'h3', tokens: parseInlineTokens(trimmed.slice(4)) })
      i += 1
      continue
    }
    if (trimmed.startsWith('## ')) {
      blocks.push({ type: 'h2', tokens: parseInlineTokens(trimmed.slice(3)) })
      i += 1
      continue
    }
    if (trimmed.startsWith('# ')) {
      blocks.push({ type: 'h1', tokens: parseInlineTokens(trimmed.slice(2)) })
      i += 1
      continue
    }

    if (trimmed.startsWith('> ')) {
      const quoteLines: string[] = []
      while (i < lines.length && lines[i].trim().startsWith('> ')) {
        quoteLines.push(lines[i].trim().slice(2))
        i += 1
      }
      blocks.push({ type: 'quote', tokens: parseInlineTokens(quoteLines.join(' ')) })
      continue
    }

    if (/^[-*+]\s+/.test(trimmed)) {
      const items: InlineToken[][] = []
      while (i < lines.length && /^[-*+]\s+/.test(lines[i].trim())) {
        items.push(parseInlineTokens(lines[i].trim().replace(/^[-*+]\s+/, '')))
        i += 1
      }
      blocks.push({ type: 'ul', items })
      continue
    }

    if (/^\d+\.\s+/.test(trimmed)) {
      const items: InlineToken[][] = []
      while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
        items.push(parseInlineTokens(lines[i].trim().replace(/^\d+\.\s+/, '')))
        i += 1
      }
      blocks.push({ type: 'ol', items })
      continue
    }

    blocks.push({ type: 'p', tokens: parseInlineTokens(trimmed) })
    i += 1
  }

  return blocks
})

onMounted(() => {
  void loadAllDocs()
})
</script>

<template>
  <div v-loading="loading" class="space-y-4">
    <!-- 顶部说明与矩阵 -->
    <div class="page-card">
      <div class="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 class="m-0 flex items-center gap-2 text-base font-semibold text-slate-800 dark:text-slate-100">
            <el-icon class="text-amber-500"><Document /></el-icon>
            动态法律协议管理（4 类 × 5 语种）
          </h2>
          <p class="mt-1 mb-0 text-xs text-slate-500 dark:text-slate-400">
            以 Markdown 为权威数据源，支持版本号递增与重签开关（requireReconsent），预览区采用纯安全节点渲染（禁用裸 v-html）。
          </p>
        </div>
        <el-button :icon="Refresh" @click="loadAllDocs">刷新协议矩阵</el-button>
      </div>

      <!-- 4x5 快速切换矩阵 -->
      <div class="overflow-x-auto">
        <table class="w-full min-w-[760px] border-collapse text-xs">
          <thead>
            <tr class="bg-slate-50 dark:bg-slate-800/70">
              <th class="border border-slate-200 px-3 py-2 text-left font-semibold dark:border-slate-700">
                协议类型 / 语种
              </th>
              <th
                v-for="loc in LOCALES"
                :key="loc.code"
                class="border border-slate-200 px-2 py-2 text-center font-semibold dark:border-slate-700"
              >
                {{ loc.code }}
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="dt in DOC_TYPES" :key="dt.code">
              <td class="border border-slate-200 px-3 py-2 dark:border-slate-700">
                <div class="font-medium text-slate-800 dark:text-slate-100">{{ dt.label }}</div>
                <div class="text-[11px] text-slate-400">{{ dt.desc }}</div>
              </td>
              <td
                v-for="loc in LOCALES"
                :key="`${dt.code}-${loc.code}`"
                class="cursor-pointer border border-slate-200 px-2 py-2 text-center transition-colors dark:border-slate-700"
                :class="
                  activeDocType === dt.code && activeLocale === loc.code
                    ? 'bg-amber-50 ring-2 ring-inset ring-amber-500 dark:bg-amber-900/30'
                    : 'hover:bg-slate-50 dark:hover:bg-slate-800/50'
                "
                @click="selectDoc(dt.code, loc.code)"
              >
                <template v-if="findDoc(dt.code, loc.code)">
                  <div class="flex flex-col items-center gap-1">
                    <el-tag
                      size="small"
                      :type="
                        Number(findDoc(dt.code, loc.code)?.published) ||
                        findDoc(dt.code, loc.code)?.published === true
                          ? 'success'
                          : 'info'
                      "
                    >
                      v{{ findDoc(dt.code, loc.code)?.version }}
                    </el-tag>
                    <el-tag
                      v-if="
                        Number(findDoc(dt.code, loc.code)?.requireReconsent) ||
                        findDoc(dt.code, loc.code)?.requireReconsent === true
                      "
                      size="small"
                      type="warning"
                      effect="plain"
                    >
                      需重签
                    </el-tag>
                  </div>
                </template>
                <span v-else class="text-slate-400">未配置</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <!-- 编辑与安全预览 -->
    <div class="page-card">
      <div class="mb-4 flex flex-wrap items-center justify-between gap-2">
        <div class="flex items-center gap-2">
          <el-tag type="warning" effect="dark">{{ form.docType }}</el-tag>
          <el-tag type="primary" effect="plain">{{ form.locale }}</el-tag>
          <span v-if="form.updateTime" class="text-xs text-slate-400">
            上次更新：{{ formatDateTime(form.updateTime) }}
          </span>
        </div>
        <div class="flex items-center gap-2">
          <el-radio-group v-model="editorTab" size="small">
            <el-radio-button value="edit">
              <el-icon class="mr-1"><Edit /></el-icon>
              编辑
            </el-radio-button>
            <el-radio-button value="split">分栏对照</el-radio-button>
            <el-radio-button value="preview">
              <el-icon class="mr-1"><View /></el-icon>
              安全预览
            </el-radio-button>
          </el-radio-group>
          <el-button
            type="primary"
            :icon="Check"
            :loading="saving"
            :disabled="!canSave"
            @click="handleSave"
          >
            保存协议
          </el-button>
        </div>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="formRules"
        label-width="110px"
        @submit.prevent="handleSave"
      >
        <el-row :gutter="16">
          <el-col :xs="24" :md="10">
            <el-form-item label="协议标题" prop="title">
              <el-input
                v-model="form.title"
                maxlength="120"
                show-word-limit
                placeholder="请输入协议展示标题"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="6">
            <el-form-item label="版本号" prop="version">
              <el-input
                v-model="form.version"
                maxlength="24"
                placeholder="如 1.0.0"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="12" :md="4">
            <el-form-item label="要求重签">
              <el-switch
                v-model="form.requireReconsent"
                active-text="是"
                inactive-text="否"
                inline-prompt
              />
            </el-form-item>
          </el-col>
          <el-col :xs="12" :md="4">
            <el-form-item label="发布状态">
              <el-switch
                v-model="form.published"
                active-text="发"
                inactive-text="草"
                inline-prompt
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="协议正文" prop="contentMd">
          <div
            class="grid w-full gap-4"
            :class="editorTab === 'split' ? 'grid-cols-1 lg:grid-cols-2' : 'grid-cols-1'"
          >
            <!-- Markdown 编辑区 -->
            <div v-show="editorTab !== 'preview'" class="w-full">
              <div class="mb-1 text-xs text-slate-400">
                Markdown 源码（支持 # 标题、**加粗**、列表、> 引用、`行内代码`、[链接](https://...)）
              </div>
              <el-input
                v-model="form.contentMd"
                type="textarea"
                :rows="18"
                placeholder="# 服务条款&#10;&#10;欢迎使用本平台，请年满 **18 周岁** 后使用..."
                class="md-textarea"
              />
            </div>

            <!-- 安全渲染预览区（绝不使用裸 v-html） -->
            <div v-show="editorTab !== 'edit'" class="w-full">
              <div class="mb-1 flex items-center justify-between text-xs text-slate-400">
                <span>安全预览（已禁用原始 HTML 注入）</span>
                <el-tag size="small" type="success" effect="plain">XSS 安全渲染</el-tag>
              </div>
              <div class="safe-md-preview">
                <h1 v-if="form.title" class="md-doc-title">{{ form.title }}</h1>
                <template v-if="previewBlocks.length > 0">
                  <template v-for="(block, idx) in previewBlocks" :key="idx">
                    <h1 v-if="block.type === 'h1'" class="md-h1">
                      <template v-for="(tok, ti) in block.tokens" :key="ti">
                        <strong v-if="tok.type === 'bold'">{{ tok.text }}</strong>
                        <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
                        <a
                          v-else-if="tok.type === 'link'"
                          :href="tok.href"
                          target="_blank"
                          rel="noopener noreferrer"
                          class="md-link"
                        >{{ tok.text }}</a>
                        <span v-else>{{ tok.text }}</span>
                      </template>
                    </h1>
                    <h2 v-else-if="block.type === 'h2'" class="md-h2">
                      <template v-for="(tok, ti) in block.tokens" :key="ti">
                        <strong v-if="tok.type === 'bold'">{{ tok.text }}</strong>
                        <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
                        <a
                          v-else-if="tok.type === 'link'"
                          :href="tok.href"
                          target="_blank"
                          rel="noopener noreferrer"
                          class="md-link"
                        >{{ tok.text }}</a>
                        <span v-else>{{ tok.text }}</span>
                      </template>
                    </h2>
                    <h3 v-else-if="block.type === 'h3'" class="md-h3">
                      <template v-for="(tok, ti) in block.tokens" :key="ti">
                        <strong v-if="tok.type === 'bold'">{{ tok.text }}</strong>
                        <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
                        <a
                          v-else-if="tok.type === 'link'"
                          :href="tok.href"
                          target="_blank"
                          rel="noopener noreferrer"
                          class="md-link"
                        >{{ tok.text }}</a>
                        <span v-else>{{ tok.text }}</span>
                      </template>
                    </h3>
                    <hr v-else-if="block.type === 'hr'" class="md-hr" />
                    <pre v-else-if="block.type === 'code'" class="md-code-block">{{ block.text }}</pre>
                    <blockquote v-else-if="block.type === 'quote'" class="md-quote">
                      <template v-for="(tok, ti) in block.tokens" :key="ti">
                        <strong v-if="tok.type === 'bold'">{{ tok.text }}</strong>
                        <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
                        <a
                          v-else-if="tok.type === 'link'"
                          :href="tok.href"
                          target="_blank"
                          rel="noopener noreferrer"
                          class="md-link"
                        >{{ tok.text }}</a>
                        <span v-else>{{ tok.text }}</span>
                      </template>
                    </blockquote>
                    <ul v-else-if="block.type === 'ul'" class="md-list">
                      <li v-for="(item, li) in block.items" :key="li">
                        <template v-for="(tok, ti) in item" :key="ti">
                          <strong v-if="tok.type === 'bold'">{{ tok.text }}</strong>
                          <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
                          <a
                            v-else-if="tok.type === 'link'"
                            :href="tok.href"
                            target="_blank"
                            rel="noopener noreferrer"
                            class="md-link"
                          >{{ tok.text }}</a>
                          <span v-else>{{ tok.text }}</span>
                        </template>
                      </li>
                    </ul>
                    <ol v-else-if="block.type === 'ol'" class="md-list md-ol">
                      <li v-for="(item, li) in block.items" :key="li">
                        <template v-for="(tok, ti) in item" :key="ti">
                          <strong v-if="tok.type === 'bold'">{{ tok.text }}</strong>
                          <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
                          <a
                            v-else-if="tok.type === 'link'"
                            :href="tok.href"
                            target="_blank"
                            rel="noopener noreferrer"
                            class="md-link"
                          >{{ tok.text }}</a>
                          <span v-else>{{ tok.text }}</span>
                        </template>
                      </li>
                    </ol>
                    <p v-else class="md-p">
                      <template v-for="(tok, ti) in block.tokens" :key="ti">
                        <strong v-if="tok.type === 'bold'">{{ tok.text }}</strong>
                        <code v-else-if="tok.type === 'code'" class="md-inline-code">{{ tok.text }}</code>
                        <a
                          v-else-if="tok.type === 'link'"
                          :href="tok.href"
                          target="_blank"
                          rel="noopener noreferrer"
                          class="md-link"
                        >{{ tok.text }}</a>
                        <span v-else>{{ tok.text }}</span>
                      </template>
                    </p>
                  </template>
                </template>
                <div v-else class="py-12 text-center text-sm text-slate-400">
                  暂无协议正文，请在左侧输入 Markdown 内容预览
                </div>
              </div>
            </div>
          </div>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.md-textarea :deep(textarea) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  line-height: 1.6;
}

.safe-md-preview {
  min-height: 392px;
  max-height: 460px;
  overflow-y: auto;
  padding: 16px 18px;
  border-radius: 6px;
  border: 1px solid var(--el-border-color);
  background-color: #f8fafc;
  color: #1e293b;
  font-size: 13px;
  line-height: 1.7;
}

:global(html.dark) .safe-md-preview {
  background-color: #0f172a;
  color: #e2e8f0;
}

.md-doc-title {
  margin: 0 0 12px;
  padding-bottom: 8px;
  border-bottom: 1px solid #cbd5e1;
  font-size: 18px;
  font-weight: 700;
}

.md-h1 {
  margin: 14px 0 8px;
  font-size: 17px;
  font-weight: 700;
}

.md-h2 {
  margin: 12px 0 6px;
  font-size: 15px;
  font-weight: 700;
}

.md-h3 {
  margin: 10px 0 6px;
  font-size: 14px;
  font-weight: 600;
}

.md-p {
  margin: 6px 0;
}

.md-list {
  margin: 6px 0;
  padding-left: 20px;
  list-style: disc;
}

.md-ol {
  list-style: decimal;
}

.md-quote {
  margin: 8px 0;
  padding: 6px 12px;
  border-left: 3px solid #f59e0b;
  background-color: rgba(245, 158, 11, 0.08);
  color: #475569;
}

:global(html.dark) .md-quote {
  color: #cbd5e1;
}

.md-code-block {
  margin: 8px 0;
  padding: 10px 12px;
  border-radius: 6px;
  background-color: #0f172a;
  color: #e2e8f0;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  overflow-x: auto;
}

.md-inline-code {
  padding: 1px 5px;
  border-radius: 4px;
  background-color: rgba(148, 163, 184, 0.25);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
}

.md-hr {
  margin: 12px 0;
  border: none;
  border-top: 1px solid #cbd5e1;
}

.md-link {
  color: #2563eb;
  text-decoration: underline;
}
</style>
