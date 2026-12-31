import { http } from '@/utils/http'
import type {
  AgentMentorConfig,
  AuditReplenishmentParams,
  BatchActionResultVO,
  CreateNoticeParams,
  CreateReplenishmentParams,
  CreateSiteMessageParams,
  DomainHealthCheckResult,
  LegalDocumentRecord,
  OpsAppDownloadRecord,
  OpsBannerRecord,
  OpsChannelRecord,
  OpsCustomerServiceRecord,
  OpsDomainPoolRecord,
  OpsFeedbackRecord,
  OpsFeedbackStatus,
  OpsHelpArticleRecord,
  OpsLandingPageRecord,
  OpsReplenishmentRecord,
  OpsSharePosterRecord,
  OpsSitePartnerRecord,
  OpsWorkOrderConfigRecord,
  PageQuery,
  PageResult,
  PromoFunnelRecord,
  ReplenishmentSummary,
  ReplyFeedbackParams,
  ReplyWorkOrderParams,
  SaveHelpArticleParams,
  SaveLegalDocumentParams,
  SaveOpsAppDownloadParams,
  SaveOpsBannerParams,
  SaveOpsChannelParams,
  SaveOpsCustomerServiceParams,
  SaveOpsDomainParams,
  SaveOpsLandingPageParams,
  SaveOpsPosterParams,
  SaveOpsSitePartnerParams,
  SaveWorkOrderConfigParams,
  SiteMessageRecord,
  SysNoticeRecord,
  UpdateNoticeStatusParams,
  WorkOrderRecord
} from '@/types/api'

export interface NoticeQuery extends PageQuery {
  title?: string
  status?: number | ''
}

export interface MessageQuery extends PageQuery {
  title?: string
  account?: string
  userId?: string | number
}

export interface WorkOrderQuery extends PageQuery {
  orderNo?: string
  account?: string
  status?: number | ''
}

export interface OpsBannerQuery {
  title?: string
  status?: number | ''
}

export interface OpsPosterQuery {
  title?: string
  status?: number | ''
}

/**
 * 分页查询站点公告列表
 */
export function fetchNotices(
  params: NoticeQuery
): Promise<PageResult<SysNoticeRecord> | SysNoticeRecord[]> {
  return http.get<PageResult<SysNoticeRecord> | SysNoticeRecord[]>('/admin/ops/notices', {
    params
  })
}

/**
 * 新建站点公告
 */
export function createNotice(data: CreateNoticeParams): Promise<SysNoticeRecord | void> {
  return http.post<SysNoticeRecord | void, CreateNoticeParams>('/admin/ops/notices', data, {
    noMutationReplay: true
  })
}

/**
 * 更新站点公告
 */
export function updateNotice(id: string | number, data: CreateNoticeParams): Promise<void> {
  return http.put<void, CreateNoticeParams>(`/admin/ops/notices/${id}`, data, {
    noMutationReplay: true
  })
}

/**
 * 切换站点公告启用/停用状态
 */
export function updateNoticeStatus(
  id: string | number,
  status: number
): Promise<void> {
  return http.post<void, UpdateNoticeStatusParams>(
    `/admin/ops/notices/${id}/status`,
    { status },
    { noMutationReplay: true }
  )
}

/**
 * 分页查询站内信列表
 */
export function fetchMessages(
  params: MessageQuery
): Promise<PageResult<SiteMessageRecord> | SiteMessageRecord[]> {
  return http.get<PageResult<SiteMessageRecord> | SiteMessageRecord[]>('/admin/ops/messages', {
    params
  })
}

/**
 * 发送站内信（全员群发或指定会员账号）
 */
