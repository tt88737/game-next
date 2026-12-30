<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { fetchLedgerPage, fetchRechargePage, fetchWithdrawPage } from '@/api/finance'
import { fetchMemberBankCards, fetchMemberPage } from '@/api/member'
import type {
  MemberBankCardRecord,
  MemberRecord,
  PageResult,
  RechargeOrder,
  WalletLedgerRecord,
  WithdrawOrder
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime, parseBankSnapshot } from '@/utils/format'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    userId?: string | number | null
    account?: string
  }>(),
  {
    userId: null,
    account: ''
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (val: boolean) => emit('update:modelValue', val)
})

const activeTab = ref<'bank-cards' | 'recharges' | 'withdraws' | 'ledgers'>('bank-cards')
const loading = ref(false)
const memberInfo = ref<MemberRecord | null>(null)
const bankCards = ref<MemberBankCardRecord[]>([])
const recharges = ref<RechargeOrder[]>([])
const withdraws = ref<WithdrawOrder[]>([])
const ledgers = ref<WalletLedgerRecord[]>([])

function unwrapArray<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

const BIZ_TYPE_LABEL_MAP: Record<string, string> = {
  RECHARGE: '充值入账',
  WITHDRAW: '提现扣款',
  WITHDRAW_REFUND: '提现退回',
  GAME_BET: '游戏下注',
  GAME_WIN: '游戏中奖',
  GAME_CANCEL: '游戏撤单',
  SAFE_IN: '转入保险箱',
  SAFE_OUT: '保险箱转出',
  SAFE_INTEREST: '保险箱收益',
  MANUAL_ADD: '人工加款',
  MANUAL_SUB: '人工扣款',
  REBATE: '代理返佣',
  WASH: '洗码返水',
  VIP_REWARD: 'VIP 礼金',
  ACTIVITY_BONUS: '活动彩金',
  THIRD_TRANSFER_IN: '三方上分',
  THIRD_TRANSFER_OUT: '三方下分'
}

function bizTypeLabel(code?: string): string {
  if (!code) return '-'
  return BIZ_TYPE_LABEL_MAP[code.toUpperCase()] || code
}

function rechargeStatusMeta(status: number): { text: string; type: 'warning' | 'success' | 'danger' } {
  if (status === 0) return { text: '待确认', type: 'warning' }
  if (status === 1) return { text: '已入账', type: 'success' }
  return { text: '已驳回', type: 'danger' }
}

function withdrawStatusMeta(
  status: number
): { text: string; type: 'warning' | 'success' | 'danger' | 'primary' | 'info' } {
  if (status === 0) return { text: '待审核', type: 'warning' }
  if (status === 1) return { text: '已通过', type: 'success' }
  if (status === 2) return { text: '已驳回', type: 'danger' }
  if (status === 3) return { text: '出款中', type: 'primary' }
  if (status === 4) return { text: '出款成功', type: 'success' }
  if (status === 5) return { text: '出款失败', type: 'danger' }
  return { text: `状态(${status})`, type: 'info' }
}

function formatBankSummary(raw?: string): string {
  const snap = parseBankSnapshot(raw)
  if (!snap) return raw || '-'
  return [snap.bankName, snap.cardNo].filter(Boolean).join(' / ')
}

function resetData(): void {
  memberInfo.value = null
  bankCards.value = []
  recharges.value = []
  withdraws.value = []
  ledgers.value = []
}

