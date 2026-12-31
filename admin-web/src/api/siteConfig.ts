import { http } from '@/utils/http'

export type ThemePreset = 'black-gold' | 'emerald-light' | 'royal-blue' | 'crimson-vip'
export type CurrencyPosition = 'PREFIX' | 'SUFFIX'
export type RegisterMode = 'ALL' | 'PHONE_ONLY' | 'EMAIL_ONLY' | 'USERNAME_ONLY'
export type WithdrawTypeCode = 'BANK_CARD' | 'UPI' | 'PIX' | 'GCASH' | 'PAYMAYA' | 'USDT_TRC20'
export type StorageProviderType = 'LOCAL' | 'S3'

export interface SiteBrandConfig {
  siteName: string
  brandTagline: string
  siteLogoUrl: string
  siteFaviconUrl: string
  copyright: string
  pwaAppName: string
  pwaShortName: string
  pwaThemeColor: string
  pwaBgColor: string
  pwaIcon192Url: string
  pwaIcon512Url: string
}

export interface SiteCurrencyConfig {
  code: string
  symbol: string
  decimals: number
  position: CurrencyPosition
  quickRechargeAmounts: number[]
  quickBetAmounts: number[]
  usdtExchangeRate?: number
  usdtRateUpdatedAt?: string
}

export interface SiteThemeTokens {
  primaryColor?: string | null
  accentColor?: string | null
  cardRadius?: number | null
}

export interface SiteThemeConfig {
  preset: ThemePreset
  tokens: SiteThemeTokens
}

export interface SiteFeatureFlagsConfig {
  enableLottery: boolean
  enableThirdGames: boolean
  enableSafe: boolean
  enableMall: boolean
  enableChampionship: boolean
  enableAgentApply: boolean
  enablePwaBanner: boolean
  enableLiveChat: boolean
  registerMode: RegisterMode
  requireInviteCode: boolean
  enabledWithdrawTypes: WithdrawTypeCode[]
}

export interface SiteLocaleConfig {
  defaultLang: string
  enabledLangs: string[]
  timezone: string
  h5BaseUrl: string
}

export interface SiteStorageConfig {
  provider: StorageProviderType
  s3Endpoint: string
  s3Bucket: string
  s3Region: string
  s3AccessKey: string
  s3SecretKey?: string
  s3SecretKeyMasked?: string
  hasSecretKey?: boolean
  cdnBaseUrl: string
}

export interface SiteHomeSectionConfig {
  key: string
  title: string
  visible: boolean
  sortOrder: number
}

export interface SiteConfigBundle {
  brand: SiteBrandConfig
  currency: SiteCurrencyConfig
  theme: SiteThemeConfig
  features: SiteFeatureFlagsConfig
  locale?: SiteLocaleConfig
  storage?: SiteStorageConfig
  homeLayout?: SiteHomeSectionConfig[]
  serviceUrl: string
  apkDownloadUrl: string
  minWithdrawAmount: number
  withdrawFeeRate: number
  safeDailyRate: number
  checkinMinRecharge: number
  lotteryFeeRate: number
}

export interface SiteChecklistItem {
  code: string
  title: string
  completed: boolean
  hint: string
  route: string
}

export interface SiteSetupChecklist {
  completedCount: number
  totalCount: number
  progressPercent: number
  items: SiteChecklistItem[]
}

export interface PublicSiteBrandResp {
  siteName?: string
  brand?: Partial<SiteBrandConfig>
  currency?: Partial<SiteCurrencyConfig>
  theme?: Partial<SiteThemeConfig>
  locale?: Partial<SiteLocaleConfig>
}

export function getSiteConfig(): Promise<SiteConfigBundle> {
  return http.get<SiteConfigBundle>('/admin/system/site-config')
}

export function saveSiteConfig(payload: SiteConfigBundle): Promise<SiteConfigBundle> {
  return http.put<SiteConfigBundle>('/admin/system/site-config', payload)
}

export function getSiteSetupChecklist(): Promise<SiteSetupChecklist> {
  return http.get<SiteSetupChecklist>('/admin/system/site-config/checklist')
}

export function uploadAdminImage(file: File): Promise<{ url: string }> {
  const formData = new FormData()
  formData.append('file', file)
  return http.post<{ url: string }>('/admin/common/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

export function getPublicSiteBrand(): Promise<PublicSiteBrandResp> {
  return http.get<PublicSiteBrandResp>('/h5/public/config')
}
