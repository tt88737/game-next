<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Refresh, Search, VideoPlay } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  GAME_KIND_OPTIONS,
  drawLotteryIssueNow,
  fetchLotteryIssues,
  formatGameKindLabel,
  presetLotteryIssue
} from '@/api/game'
import type { LotteryIssueRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const actionId = ref<string | number | null>(null)
const tableData = ref<LotteryIssueRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  gameKind: '',
  roomCode: '',
  status: '' as number | ''
})

const presetDialogVisible = ref(false)
const presetSubmitting = ref(false)
const presetFormRef = ref<FormInstance>()
const currentIssue = ref<LotteryIssueRecord | null>(null)
const presetForm = reactive({
  presetResult: ''
})

const presetRules: FormRules = {
  presetResult: [{ required: true, message: '请输入预设开奖号', trigger: 'blur' }]
}

function statusMeta(status: number): { text: string; type: 'success' | 'warning' | 'info' } {
  if (status === 0) return { text: '开盘中', type: 'success' }
  if (status === 1) return { text: '已封盘', type: 'warning' }
  return { text: '已开奖', type: 'info' }
}

function formatDetailJson(raw?: string | null): string {
  if (!raw) return ''
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

function getPresetPlaceholder(gameKind?: string): string {
  const upper = (gameKind || '').toUpperCase()
  if (upper === 'FIVE_D') return '例如：1,2,3,4,5'
  if (upper === 'K3') return '例如：2,4,6'
  if (upper === 'DRAGON_TIGER') return '例如：10,5（龙牌,虎牌 1-13）'
  return '例如：5（WinGo / TrxWinGo 单号 0-9）'
}

async function loadIssues(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchLotteryIssues({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      gameKind: query.gameKind || undefined,
      roomCode: query.roomCode.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadIssues()
}

function handleReset(): void {
  query.gameKind = ''
  query.roomCode = ''
  query.status = ''
  query.pageNo = 1
  void loadIssues()
}

function openPresetDialog(row: LotteryIssueRecord): void {
  currentIssue.value = row
  presetForm.presetResult = row.presetResult ?? ''
  presetDialogVisible.value = true
  presetFormRef.value?.clearValidate()
}

async function submitPreset(): Promise<void> {
  if (!presetFormRef.value || !currentIssue.value) return
  const valid = await presetFormRef.value.validate().catch(() => false)
  if (!valid) return

  presetSubmitting.value = true
  try {
    await presetLotteryIssue(currentIssue.value.id, {
      presetResult: presetForm.presetResult.trim()
    })
    ElMessage.success(`期号【${currentIssue.value.issueNo}】预设开奖号已保存`)
    presetDialogVisible.value = false
    await loadIssues()
  } finally {
    presetSubmitting.value = false
  }
}

async function handleDrawNow(row: LotteryIssueRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认立即开奖并结算期号【${row.issueNo}】（${formatGameKindLabel(row.gameKind)} / 房间 ${row.roomCode}）吗？`,
      '立即开奖确认',
      { confirmButtonText: '确认开奖', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  actionId.value = row.id
  try {
    await drawLotteryIssueNow(row.id)
    ElMessage.success(`期号【${row.issueNo}】已完成开奖结算`)
    await loadIssues()
  } finally {
    actionId.value = null
  }
}

onMounted(() => {
  void loadIssues()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-select v-model="query.gameKind" placeholder="全部彩种" clearable style="width: 150px">
        <el-option
          v-for="item in GAME_KIND_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-input
        v-model="query.roomCode"
        placeholder="房间号（如 101）"
        clearable
        style="width: 160px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="期号状态" clearable style="width: 140px">
        <el-option label="开盘中" :value="0" />
        <el-option label="已封盘" :value="1" />
        <el-option label="已开奖" :value="2" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="issueNo" label="期号" min-width="170" />
      <el-table-column label="彩种" width="120">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ formatGameKindLabel(row.gameKind) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="roomCode" label="房间" width="100" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="预设开奖号" width="140">
        <template #default="{ row }">
          <el-tag v-if="row.presetResult" type="warning" size="small" effect="light">
            {{ row.presetResult }}
          </el-tag>
          <span v-else style="color: #94a3b8">-</span>
        </template>
      </el-table-column>
      <el-table-column label="实际开奖号" width="140">
        <template #default="{ row }">
          <strong v-if="row.drawResult" style="color: #0f172a">{{ row.drawResult }}</strong>
          <span v-else style="color: #94a3b8">-</span>
        </template>
      </el-table-column>
      <el-table-column label="开奖详情" min-width="150">
        <template #default="{ row }">
          <el-popover
            v-if="row.drawDetailJson"
            placement="top"
            :width="340"
            trigger="click"
          >
            <template #reference>
              <el-button type="primary" link size="small">查看详情 JSON</el-button>
            </template>
            <pre class="detail-json">{{ formatDetailJson(row.drawDetailJson) }}</pre>
          </el-popover>
          <span v-else style="color: #94a3b8">-</span>
        </template>
      </el-table-column>
      <el-table-column label="封盘时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.closeTime) }}</template>
      </el-table-column>
      <el-table-column label="开奖时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.drawTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status !== 2">
            <el-button
              v-perm="'game:issue:preset'"
              type="primary"
              link
              :icon="Edit"
              @click="openPresetDialog(row)"
            >
              设置预设号
            </el-button>
            <el-button
              v-perm="'game:issue:draw'"
              type="warning"
              link
              :icon="VideoPlay"
              :loading="actionId === row.id"
              @click="handleDrawNow(row)"
            >
              立即开奖
            </el-button>
          </template>
          <span v-else style="color: #94a3b8">已开奖完结</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadIssues"
        @size-change="loadIssues"
      />
    </div>

    <el-dialog
      v-model="presetDialogVisible"
      title="设置预设开奖号"
      width="440px"
      destroy-on-close
    >
      <el-form ref="presetFormRef" :model="presetForm" :rules="presetRules" label-width="96px">
        <el-form-item label="当前期号">
          <span>{{ currentIssue?.issueNo }}（{{ formatGameKindLabel(currentIssue?.gameKind) }}）</span>
        </el-form-item>
        <el-form-item label="预设开奖号" prop="presetResult">
          <el-input
            v-model="presetForm.presetResult"
            :placeholder="getPresetPlaceholder(currentIssue?.gameKind)"
            clearable
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="presetDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="presetSubmitting" @click="submitPreset">
          确认保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.detail-json {
  margin: 0;
  max-height: 260px;
  overflow: auto;
  font-size: 12px;
  line-height: 1.5;
  color: #1e293b;
  background-color: #f8fafc;
  padding: 10px;
  border-radius: 6px;
}
</style>
