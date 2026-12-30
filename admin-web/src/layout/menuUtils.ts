import type { Component } from 'vue'
import {
  Bell,
  Calendar,
  ChatDotRound,
  Collection,
  CreditCard,
  DataAnalysis,
  DataBoard,
  Document,
  Grid,
  List,
  Lock,
  Medal,
  Menu as MenuIcon,
  Money,
  OfficeBuilding,
  Operation,
  Picture,
  Present,
  Service,
  Setting,
  Share,
  ShoppingBag,
  Tickets,
  TrendCharts,
  Trophy,
  User,
  UserFilled,
  Wallet,
  Warning
} from '@element-plus/icons-vue'
import type { AdminMenuItem } from '@/types/api'

const iconMap: Record<string, Component> = {
  dataanalysis: DataAnalysis,
  'report/game': DataAnalysis,
  'game-report': DataAnalysis,
  'finance-analytics': DataAnalysis,
  'agent-center': Share,
  'promotion-hub': Share,
  'landing-pages': Tickets,
  dashboard: DataBoard,
  system: Setting,
  user: User,
  users: UserFilled,
  role: UserFilled,
  menus: MenuIcon,
  menu: MenuIcon,
  configs: Setting,
  'site-config': Setting,
  config: Setting,
  'audit-logs': Document,
  audit: Document,
  'area-codes': Collection,
  member: User,
  finance: Wallet,
  channels: CreditCard,
  recharge: Money,
  withdraw: Money,
  ledger: Tickets,
  game: Trophy,
  issues: List,
  bets: Tickets,
  catalog: Grid,
  categories: Collection,
  providers: OfficeBuilding,
  plays: Operation,
  'win-rate': TrendCharts,
  growth: TrendCharts,
  'rebate-config': Operation,
  rebate: Share,
  vip: Medal,
  wash: Present,
  'marketing-1to1': TrendCharts,
  activity: Present,
  rules: Operation,
  'gift-codes': Tickets,
  tasks: List,
  'check-in': Calendar,
  'new-user': UserFilled,
  championship: Trophy,
  mall: ShoppingBag,
  safe: Lock,
  report: DataAnalysis,
  daily: Document,
  agent: TrendCharts,
  ops: Service,
  banners: Picture,
  posters: Picture,
  notices: Bell,
  'notify-logs': Document,
  'third-error-logs': Warning,
  warning: Warning,
  messages: ChatDotRound,
  'work-orders': Service,
  default: MenuIcon
}

export function resolveMenuIcon(iconName?: string, path?: string): Component {
  if (iconName) {
    const key = iconName.toLowerCase()
    for (const [k, comp] of Object.entries(iconMap)) {
      if (key.includes(k)) return comp
    }
  }
  if (path) {
    for (const [k, comp] of Object.entries(iconMap)) {
      if (path.includes(k)) return comp
    }
  }
  return iconMap.default
}

export function getMenuLabel(item: AdminMenuItem): string {
  return item.menuName || item.title || item.name || ''
}

export function getFallbackMenus(menus: AdminMenuItem[]): AdminMenuItem[] {
  if (menus.length > 0) {
    return menus
  }
  return [
    {
      id: 'dashboard-fallback',
      name: '首页仪表盘',
      path: '/dashboard',
      icon: 'dashboard'
    }
  ]
}

export interface BreadcrumbItem {
  title: string
  path?: string
}

function findMenuTrail(
  menus: AdminMenuItem[],
  targetPath: string,
  trail: BreadcrumbItem[] = []
): BreadcrumbItem[] | null {
  for (const item of menus) {
    const label = getMenuLabel(item)
    const nextTrail = [...trail, { title: label, path: item.path || undefined }]

    if (item.path === targetPath && (!item.children || item.children.length === 0)) {
      return nextTrail
    }

    if (item.children && item.children.length > 0) {
      const matched = findMenuTrail(item.children, targetPath, nextTrail)
      if (matched) return matched
    }

    if (item.path === targetPath) {
      return nextTrail
    }
  }
  return null
}

export function buildBreadcrumbs(
  menus: AdminMenuItem[],
  currentPath: string,
  metaTitle?: string
): BreadcrumbItem[] {
  if (currentPath === '/dashboard') {
    return [{ title: '工作台', path: '/dashboard' }]
  }
  const matched = findMenuTrail(menus, currentPath)
  if (matched && matched.length > 0) {
    return matched
  }
  return [{ title: metaTitle || '首页仪表盘', path: currentPath }]
}

export interface SearchableMenuItem {
  id: string | number
  title: string
  path: string
  breadcrumb: string
  icon?: string
  aliases?: string[]
  isQuickAction?: boolean
}