async function loadAll(): Promise<void> {
  const uid = props.userId !== null && props.userId !== undefined && String(props.userId).trim() !== ''
    ? props.userId
    : null
  const acc = (props.account || '').trim()

  if (!uid && !acc) {
    resetData()
    return
  }

  loading.value = true
  try {
    let resolvedUserId = uid

    if (resolvedUserId) {
      const [memberRes, cardsRes, rechargeRes, withdrawRes, ledgerRes] = await Promise.allSettled([
        fetchMemberPage({ pageNo: 1, pageSize: 1, userId: resolvedUserId }),
        fetchMemberBankCards(resolvedUserId),
        fetchRechargePage({ pageNo: 1, pageSize: 10, userId: String(resolvedUserId) }),
        fetchWithdrawPage({ pageNo: 1, pageSize: 10, userId: String(resolvedUserId) }),
        fetchLedgerPage({ pageNo: 1, pageSize: 10, userId: String(resolvedUserId) })
      ])

      if (memberRes.status === 'fulfilled') {
        const list = extractPageList(memberRes.value)
        memberInfo.value = list[0] ?? null
      } else {
        memberInfo.value = null
      }

      bankCards.value = cardsRes.status === 'fulfilled' ? unwrapArray(cardsRes.value) : []
      recharges.value = rechargeRes.status === 'fulfilled' ? extractPageList(rechargeRes.value) : []
      withdraws.value = withdrawRes.status === 'fulfilled' ? extractPageList(withdrawRes.value) : []
      ledgers.value = ledgerRes.status === 'fulfilled' ? extractPageList(ledgerRes.value) : []
    } else {
      const memberRes = await fetchMemberPage({ pageNo: 1, pageSize: 1, account: acc })
      const list = extractPageList(memberRes)
      memberInfo.value = list[0] ?? null
      resolvedUserId = memberInfo.value?.id ?? null

      if (!resolvedUserId) {
        bankCards.value = []
        recharges.value = []
        withdraws.value = []
        ledgers.value = []
        return
      }

      const [cardsRes, rechargeRes, withdrawRes, ledgerRes] = await Promise.allSettled([
        fetchMemberBankCards(resolvedUserId),
        fetchRechargePage({ pageNo: 1, pageSize: 10, userId: String(resolvedUserId) }),
        fetchWithdrawPage({ pageNo: 1, pageSize: 10, userId: String(resolvedUserId) }),
        fetchLedgerPage({ pageNo: 1, pageSize: 10, userId: String(resolvedUserId) })
      ])

      bankCards.value = cardsRes.status === 'fulfilled' ? unwrapArray(cardsRes.value) : []
      recharges.value = rechargeRes.status === 'fulfilled' ? extractPageList(rechargeRes.value) : []
      withdraws.value = withdrawRes.status === 'fulfilled' ? extractPageList(withdrawRes.value) : []
      ledgers.value = ledgerRes.status === 'fulfilled' ? extractPageList(ledgerRes.value) : []
    }
  } finally {
    loading.value = false
  }
}

watch(
  () => [props.modelValue, props.userId, props.account],
  ([isOpen]) => {
    if (isOpen) {
      activeTab.value = 'bank-cards'
      void loadAll()
    }
  }
)

const drawerTitle = computed(() => {
  const acc = memberInfo.value?.account || props.account
  const uid = memberInfo.value?.id ?? props.userId
  if (acc && uid) return `会员全景档案 - ${acc} (#${uid})`
  if (acc) return `会员全景档案 - ${acc}`
  if (uid) return `会员全景档案 - #${uid}`
  return '会员全景档案'
})
</script>

