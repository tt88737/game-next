<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Connection, Edit, Operation, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  GAME_KIND_OPTIONS,
  batchUpdateLotteryPlays,
  fetchLotteryPlays,
  fetchLotteryRooms,
  formatGameKindLabel,
  syncLotteryPlaysKind,
  updateLotteryPlay,
  updateLotteryRoom
} from '@/api/game'
import type {
  GameLotteryPlayConfigRecord,
  GameLotteryRoomConfigRecord,
  PageResult
} from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const activeTab = ref<'rooms' | 'plays'>('rooms')

const roomLoading = ref(false)
const roomData = ref<GameLotteryRoomConfigRecord[]>([])
const roomQuery = reactive({
  gameKind: '',
  status: '' as number | ''
})

const playLoading = ref(false)
const playData = ref<GameLotteryPlayConfigRecord[]>([])
const selectedPlays = ref<GameLotteryPlayConfigRecord[]>([])
const statusSwitchingIds = ref<Set<string | number>>(new Set())
const syncingKind = ref(false)
const playQuery = reactive({
  gameKind: '',
  status: '' as number | ''
})

const roomDialogVisible = ref(false)
const roomSubmitting = ref(false)
const roomFormRef = ref<FormInstance>()
const currentRoom = ref<GameLotteryRoomConfigRecord | null>(null)
const roomForm = reactive({
  roomName: '',
  closeBeforeSeconds: 5,
  sortOrder: 0,
  status: 1
})