const MENU_ALIAS_MAP: Record<string, string[]> = {
  '/dashboard': ['gzt', 'gz', 'sy', 'ybp', '工作台', '首页', '仪表盘', 'dashboard'],
  '/member/list': ['hy', 'hylb', 'wj', '会员', '会员列表', '玩家', 'member', 'player'],
  '/member/risk-control': ['fk', 'fengkong', '风险', '风控'],
  '/member/monitoring': ['jk', 'ycjk', '监控', '异常监控'],
  '/member/groups-visits': ['fz', 'hf', '分组', '回访'],
  '/finance/recharge': ['cz', 'czsh', 'czdd', '充值', '充值审核', '充值订单', 'recharge', 'rcg'],
  '/finance/withdraw': ['tx', 'txsh', 'txdd', '提现', '提现审核', '提现订单', 'withdraw', 'wdr'],
  '/finance/ledger': ['zj', 'zjls', 'ls', '账变', '流水', '资金流水', 'ledger'],
  '/finance/channels': ['td', 'zftd', '通道', '支付通道', 'channel'],
  '/finance/manual-adjust': ['rg', 'rgtz', 'sx', '上下分', '人工调整'],
  '/finance/manual-discounts': ['yh', 'rgff', '优惠', '人工发放'],
  '/finance/safe': ['bxx', '保险箱', 'safe'],
  '/ops/replenishment': ['bd', 'budan', '补单', '补单管理', 'utr', 'rpl'],
  '/ops/promotion-hub': ['ymc', 'ym', 'apk', 'fb', 'tg', '域名池', '域名防封', '分包', 'apk分包', '转化漏斗', 'domain', 'promo'],
  '/ops/landing-pages': ['ldy', 'mb', 'yysd', 'hz', '落地页', '站点模板', '仿应用商店', '合作伙伴', 'landing', 'partner'],
  '/ops/work-orders': ['gd', '工单'],
  '/ops/notices': ['gg', '公告'],
  '/ops/banners': ['lb', 'lbt', '轮播图'],
  '/ops/posters': ['hb', 'tg', '海报'],
  '/game/plays': ['wf', 'pl', 'lh', 'wfpl', '玩法', '赔率', '限红', '玩法赔率', 'wingo', 'trx'],
  '/game/issues': ['qh', 'kj', '期号', '开奖', 'issue'],
  '/game/bets': ['zd', 'tz', '注单', '投注', 'bet'],
  '/game/win-rate': ['kp', 'sl', '控盘', '杀率', 'winrate'],
  '/game/catalog': ['sf', 'yx', '三方游戏', '游戏目录'],
  '/game/balance-recovery': ['hs', 'ye', '余额回收'],
  '/game/trx-blocks': ['trx', 'qk', '区块', '波场'],
  '/game/third-risk': ['sf', 'fk', 'gj', 'hmd', '风控', '告警', '黑名单', '三方风控'],
  '/growth/vip': ['vip', 'dj', '等级', 'vip配置'],
  '/growth/rebate': ['fs', 'fy', '返水', '返佣', 'rebate'],
  '/growth/wash': ['xm', '洗码'],
  '/growth/agent-center': ['dl', 'dlzx', 'hhr', 'fy', 'fyjs', 'ct', '代理中心', '合伙人', '代理申请', '净负盈利', '返佣结算', '直属穿透', 'agent', 'partner'],
  '/activity/tasks': ['rw', 'dmrw', 'jjj', '任务', '打码任务', '救济金', 'task'],
  '/activity/check-in': ['qd', '签到', 'checkin'],
  '/activity/rules': ['hd', 'hdgz', '活动', '规则', 'activity'],
  '/activity/gift-codes': ['kl', 'dh', 'hb', '口令', '兑换码', '红包'],
  '/activity/super-jackpot': ['cjdj', 'dj', '超级大奖'],
  '/report/daily': ['bb', 'rb', '日报', '报表'],
  '/report/agent': ['dl', 'dlbb', '代理报表'],
  '/report/game': ['yxbb', '游戏报表'],
  '/report/advanced': ['dwfx', 'lc', 'ltv', 'sw', 'dlhy', '多维分析', '留存矩阵', '生命周期', '试玩转化', '同号排查', 'cohort', 'roi'],
  '/report/finance-analytics': ['cwzx', 'cwbb', 'st', 'stbb', 'txdm', 'zscb', 'bxxrb', '财务专项', '首提报表', '提现打码', '赠送成本', '保险箱日报', 'finance'],
  '/system/users': ['gly', 'yh', '管理员', '系统用户'],
  '/system/roles': ['js', 'qx', '角色', '权限'],
  '/system/menus': ['cd', '菜单'],
  '/system/configs': ['pz', 'xtpz', '系统配置', '参数'],
  '/system/audit-logs': ['sj', 'rz', '审计日志']
}

function resolveMenuAliases(path: string): string[] {
  const normalized = path.split('?')[0]
  return MENU_ALIAS_MAP[normalized] ?? []
}

export function flattenMenusForSearch(
  menus: AdminMenuItem[],
  parentLabels: string[] = []
): SearchableMenuItem[] {
  const result: SearchableMenuItem[] = []

  for (const item of menus) {
    const label = getMenuLabel(item)
    const currentTrail = label ? [...parentLabels, label] : parentLabels

    if (item.children && item.children.length > 0) {
      result.push(...flattenMenusForSearch(item.children, currentTrail))
    } else if (item.path) {
      result.push({
        id: item.id,
        title: label || item.path,
        path: item.path,
        breadcrumb: currentTrail.join(' / '),
        icon: item.icon,
        aliases: resolveMenuAliases(item.path)
      })
    }
  }

  return result
}
