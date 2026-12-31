import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { getPublicSiteBrand, type SiteConfigBundle } from '@/api/siteConfig'
import { setSiteTimezone } from '@/utils/datetime'

export const useSiteBrandStore = defineStore('siteBrand', () => {
  const siteName = ref('Game Next')
  const brandTagline = ref('尊享娱乐平台')
  const siteLogoUrl = ref('')
  const siteFaviconUrl = ref('/icons/icon-192.png')
  const currencyCode = ref('CNY')
  const currencySymbol = ref('¥')
  const themePreset = ref('black-gold')
  const timezone = ref('Asia/Shanghai')
  const h5BaseUrl = ref('')
  const enabledLangs = ref<string[]>(['zh-CN', 'en-US'])
  const loaded = ref(false)

  const badgeText = computed(() => {
    const trimmed = siteName.value.trim()
    if (!trimmed) return 'GN'
    const words = trimmed.split(/\s+/).filter(Boolean)
    if (words.length >= 2) {
      return (words[0][0] + words[1][0]).toUpperCase()
    }
    return trimmed.slice(0, 2).toUpperCase()
  })

  function applyFavicon(url: string): void {
    if (typeof document === 'undefined' || !url) return
    let link = document.querySelector<HTMLLinkElement>('link[rel="icon"]')
    if (!link) {
      link = document.createElement('link')
      link.rel = 'icon'
      document.head.appendChild(link)
    }
    link.href = url
  }

  function applyFromBundle(bundle: SiteConfigBundle): void {
    siteName.value = bundle.brand.siteName || 'Game Next'
    brandTagline.value = bundle.brand.brandTagline || '尊享娱乐平台'
    siteLogoUrl.value = bundle.brand.siteLogoUrl || ''
    siteFaviconUrl.value = bundle.brand.siteFaviconUrl || '/icons/icon-192.png'
    currencyCode.value = bundle.currency.code || 'CNY'
    currencySymbol.value = bundle.currency.symbol || '¥'
    themePreset.value = bundle.theme.preset || 'black-gold'
    if (bundle.locale) {
      timezone.value = bundle.locale.timezone || 'Asia/Shanghai'
      h5BaseUrl.value = bundle.locale.h5BaseUrl || ''
      if (Array.isArray(bundle.locale.enabledLangs) && bundle.locale.enabledLangs.length > 0) {
        enabledLangs.value = [...bundle.locale.enabledLangs]
      }
    } else {
      timezone.value = 'Asia/Shanghai'
    }
    setSiteTimezone(timezone.value)
    loaded.value = true
    applyFavicon(siteFaviconUrl.value)
  }

  async function loadPublicBrand(force = false): Promise<void> {
    if (loaded.value && !force) return
    try {
      const data = await getPublicSiteBrand()
      if (data.brand?.siteName || data.siteName) {
        siteName.value = data.brand?.siteName || data.siteName || 'Game Next'
      }
      if (data.brand?.brandTagline) brandTagline.value = data.brand.brandTagline
      siteLogoUrl.value = data.brand?.siteLogoUrl || ''
      if (data.brand?.siteFaviconUrl) {
        siteFaviconUrl.value = data.brand.siteFaviconUrl
        applyFavicon(siteFaviconUrl.value)
      }
      if (data.currency?.code) currencyCode.value = data.currency.code
      if (data.currency?.symbol) currencySymbol.value = data.currency.symbol
      if (data.theme?.preset) themePreset.value = data.theme.preset
      if (data.locale?.enabledLangs && data.locale.enabledLangs.length > 0) {
        enabledLangs.value = [...data.locale.enabledLangs]
      }
      timezone.value = data.locale?.timezone || 'Asia/Shanghai'
      setSiteTimezone(timezone.value)
      loaded.value = true
    } catch {
      // 网络异常时保留默认品牌名，避免阻塞后台启动
    }
  }

  return {
    siteName,
    brandTagline,
    siteLogoUrl,
    siteFaviconUrl,
    currencyCode,
    currencySymbol,
    themePreset,
    timezone,
    h5BaseUrl,
    enabledLangs,
    badgeText,
    loaded,
    applyFromBundle,
    loadPublicBrand
  }
})