export function sendMessage(data: CreateSiteMessageParams): Promise<SiteMessageRecord | void> {
  return http.post<SiteMessageRecord | void, CreateSiteMessageParams>(
    '/admin/ops/messages',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 分页查询自助工单列表
 */
export function fetchWorkOrders(
  params: WorkOrderQuery
): Promise<PageResult<WorkOrderRecord> | WorkOrderRecord[]> {
  return http.get<PageResult<WorkOrderRecord> | WorkOrderRecord[]>('/admin/ops/work-orders', {
    params
  })
}

/**
 * 客服回复工单
 */
export function replyWorkOrder(
  id: string | number,
  data: ReplyWorkOrderParams
): Promise<void> {
  return http.post<void, ReplyWorkOrderParams>(`/admin/ops/work-orders/${id}/reply`, data, {
    noMutationReplay: true
  })
}

/**
 * 查询轮播图列表（兼容数组与分页响应）
 */
export function fetchOpsBanners(
  params?: OpsBannerQuery
): Promise<OpsBannerRecord[] | PageResult<OpsBannerRecord>> {
  return http.get<OpsBannerRecord[] | PageResult<OpsBannerRecord>>('/admin/ops/banners', {
    params
  })
}

/**
 * 新增轮播图
 */
export function createOpsBanner(data: SaveOpsBannerParams): Promise<OpsBannerRecord | void> {
  return http.post<OpsBannerRecord | void, SaveOpsBannerParams>('/admin/ops/banners', data, {
    noMutationReplay: true
  })
}

/**
 * 更新轮播图
 */
export function updateOpsBanner(
  id: string | number,
  data: SaveOpsBannerParams
): Promise<void> {
  return http.put<void, SaveOpsBannerParams>(`/admin/ops/banners/${id}`, data, {
    noMutationReplay: true
  })
}

/**
 * 删除轮播图
 */
export function deleteOpsBanner(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/banners/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 查询推广海报列表（兼容数组与分页响应）
 */
export function fetchOpsPosters(
  params?: OpsPosterQuery
): Promise<OpsSharePosterRecord[] | PageResult<OpsSharePosterRecord>> {
  return http.get<OpsSharePosterRecord[] | PageResult<OpsSharePosterRecord>>('/admin/ops/posters', {
    params
  })
}

/**
 * 新增或更新推广海报
 */
export function saveOpsPoster(data: SaveOpsPosterParams): Promise<OpsSharePosterRecord | void> {
  return http.post<OpsSharePosterRecord | void, SaveOpsPosterParams>('/admin/ops/posters', data, {
    noMutationReplay: true
  })
}

/**
 * 删除推广海报
 */
export function deleteOpsPoster(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/posters/${id}`, {
    noMutationReplay: true
  })
}

export interface HelpArticleQuery {
  category?: string
  title?: string
}

/**
 * 查询帮助中心文章列表
 */
export function fetchHelpArticles(
  params?: HelpArticleQuery
): Promise<OpsHelpArticleRecord[] | PageResult<OpsHelpArticleRecord>> {
  return http.get<OpsHelpArticleRecord[] | PageResult<OpsHelpArticleRecord>>(
    '/admin/ops/help-articles',
    { params }
  )
}

/**
 * 新增或更新帮助中心文章
 */
export function saveHelpArticle(
  data: SaveHelpArticleParams
): Promise<OpsHelpArticleRecord | void> {
  return http.post<OpsHelpArticleRecord | void, SaveHelpArticleParams>(
    '/admin/ops/help-articles',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除帮助中心文章
 */
export function deleteHelpArticle(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/help-articles/${id}`, {
    noMutationReplay: true
  })
}

export interface FeedbackQuery {
  username?: string
  status?: OpsFeedbackStatus | ''
}

/**
 * 查询意见反馈列表（全量）
 */
export function fetchFeedbacks(
  params?: FeedbackQuery
): Promise<PageResult<OpsFeedbackRecord> | OpsFeedbackRecord[]> {
  return http.get<PageResult<OpsFeedbackRecord> | OpsFeedbackRecord[]>(
    '/admin/ops/feedbacks',
    { params }
  )
}

/**
 * 回复意见反馈
 */
export function replyFeedback(
  id: string | number,
  data: ReplyFeedbackParams
): Promise<void> {
  return http.post<void, ReplyFeedbackParams>(`/admin/ops/feedbacks/${id}/reply`, data, {
    noMutationReplay: true
  })
}

export interface OpsChannelQuery {
  channelCode?: string
  channelName?: string
  keyword?: string
  status?: number | ''
}

/**
 * 查询推广渠道归因与 ROI 列表（全量，兼容数组与分页响应）
 */
export function fetchOpsChannels(
  params?: OpsChannelQuery
): Promise<OpsChannelRecord[] | PageResult<OpsChannelRecord>> {
  return http.get<OpsChannelRecord[] | PageResult<OpsChannelRecord>>('/admin/ops/channels', {
    params
  })
}

/**
 * 新增或更新推广渠道
 */
export function saveOpsChannel(data: SaveOpsChannelParams): Promise<OpsChannelRecord | void> {
  return http.post<OpsChannelRecord | void, SaveOpsChannelParams>('/admin/ops/channels', data, {
    noMutationReplay: true
  })
}

/**
 * 删除推广渠道
 */
export function deleteOpsChannel(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/channels/${id}`, {
    noMutationReplay: true
  })
}

export interface OpsCustomerServiceQuery {
  groupName?: string
  channelType?: string
  status?: number | ''
}

/**
 * 查询多客服分流配置列表
 */
export function fetchCustomerServices(
  params?: OpsCustomerServiceQuery
): Promise<OpsCustomerServiceRecord[] | PageResult<OpsCustomerServiceRecord>> {
  return http.get<OpsCustomerServiceRecord[] | PageResult<OpsCustomerServiceRecord>>(
    '/admin/ops/customer-services',
    { params }
  )
}

/**
 * 新增或更新多客服分流配置
 */
export function saveCustomerService(
  data: SaveOpsCustomerServiceParams
): Promise<OpsCustomerServiceRecord | void> {
  return http.post<OpsCustomerServiceRecord | void, SaveOpsCustomerServiceParams>(
    '/admin/ops/customer-services',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除多客服分流配置
 */
export function deleteCustomerService(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/customer-services/${id}`, {
    noMutationReplay: true
  })
}

export interface ReplenishmentQuery extends PageQuery {
  utrNo?: string
  account?: string
  status?: string
}

export interface ReplenishmentPageResponse extends PageResult<OpsReplenishmentRecord> {
  summary?: ReplenishmentSummary
  pendingCount?: number
  approvedAmount?: string | number
  approvedTotalAmount?: string | number
  todayCount?: number
}

/**
 * 分页查询 UTR 掉单补单记录
 */
export function fetchReplenishments(
  params: ReplenishmentQuery
): Promise<ReplenishmentPageResponse | OpsReplenishmentRecord[]> {
  return http.get<ReplenishmentPageResponse | OpsReplenishmentRecord[]>(
    '/admin/ops/replenishments',
    { params }
  )
}

/**
 * 新建 UTR 掉单补单申请
 */
export function createReplenishment(
  data: CreateReplenishmentParams
): Promise<OpsReplenishmentRecord | void> {
  return http.post<OpsReplenishmentRecord | void, CreateReplenishmentParams>(
    '/admin/ops/replenishments',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 审核 UTR 掉单补单申请
 */
export function auditReplenishment(
  id: string | number,
  data: AuditReplenishmentParams
): Promise<void> {
  return http.post<void, AuditReplenishmentParams>(
    `/admin/ops/replenishments/${id}/audit`,
    data,
    { noMutationReplay: true }
  )
}

export interface WorkOrderConfigQuery {
  keyword?: string
  status?: number | ''
}

/**
 * 查询工单分类与 SLA 配置列表
 */
export function fetchWorkOrderConfigs(
  params?: WorkOrderConfigQuery
): Promise<OpsWorkOrderConfigRecord[] | PageResult<OpsWorkOrderConfigRecord>> {
  return http.get<OpsWorkOrderConfigRecord[] | PageResult<OpsWorkOrderConfigRecord>>(
    '/admin/ops/work-order-configs',
    { params }
  )
}

/**
 * 新增或更新工单分类与 SLA 配置
 */
export function saveWorkOrderConfig(
  data: SaveWorkOrderConfigParams
): Promise<OpsWorkOrderConfigRecord | void> {
  return http.post<OpsWorkOrderConfigRecord | void, SaveWorkOrderConfigParams>(
    '/admin/ops/work-order-configs',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除工单分类与 SLA 配置
 */
export function deleteWorkOrderConfig(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/work-order-configs/${id}`, {
    noMutationReplay: true
  })
}

/**
 * ==================== Spec 46：多域名防封池与渠道 APK 分包 ====================
 */

export interface OpsDomainQuery {
  domainType?: string
  status?: string
  channelCode?: string
  keyword?: string
}

export interface OpsAppDownloadQuery {
  channelCode?: string
  platform?: string
  status?: number | ''
}

export interface PromoFunnelQuery {
  startDate?: string
  endDate?: string
  channelCode?: string
}

/**
 * 查询多域名防封池列表
 */
export function fetchOpsDomains(
  params?: OpsDomainQuery
): Promise<OpsDomainPoolRecord[] | PageResult<OpsDomainPoolRecord>> {
  return http.get<OpsDomainPoolRecord[] | PageResult<OpsDomainPoolRecord>>(
    '/admin/ops/domains',
    { params }
  )
}

/**
 * 新增或更新防封域名
 */
export function saveOpsDomain(
  data: SaveOpsDomainParams
): Promise<OpsDomainPoolRecord | void> {
  return http.post<OpsDomainPoolRecord | void, SaveOpsDomainParams>(
    '/admin/ops/domains',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除防封域名
 */
export function deleteOpsDomain(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/domains/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 一键设为主域名
 */
export function setPrimaryOpsDomain(id: string | number): Promise<void> {
  return http.post<void>(`/admin/ops/domains/${id}/switch-primary`, undefined, {
    noMutationReplay: true
  })
}

/**
 * 域名健康检测
 */
export function checkOpsDomainHealth(id: string | number): Promise<DomainHealthCheckResult> {
  return http.post<DomainHealthCheckResult>(`/admin/ops/domains/${id}/check`, undefined, {
    noMutationReplay: true
  })
}

/**
 * 查询渠道 APK 下载分包列表
 */
export function fetchOpsAppDownloads(
  params?: OpsAppDownloadQuery
): Promise<OpsAppDownloadRecord[] | PageResult<OpsAppDownloadRecord>> {
  return http.get<OpsAppDownloadRecord[] | PageResult<OpsAppDownloadRecord>>(
    '/admin/ops/app-downloads',
    { params }
  )
}

/**
 * 新增或更新渠道 APK 分包
 */
export function saveOpsAppDownload(
  data: SaveOpsAppDownloadParams
): Promise<OpsAppDownloadRecord | void> {
  return http.post<OpsAppDownloadRecord | void, SaveOpsAppDownloadParams>(
    '/admin/ops/app-downloads',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除渠道 APK 分包
 */
export function deleteOpsAppDownload(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/app-downloads/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 查询推广效果转化漏斗报表
 */
export function fetchPromoFunnelReport(
  params?: PromoFunnelQuery
): Promise<PromoFunnelRecord[] | PageResult<PromoFunnelRecord>> {
  return http.get<PromoFunnelRecord[] | PageResult<PromoFunnelRecord>>(
    '/admin/ops/promotion-effect',
    { params }
  )
}

/**
 * ==================== Spec 47：落地页模板与首页合作伙伴徽标 ====================
 */

export interface OpsLandingPageQuery {
  pageCode?: string
  templateType?: string
  channelCode?: string
  status?: number | ''
}

export interface OpsSitePartnerQuery {
  name?: string
  status?: number | ''
}

/**
 * 查询落地页模板列表
 */
export function fetchOpsLandingPages(
  params?: OpsLandingPageQuery
): Promise<OpsLandingPageRecord[] | PageResult<OpsLandingPageRecord>> {
  return http.get<OpsLandingPageRecord[] | PageResult<OpsLandingPageRecord>>(
    '/admin/ops/landing-pages',
    { params }
  )
}

/**
 * 新增或更新落地页模板
 */
export function saveOpsLandingPage(
  data: SaveOpsLandingPageParams
): Promise<OpsLandingPageRecord | void> {
  return http.post<OpsLandingPageRecord | void, SaveOpsLandingPageParams>(
    '/admin/ops/landing-pages',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除落地页模板
 */
export function deleteOpsLandingPage(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/landing-pages/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 查询首页合作伙伴徽标列表
 */
export function fetchOpsSitePartners(
  params?: OpsSitePartnerQuery
): Promise<OpsSitePartnerRecord[] | PageResult<OpsSitePartnerRecord>> {
  return http.get<OpsSitePartnerRecord[] | PageResult<OpsSitePartnerRecord>>(
    '/admin/ops/site-partners',
    { params }
  )
}

/**
 * 新增或更新首页合作伙伴徽标
 */
export function saveOpsSitePartner(
  data: SaveOpsSitePartnerParams
): Promise<OpsSitePartnerRecord | void> {
  return http.post<OpsSitePartnerRecord | void, SaveOpsSitePartnerParams>(
    '/admin/ops/site-partners',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除首页合作伙伴徽标
 */
export function deleteOpsSitePartner(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/ops/site-partners/${id}`, {
    noMutationReplay: true
  })
}

export interface BatchAuditReplenishmentParams {
  ids: Array<string | number>
  action: 'APPROVE' | 'REJECT'
  auditRemark?: string
}

/**
 * 批量审核 UTR 掉单补单
 */
export function batchAuditReplenishments(
  data: BatchAuditReplenishmentParams
): Promise<BatchActionResultVO> {
  return http.post<BatchActionResultVO, BatchAuditReplenishmentParams>(
    '/admin/ops/replenishments/batch-audit',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 查询代理专属导师/客服入口配置
 */
export function fetchAgentMentorConfig(): Promise<AgentMentorConfig> {
  return http.get<AgentMentorConfig>('/admin/ops/agent-mentor-config')
}

/**
 * 更新代理专属导师/客服入口配置
 */
export function updateAgentMentorConfig(
  data: AgentMentorConfig
): Promise<AgentMentorConfig | void> {
  return http.put<AgentMentorConfig | void, AgentMentorConfig>(
    '/admin/ops/agent-mentor-config',
    data,
    { noMutationReplay: true }
  )
}

/**
 * ==================== Spec 53：动态多语言法律协议管理 ====================
 */

export interface LegalDocQuery {
  docType?: string
  locale?: string
}

/**
 * 查询动态法律协议列表
 */
export function fetchLegalDocs(
  params?: LegalDocQuery
): Promise<LegalDocumentRecord[] | PageResult<LegalDocumentRecord>> {
  return http.get<LegalDocumentRecord[] | PageResult<LegalDocumentRecord>>(
    '/admin/ops/legal-docs',
    { params }
  )
}

/**
 * 保存或发布动态法律协议
 */
export function saveLegalDoc(
  data: SaveLegalDocumentParams
): Promise<LegalDocumentRecord | void> {
  return http.put<LegalDocumentRecord | void, SaveLegalDocumentParams>(
    '/admin/ops/legal-docs',
    data,
    { noMutationReplay: true }
  )
}
