import axios from 'axios'
import { http } from '@/utils/http'
import { getAccessToken } from '@/utils/token'
import type {
  AdvancedReportResponse,
  AgentReportRecord,
  CohortRetentionRecord,
  DailyReportRecord,
  DashboardReport,
  FinanceAnalyticsQuery,
  FirstWithdrawReportRecord,
  GameReportRecord,
  LoginActiveDailyRecord,
  LoginActiveResponse,
  LtvLifecycleRecord,
  PageQuery,
  PageResult,
  PendingCountsVO,
  RewardOverviewReportRecord,
  SafeDailyReportRecord,
  TrialRoiRecord,
  WithdrawTurnoverReportRecord
} from '@/types/api'

export interface CohortReportQuery {
  days?: number
  channelCode?: string
}

export interface DailyReportQuery {
  startDate: string
  endDate: string
  excludeTest?: boolean
}

export interface AgentReportQuery extends PageQuery {
  account?: string
}

export interface GameReportQuery {
  startDate?: string
  endDate?: string
  gameType?: string
  excludeTest?: boolean
}

/**
 * 获取首页仪表盘今日与累计 KPI 概览
 */
export function fetchDashboardReport(): Promise<DashboardReport> {
  return http.get<DashboardReport>('/admin/report/dashboard')
}

/**
 * 轻量实时待办角标计数（轮询使用，静默降级不弹窗）
 */
export function fetchPendingCounts(): Promise<PendingCountsVO> {
  return http.get<PendingCountsVO>('/admin/dashboard/pending-counts', {
    silentError: true
  })
}

/**
 * 获取运营日报表（按日聚合，跨度 <= 90 天）
 */
export function fetchDailyReport(
  params: DailyReportQuery
): Promise<DailyReportRecord[] | PageResult<DailyReportRecord>> {
  return http.get<DailyReportRecord[] | PageResult<DailyReportRecord>>('/admin/report/daily', {
    params
  })
}

/**
 * 分页获取代理业绩报表
 */
export function fetchAgentReport(params: AgentReportQuery): Promise<PageResult<AgentReportRecord>> {
  return http.get<PageResult<AgentReportRecord>>('/admin/report/agent', { params })
}

/**
 * 获取多维分析报表（首/二/三充转化、留存概览、保险箱存取与结息日报）
 */
export function fetchAdvancedReport(days = 7): Promise<AdvancedReportResponse> {
  return http.get<AdvancedReportResponse>('/admin/reports/advanced', {
    params: { days }
  })
}

/**
 * 获取 Cohort 留存矩阵分析报表
 */
export function fetchCohortReport(
  params?: CohortReportQuery
): Promise<CohortRetentionRecord[] | PageResult<CohortRetentionRecord>> {
  return http.get<CohortRetentionRecord[] | PageResult<CohortRetentionRecord>>(
    '/admin/report/cohort',
    { params }
  )
}

/**
 * 获取按彩种/厂商汇总的游戏盈亏报表
 */
export function fetchGameReport(
  params?: GameReportQuery
): Promise<GameReportRecord[] | PageResult<GameReportRecord>> {
  return http.get<GameReportRecord[] | PageResult<GameReportRecord>>('/admin/reports/game', {
    params
  })
}

/**
 * 导出游戏盈亏报表 CSV（携带鉴权 Token 获取二进制流）
 */
export async function exportGameReportCsv(params?: GameReportQuery): Promise<Blob> {
  const token = getAccessToken()
  const baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1'
  const response = await axios.get<Blob>(`${baseURL}/admin/reports/game/export`, {
    params,
    responseType: 'blob',
    timeout: 30000,
    headers: token ? { Authorization: `Bearer ${token}` } : undefined
  })
  return response.data
}

/**
 * ==================== Spec 44：财务专项报表 & 多维分析扩展 ====================
 */

export interface ExtendedAnalyticsQuery extends FinanceAnalyticsQuery {
  days?: number
  channelCode?: string
}

/**
 * 获取首提报表（每日首提人数、首提总额、首提占比）
 */
export function fetchFirstWithdrawReport(
  params?: FinanceAnalyticsQuery
): Promise<FirstWithdrawReportRecord[] | PageResult<FirstWithdrawReportRecord>> {
  return http.get<FirstWithdrawReportRecord[] | PageResult<FirstWithdrawReportRecord>>(
    '/admin/report/first-withdraw',
    { params }
  )
}

/**
 * 获取每日提现与打码报表
 */
export function fetchWithdrawTurnoverReport(
  params?: FinanceAnalyticsQuery
): Promise<WithdrawTurnoverReportRecord[] | PageResult<WithdrawTurnoverReportRecord>> {
  return http.get<WithdrawTurnoverReportRecord[] | PageResult<WithdrawTurnoverReportRecord>>(
    '/admin/report/withdraw-turnover',
    { params }
  )
}

/**
 * 获取系统赠送成本总览报表
 */
export function fetchRewardOverviewReport(
  params?: FinanceAnalyticsQuery
): Promise<RewardOverviewReportRecord[] | PageResult<RewardOverviewReportRecord>> {
  return http.get<RewardOverviewReportRecord[] | PageResult<RewardOverviewReportRecord>>(
    '/admin/report/reward-overview',
    { params }
  )
}

/**
 * 获取保险箱日报
 */
export function fetchSafeDailyReport(
  params?: FinanceAnalyticsQuery
): Promise<SafeDailyReportRecord[] | PageResult<SafeDailyReportRecord>> {
  return http.get<SafeDailyReportRecord[] | PageResult<SafeDailyReportRecord>>(
    '/admin/report/safe-daily',
    { params }
  )
}

/**
 * 获取会员 LTV 生命周期报表
 */
export function fetchLtvLifecycleReport(
  params?: ExtendedAnalyticsQuery
): Promise<LtvLifecycleRecord[] | PageResult<LtvLifecycleRecord>> {
  return http.get<LtvLifecycleRecord[] | PageResult<LtvLifecycleRecord>>(
    '/admin/report/ltv-lifecycle',
    { params }
  )
}

/**
 * 获取试玩转化与 ROI 测算报表
 */
export function fetchTrialRoiReport(
  params?: ExtendedAnalyticsQuery
): Promise<TrialRoiRecord[] | PageResult<TrialRoiRecord>> {
  return http.get<TrialRoiRecord[] | PageResult<TrialRoiRecord>>(
    '/admin/report/trial-roi',
    { params }
  )
}

/**
 * 获取登录活跃与同号排查报表
 */
export function fetchLoginActiveReport(
  params?: ExtendedAnalyticsQuery
): Promise<LoginActiveResponse | LoginActiveDailyRecord[] | PageResult<LoginActiveDailyRecord>> {
  return http.get<
    LoginActiveResponse | LoginActiveDailyRecord[] | PageResult<LoginActiveDailyRecord>
  >('/admin/report/login-active', { params })
}