const roomRules: FormRules = {
  roomName: [{ required: true, message: '请输入房间名称', trigger: 'blur' }],
  closeBeforeSeconds: [
    { required: true, message: '请输入封盘提前秒数', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number(value) < 1 || Number(value) > 300) {
          callback(new Error('封盘提前秒数需在 1 ~ 300 之间'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

const playDialogVisible = ref(false)
const playSubmitting = ref(false)
const playFormRef = ref<FormInstance>()
const currentPlay = ref<GameLotteryPlayConfigRecord | null>(null)
const playForm = reactive({
  playName: '',
  odds: 1.98,
  minBet: 1,
  maxBet: 10000,
  periodMaxBet: 200000,
  sortOrder: 0,
  status: 1
})

const playRules: FormRules = {
  playName: [{ required: true, message: '请输入玩法名称', trigger: 'blur' }],
  odds: [
    { required: true, message: '请输入赔率', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number(value) <= 1) {
          callback(new Error('赔率必须大于 1'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  minBet: [
    { required: true, message: '请输入单注最小金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number(value) < 1) {
          callback(new Error('单注最小金额不能小于 1'))
          return
        }
        if (Number(value) > Number(playForm.maxBet)) {
          callback(new Error('单注最小金额不能大于单注最大金额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  maxBet: [
    { required: true, message: '请输入单注最大金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number(value) < Number(playForm.minBet)) {
          callback(new Error('单注最大金额不能小于最小金额'))
          return
        }
        if (Number(value) > Number(playForm.periodMaxBet)) {
          callback(new Error('单注最大金额不能大于单期累计限红'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  periodMaxBet: [
    { required: true, message: '请输入单期累计限红', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number(value) < Number(playForm.maxBet)) {
          callback(new Error('单期累计限红不能小于单注最大金额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

const batchDialogVisible = ref(false)
const batchSubmitting = ref(false)
const batchFormRef = ref<FormInstance>()
const batchForm = reactive({
  updateLimits: true,
  minBet: 1,
  maxBet: 10000,
  periodMaxBet: 200000,
  statusAction: 'keep' as 'keep' | 1 | 0
})

const batchRules: FormRules = {
  minBet: [
    {
      validator: (_rule, value: number, callback) => {
        if (!batchForm.updateLimits) {
          callback()
          return
        }
        if (Number(value) < 1) {
          callback(new Error('单注最小金额不能小于 1'))
          return
        }
        if (Number(value) > Number(batchForm.maxBet)) {
          callback(new Error('单注最小金额不能大于单注最大金额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  maxBet: [
    {
      validator: (_rule, value: number, callback) => {
        if (!batchForm.updateLimits) {
          callback()
          return
        }
        if (Number(value) < Number(batchForm.minBet)) {
          callback(new Error('单注最大金额不能小于单注最小金额'))
          return
        }
        if (Number(value) > Number(batchForm.periodMaxBet)) {
          callback(new Error('单注最大金额必须 <= 单期累计限红'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  periodMaxBet: [
    {
      validator: (_rule, value: number, callback) => {
        if (!batchForm.updateLimits) {
          callback()
          return
        }
        if (Number(value) < Number(batchForm.maxBet)) {
          callback(new Error('单期累计限红必须 >= 单注最大金额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

function extractList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

async function loadRooms(): Promise<void> {
  roomLoading.value = true
  try {
    const res = await fetchLotteryRooms({
      gameKind: roomQuery.gameKind || undefined,
      status: roomQuery.status === '' ? undefined : roomQuery.status
    })
    roomData.value = extractList(res)
  } finally {
    roomLoading.value = false
  }
}

async function loadPlays(): Promise<void> {
  playLoading.value = true
  try {
    const res = await fetchLotteryPlays({
      gameKind: playQuery.gameKind || undefined,
      status: playQuery.status === '' ? undefined : playQuery.status
    })
    playData.value = extractList(res)
  } finally {
    playLoading.value = false
  }
}

function handleRoomSearch(): void {
  void loadRooms()
}

function handleRoomReset(): void {
  roomQuery.gameKind = ''
  roomQuery.status = ''
  void loadRooms()
}

function handlePlaySearch(): void {
  void loadPlays()
}

function handlePlayReset(): void {
  playQuery.gameKind = ''
  playQuery.status = ''
  void loadPlays()
}

function handlePlaySelectionChange(rows: GameLotteryPlayConfigRecord[]): void {
  selectedPlays.value = rows
}

function revalidatePlayLimits(): void {
  void playFormRef.value?.validateField(['minBet', 'maxBet', 'periodMaxBet']).catch(() => undefined)
}

function revalidateBatchLimits(): void {
  void batchFormRef.value?.validateField(['minBet', 'maxBet', 'periodMaxBet']).catch(() => undefined)
}

async function handleQuickStatusChange(
  row: GameLotteryPlayConfigRecord,
  enabled: boolean
): Promise<void> {
  const nextStatus = enabled ? 1 : 0
  const nextSet = new Set(statusSwitchingIds.value)
  nextSet.add(row.id)
  statusSwitchingIds.value = nextSet

  try {
    await updateLotteryPlay(row.id, {
      playName: row.playName || row.playCode,
      odds: Number(row.odds),
      minBet: Number(row.minBet),
      maxBet: Number(row.maxBet),
      periodMaxBet: Number(row.periodMaxBet ?? 200000),
      sortOrder: Number(row.sortOrder ?? 0),
      status: nextStatus
    })
    row.status = nextStatus
    ElMessage.success(`玩法【${row.playCode}】已${enabled ? '启用' : '停用'}`)
  } finally {
    const doneSet = new Set(statusSwitchingIds.value)
    doneSet.delete(row.id)
    statusSwitchingIds.value = doneSet
  }
}

function openBatchDialog(): void {
  if (selectedPlays.value.length === 0) {
    ElMessage.warning('请先勾选需要批量调整的玩法')
    return
  }
  const first = selectedPlays.value[0]
  batchForm.updateLimits = true
  batchForm.minBet = Number(first?.minBet ?? 1)
  batchForm.maxBet = Number(first?.maxBet ?? 10000)
  batchForm.periodMaxBet = Number(first?.periodMaxBet ?? 200000)
  batchForm.statusAction = 'keep'
  batchDialogVisible.value = true
  batchFormRef.value?.clearValidate()
}

async function submitBatchUpdate(): Promise<void> {
  if (!batchFormRef.value || selectedPlays.value.length === 0) return
  if (!batchForm.updateLimits && batchForm.statusAction === 'keep') {
    ElMessage.warning('请至少选择调整限红或修改启停状态')
    return
  }
  if (batchForm.updateLimits) {
    const valid = await batchFormRef.value.validate().catch(() => false)
    if (!valid) return
  }

  batchSubmitting.value = true
  try {
    await batchUpdateLotteryPlays({
      ids: selectedPlays.value.map((item) => item.id),
      ...(batchForm.updateLimits
        ? {
            minBet: Number(batchForm.minBet),
            maxBet: Number(batchForm.maxBet),
            periodMaxBet: Number(batchForm.periodMaxBet)
          }
        : {}),
      ...(batchForm.statusAction !== 'keep' ? { status: batchForm.statusAction } : {})
    })
    ElMessage.success(`已批量更新 ${selectedPlays.value.length} 条玩法配置`)
    batchDialogVisible.value = false
    selectedPlays.value = []
    await loadPlays()
  } finally {
    batchSubmitting.value = false
  }
}

async function handleSyncWinGoToTrx(): Promise<void> {
  try {
    await ElMessageBox.confirm(
      '确认将 WinGo 的所有玩法赔率与限红配置一键同步覆盖到 TrxWinGo 吗？',
      '同步玩法配置确认',
      {
        type: 'warning',
        confirmButtonText: '确认同步',
        cancelButtonText: '取消'
      }
    )
  } catch {
    return
  }

  syncingKind.value = true
  try {
    await syncLotteryPlaysKind({
      sourceGameKind: 'WINGO',
      targetGameKind: 'TRX_WINGO'
    })
    ElMessage.success('已将 WinGo 玩法赔率与限红同步至 TrxWinGo')
    await loadPlays()
  } finally {
    syncingKind.value = false
  }
}

function openRoomEditDialog(row: GameLotteryRoomConfigRecord): void {
  currentRoom.value = row
  roomForm.roomName = row.roomName || ''
  roomForm.closeBeforeSeconds = Number(row.closeBeforeSeconds ?? 5)
  roomForm.sortOrder = Number(row.sortOrder ?? 0)
  roomForm.status = row.status ?? 1
  roomDialogVisible.value = true
  roomFormRef.value?.clearValidate()
}

async function submitRoomEdit(): Promise<void> {
  if (!roomFormRef.value || !currentRoom.value) return
  const valid = await roomFormRef.value.validate().catch(() => false)
  if (!valid) return

  roomSubmitting.value = true
  try {
    await updateLotteryRoom(currentRoom.value.id, {
      roomName: roomForm.roomName.trim(),
      closeBeforeSeconds: Number(roomForm.closeBeforeSeconds),
      sortOrder: Number(roomForm.sortOrder) || 0,
      status: roomForm.status
    })
    ElMessage.success(`房间【${currentRoom.value.roomCode}】配置已保存`)
    roomDialogVisible.value = false
    await loadRooms()
  } finally {
    roomSubmitting.value = false
  }
}

function openPlayEditDialog(row: GameLotteryPlayConfigRecord): void {
  currentPlay.value = row
  playForm.playName = row.playName || ''
  playForm.odds = Number(row.odds)
  playForm.minBet = Number(row.minBet)
  playForm.maxBet = Number(row.maxBet)
  playForm.periodMaxBet = Number(row.periodMaxBet ?? 200000)
  playForm.sortOrder = Number(row.sortOrder ?? 0)
  playForm.status = row.status ?? 1
  playDialogVisible.value = true
  playFormRef.value?.clearValidate()
}

async function submitPlayEdit(): Promise<void> {
  if (!playFormRef.value || !currentPlay.value) return
  const valid = await playFormRef.value.validate().catch(() => false)
  if (!valid) return

  playSubmitting.value = true
  try {
    await updateLotteryPlay(currentPlay.value.id, {
      playName: playForm.playName.trim(),
      odds: Number(playForm.odds),
      minBet: Number(playForm.minBet),
      maxBet: Number(playForm.maxBet),
      periodMaxBet: Number(playForm.periodMaxBet),
      sortOrder: Number(playForm.sortOrder) || 0,
      status: playForm.status
    })
    ElMessage.success(`玩法【${currentPlay.value.playCode}】赔率与限红已保存`)
    playDialogVisible.value = false
    await loadPlays()
  } finally {
    playSubmitting.value = false
  }
}

onMounted(() => {
  void Promise.all([loadRooms(), loadPlays()])
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="彩票房间配置" name="rooms">
        <div class="search-bar">
          <el-select v-model="roomQuery.gameKind" placeholder="全部彩种" clearable style="width: 160px">
            <el-option
              v-for="item in GAME_KIND_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-select v-model="roomQuery.status" placeholder="全部状态" clearable style="width: 140px">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleRoomSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleRoomReset">重置</el-button>
        </div>

        <el-table v-loading="roomLoading" :data="roomData" border stripe>
          <el-table-column prop="sortOrder" label="排序" width="80" align="center">
            <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="彩种" width="120">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ formatGameKindLabel(row.gameKind) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="roomCode" label="房间编码" width="120" />
          <el-table-column prop="roomName" label="房间名称" min-width="160">
            <template #default="{ row }">{{ row.roomName || '-' }}</template>
          </el-table-column>
          <el-table-column label="每期时长(秒)" width="125" align="center">
            <template #default="{ row }">{{ row.intervalSeconds ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="封盘提前(秒)" width="125" align="center">
            <template #default="{ row }">
              <span class="amount-neutral">{{ row.closeBeforeSeconds }}s</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="row.status === 1"
                :loading="statusSwitchingIds.has(row.id)"
                inline-prompt
                active-text="启用"
                inactive-text="停用"
                @change="(val: string | number | boolean) => handleQuickStatusChange(row, Boolean(val))"
              />
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'game:play:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openRoomEditDialog(row)"
              >
                编辑
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="玩法赔率与限红配置" name="plays">
        <div class="search-bar toolbar-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-select v-model="playQuery.gameKind" placeholder="全部彩种" clearable style="width: 160px">
              <el-option
                v-for="item in GAME_KIND_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-select v-model="playQuery.status" placeholder="全部状态" clearable style="width: 140px">
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
            <el-button type="primary" :icon="Search" @click="handlePlaySearch">查询</el-button>
            <el-button :icon="Refresh" @click="handlePlayReset">重置</el-button>
          </div>
          <div class="flex items-center gap-2">
            <el-button
              v-perm="'game:play:save'"
              type="warning"
              plain
              :icon="Operation"
              :disabled="selectedPlays.length === 0"
              @click="openBatchDialog"
            >
              批量调整限红/启停{{ selectedPlays.length > 0 ? ` (${selectedPlays.length})` : '' }}
            </el-button>
            <el-button
              v-perm="'game:play:save'"
              type="primary"
              plain
              :icon="Connection"
              :loading="syncingKind"
              @click="handleSyncWinGoToTrx"
            >
              一键同步 WinGo -> TrxWinGo
            </el-button>
          </div>
        </div>

        <el-table
          v-loading="playLoading"
          :data="playData"
          border
          stripe
          @selection-change="handlePlaySelectionChange"
        >
          <el-table-column type="selection" width="48" align="center" />
          <el-table-column prop="sortOrder" label="排序" width="80" align="center">
            <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="彩种" width="120">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ formatGameKindLabel(row.gameKind) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="playCode" label="玩法编码" min-width="130" />
          <el-table-column prop="betOption" label="投注选项" min-width="130">
            <template #default="{ row }">
              <el-tag v-if="row.betOption" size="small" type="info" effect="plain">
                {{ row.betOption }}
              </el-tag>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column prop="playName" label="玩法名称" min-width="150">
            <template #default="{ row }">{{ row.playName || '-' }}</template>
          </el-table-column>
          <el-table-column label="赔率 (Odds)" width="120" align="right">
            <template #default="{ row }">
              <span class="amount-positive">{{ row.odds }}</span>
            </template>
          </el-table-column>
          <el-table-column label="单注最小金额" width="130" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ row.minBet }}</span>
            </template>
          </el-table-column>
          <el-table-column label="单注最大金额" width="130" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ row.maxBet }}</span>
            </template>
          </el-table-column>
          <el-table-column label="单期累计限红" width="140" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ row.periodMaxBet ?? '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-switch
                :model-value="row.status === 1"
                :loading="statusSwitchingIds.has(row.id)"
                inline-prompt
                active-text="启用"
                inactive-text="停用"
                @change="(val: string | number | boolean) => handleQuickStatusChange(row, Boolean(val))"
              />
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'game:play:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openPlayEditDialog(row)"
              >
                编辑
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 编辑彩票房间弹窗 -->
    <el-dialog v-model="roomDialogVisible" title="编辑彩票房间配置" width="460px" destroy-on-close>
      <el-form ref="roomFormRef" :model="roomForm" :rules="roomRules" label-width="112px">
        <el-form-item label="彩种 / 房间">
          <span>{{ formatGameKindLabel(currentRoom?.gameKind) }} / {{ currentRoom?.roomCode }}</span>
        </el-form-item>
        <el-form-item label="房间名称" prop="roomName">
          <el-input v-model="roomForm.roomName" placeholder="请输入房间名称" clearable />
        </el-form-item>
        <el-form-item label="封盘提前秒数" prop="closeBeforeSeconds">
          <el-input-number
            v-model="roomForm.closeBeforeSeconds"
            :min="1"
            :max="300"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="roomForm.sortOrder" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="启停状态" prop="status">
          <el-radio-group v-model="roomForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roomDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="roomSubmitting" @click="submitRoomEdit">
          保存修改
        </el-button>
      </template>
    </el-dialog>

    <!-- 编辑玩法赔率与限红弹窗 -->
    <el-dialog v-model="playDialogVisible" title="编辑玩法赔率与限红" width="520px" destroy-on-close>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        style="margin-bottom: 14px"
        title="限红与返奖参考：单注最小金额 ≤ 单注最大金额 ≤ 单期累计限红；大小单双常规赔率约 1.98（返奖率 ~99%），数字直选约 9.00。"
      />
      <el-form ref="playFormRef" :model="playForm" :rules="playRules" label-width="112px">
        <el-form-item label="彩种 / 玩法">
          <span>
            {{ formatGameKindLabel(currentPlay?.gameKind) }} / {{ currentPlay?.playCode }}
            <template v-if="currentPlay?.betOption"> / {{ currentPlay.betOption }}</template>
          </span>
        </el-form-item>
        <el-form-item label="玩法名称" prop="playName">
          <el-input v-model="playForm.playName" placeholder="请输入玩法名称" clearable />
        </el-form-item>
        <el-form-item label="赔率 (Odds)" prop="odds">
          <el-input-number
            v-model="playForm.odds"
            :min="1.01"
            :max="9999"
            :precision="4"
            :step="0.1"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="单注最小金额" prop="minBet">
          <el-input-number
            v-model="playForm.minBet"
            :min="1"
            :precision="2"
            :step="1"
            style="width: 100%"
            @change="revalidatePlayLimits"
          />
        </el-form-item>
        <el-form-item label="单注最大金额" prop="maxBet">
          <el-input-number
            v-model="playForm.maxBet"
            :min="1"
            :precision="2"
            :step="100"
            style="width: 100%"
            @change="revalidatePlayLimits"
          />
        </el-form-item>
        <el-form-item label="单期累计限红" prop="periodMaxBet">
          <el-input-number
            v-model="playForm.periodMaxBet"
            :min="1"
            :precision="2"
            :step="1000"
            style="width: 100%"
            @change="revalidatePlayLimits"
          />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="playForm.sortOrder" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="启停状态" prop="status">
          <el-radio-group v-model="playForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="playDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="playSubmitting" @click="submitPlayEdit">
          保存修改
        </el-button>
      </template>
    </el-dialog>

    <!-- 批量调整限红与启停弹窗 -->
    <el-dialog v-model="batchDialogVisible" title="批量调整限红 / 启停" width="520px" destroy-on-close>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        style="margin-bottom: 14px"
        :title="`已勾选 ${selectedPlays.length} 条玩法。限红规则：单注最小金额 ≤ 单注最大金额 ≤ 单期累计限红。`"
      />
      <el-form ref="batchFormRef" :model="batchForm" :rules="batchRules" label-width="118px">
        <el-form-item label="调整限红配置">
          <el-switch v-model="batchForm.updateLimits" active-text="统一覆盖限红" inactive-text="保持原限红" />
        </el-form-item>
        <template v-if="batchForm.updateLimits">
          <el-form-item label="单注最小金额" prop="minBet">
            <el-input-number
              v-model="batchForm.minBet"
              :min="1"
              :precision="2"
              :step="1"
              style="width: 100%"
              @change="revalidateBatchLimits"
            />
          </el-form-item>
          <el-form-item label="单注最大金额" prop="maxBet">
            <el-input-number
              v-model="batchForm.maxBet"
              :min="1"
              :precision="2"
              :step="100"
              style="width: 100%"
              @change="revalidateBatchLimits"
            />
          </el-form-item>
          <el-form-item label="单期累计限红" prop="periodMaxBet">
            <el-input-number
              v-model="batchForm.periodMaxBet"
              :min="1"
              :precision="2"
              :step="1000"
              style="width: 100%"
              @change="revalidateBatchLimits"
            />
          </el-form-item>
        </template>
        <el-form-item label="启停状态">
          <el-radio-group v-model="batchForm.statusAction">
            <el-radio value="keep">保持原状</el-radio>
            <el-radio :value="1">批量启用</el-radio>
            <el-radio :value="0">批量停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="batchSubmitting" @click="submitBatchUpdate">
          确认批量提交
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar-between {
  justify-content: space-between;
  align-items: center;
}
</style>