<template>
  <el-drawer v-model="visible" :title="drawerTitle" size="800px" destroy-on-close>
    <div v-loading="loading" class="space-y-4">
      <div class="flex items-center justify-between">
        <span class="text-sm font-semibold text-slate-700 dark:text-slate-200">基础资料与钱包概览</span>
        <el-button size="small" :icon="Refresh" :loading="loading" @click="loadAll">
          刷新档案
        </el-button>
      </div>

      <el-descriptions v-if="memberInfo" :column="3" border size="small">
        <el-descriptions-item label="会员 ID">{{ memberInfo.id }}</el-descriptions-item>
        <el-descriptions-item label="会员账号">{{ memberInfo.account }}</el-descriptions-item>
        <el-descriptions-item label="昵称">{{ memberInfo.nickname || '-' }}</el-descriptions-item>
        <el-descriptions-item label="所属分组">{{ memberInfo.groupName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="账号状态">
          <el-tag :type="memberInfo.status === 1 ? 'success' : 'danger'" size="small">
            {{ memberInfo.status === 1 ? '正常' : '冻结' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="账号属性">
          <el-tag :type="memberInfo.isTest === 1 ? 'warning' : 'info'" size="small">
            {{ memberInfo.isTest === 1 ? '测试号' : '正式号' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="可用余额">
          <span class="amount-positive">{{ formatAmount(memberInfo.balance, 2) }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="冻结余额">
          <span class="amount-neutral">{{ formatAmount(memberInfo.frozenBalance, 2) }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="所需打码量">
          {{ formatAmount(memberInfo.requiredTurnover, 2) }}
        </el-descriptions-item>
        <el-descriptions-item label="注册时间" :span="3">
          {{ formatDateTime(memberInfo.createTime) }}
        </el-descriptions-item>
      </el-descriptions>
      <el-empty v-else-if="!loading" description="未查询到该会员的基础信息" :image-size="60" />

      <el-tabs v-model="activeTab">
        <el-tab-pane :label="`已绑提现卡 (${bankCards.length})`" name="bank-cards">
          <el-table :data="bankCards" border stripe size="small">
            <template #empty><el-empty description="暂无已绑定提现账户" :image-size="50" /></template>
            <el-table-column label="类型" width="90" align="center">
              <template #default="{ row }">
                <el-tag size="small" type="info">{{ row.accountType || row.cardType || 'BANK' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="银行/渠道/网络" min-width="130">
              <template #default="{ row }">{{ row.bankName || row.network || '-' }}</template>
            </el-table-column>
            <el-table-column label="户名" min-width="110">
              <template #default="{ row }">{{ row.accountName || '-' }}</template>
            </el-table-column>
            <el-table-column label="卡号 / 地址" min-width="180" show-overflow-tooltip>
              <template #default="{ row }">{{ row.cardNo || row.accountNo || '-' }}</template>
            </el-table-column>
            <el-table-column label="绑定时间" width="155">
              <template #default="{ row }">{{ formatDateTime(row.createTime || row.createdAt) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane :label="`最近充值 (${recharges.length})`" name="recharges">
          <el-table :data="recharges" border stripe size="small">
            <template #empty><el-empty description="暂无充值记录" :image-size="50" /></template>
            <el-table-column prop="orderNo" label="充值单号" min-width="160" show-overflow-tooltip />
            <el-table-column prop="channelName" label="支付渠道" width="115" show-overflow-tooltip />
            <el-table-column label="充值金额" width="115" align="right">
              <template #default="{ row }">
                <span class="amount-positive">{{ formatAmount(row.amount, 2) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="85" align="center">
              <template #default="{ row }">
                <el-tag :type="rechargeStatusMeta(row.status).type" size="small">
                  {{ rechargeStatusMeta(row.status).text }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="申请时间" width="155">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane :label="`最近提现 (${withdraws.length})`" name="withdraws">
          <el-table :data="withdraws" border stripe size="small">
            <template #empty><el-empty description="暂无提现记录" :image-size="50" /></template>
            <el-table-column prop="orderNo" label="提现单号" min-width="160" show-overflow-tooltip />
            <el-table-column label="收款账户" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">{{ formatBankSummary(row.bankSnapshotJson) }}</template>
            </el-table-column>
            <el-table-column label="提现金额" width="115" align="right">
              <template #default="{ row }">
                <span class="amount-negative">{{ formatAmount(row.amount, 2) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="withdrawStatusMeta(row.status).type" size="small">
                  {{ withdrawStatusMeta(row.status).text }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="申请时间" width="155">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane :label="`最近账变 (${ledgers.length})`" name="ledgers">
          <el-table :data="ledgers" border stripe size="small">
            <template #empty><el-empty description="暂无账变流水" :image-size="50" /></template>
            <el-table-column label="业务类型" width="120" show-overflow-tooltip>
              <template #default="{ row }">{{ bizTypeLabel(row.bizType) }}</template>
            </el-table-column>
            <el-table-column label="变动金额" width="115" align="right">
              <template #default="{ row }">
                <span :class="Number(row.delta) >= 0 ? 'amount-positive' : 'amount-negative'">
                  {{ Number(row.delta) > 0 ? `+${formatAmount(row.delta, 2)}` : formatAmount(row.delta, 2) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="变动后余额" width="115" align="right">
              <template #default="{ row }">{{ formatAmount(row.balanceAfter, 2) }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="时间" width="155">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>
  </el-drawer>
</template>
