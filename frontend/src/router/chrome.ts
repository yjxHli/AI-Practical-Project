/**
 * 全局壳层的逐页文案配置（对齐 prototype.html 的 CHROME 表）。
 * 仅为视觉一致性提供顶栏状态行与侧栏底部状态卡的文案差异；
 * 不承载业务数据：数值型指标统一替换为当前登录角色等真实信息。
 */

export interface RouteChrome {
  /** 顶栏状态行左侧：状态点 + 文案 */
  status: string
  /** 顶栏状态行中部：说明文案（{syncTime} 由布局替换为真实同步时间） */
  middle: string
  /** 顶栏状态行右侧徽标 */
  badge: string
  /** 徽标色调：info 蓝底 / warn 琥珀底 */
  badgeTone: 'info' | 'warn'
  /** 侧栏底部状态卡标题 */
  footerTitle: string
  /** 侧栏底部状态卡状态文案（正常 / 在线 / 生效） */
  footerStatus: string
  /** 侧栏底部状态卡右上角标签（可选） */
  footerTag?: string
  /** 侧栏底部状态卡第二行首段（可用 {syncTime}） */
  footerLine: string
}

const DEFAULT_CHROME: RouteChrome = {
  status: '数据已同步',
  middle: '{syncTime}',
  badge: '季度更新',
  badgeTone: 'info',
  footerTitle: '数据服务状态',
  footerStatus: '看板视图',
  footerLine: '最近更新 {syncTime}'
}

const CHROME: Record<string, RouteChrome> = {
  '/dashboard': DEFAULT_CHROME,
  '/analysis': {
    status: '数据已同步',
    middle: '{syncTime}',
    badge: '季度更新',
    badgeTone: 'info',
    footerTitle: '分析维度',
    footerStatus: '岗位/技能/城市',
    footerLine: '分析维度：岗位 · 技能 · 城市'
  },
  '/suggestions': {
    status: '建议管理',
    middle: '专业动态调整建议',
    badge: '评审视图',
    badgeTone: 'warn',
    footerTitle: '本轮建议',
    footerStatus: '建议清单',
    footerLine: '评审链路：院系 → 课程委员会'
  },
  '/courses': {
    status: '课程体系维护',
    middle: '课程 → 知识技能点 → 产业技能标签',
    badge: '课程治理',
    badgeTone: 'info',
    footerTitle: '课程体系',
    footerStatus: '维护中',
    footerLine: '培养方案：软件工程'
  },
  '/import': {
    status: '数据接入正常',
    middle: '上次成功导入 {syncTime}',
    badge: '数据导入',
    badgeTone: 'info',
    footerTitle: '数据接入服务',
    footerStatus: '正常',
    footerLine: '接入方式：文件导入 · 定时采集'
  },
  '/data-quality': {
    status: '质量监控',
    middle: '去重 · 校验 · 清洗留痕',
    badge: '治理视图',
    badgeTone: 'info',
    footerTitle: '数据质量',
    footerStatus: '质量视图',
    footerLine: '处理链路：校验 → 清洗 → 台账'
  },
  '/collect': {
    status: '采集服务正常',
    middle: '定时任务与手工补录',
    badge: '数据接入',
    badgeTone: 'info',
    footerTitle: '采集服务',
    footerStatus: '采集视图',
    footerLine: '执行方式：定时任务 · 手工补录'
  },
  '/reports': {
    status: '报告与成果',
    middle: '年度报告 · 成效 · 评审',
    badge: '报告视图',
    badgeTone: 'warn',
    footerTitle: '评审视图',
    footerStatus: '报告库',
    footerLine: '报告库：年度 · 专题 · 成果'
  },
  '/admin': {
    status: '系统运行正常',
    middle: '权限中心 · 标签中心 · 数据源中心',
    badge: '管理员视图',
    badgeTone: 'info',
    footerTitle: '系统运行状态',
    footerStatus: '系统管理',
    footerLine: '管理范围：账号 · 标签 · 数据源'
  },
  '/params': {
    status: '配置中心',
    middle: '系统参数 · 变更留痕',
    badge: '安全管理员复核',
    badgeTone: 'warn',
    footerTitle: '参数配置',
    footerStatus: 'Nacos 配置',
    footerTag: 'Nacos',
    footerLine: '变更需安全管理员复核后生效'
  },
  '/review': {
    status: '三员分立生效',
    middle: '关键操作双人复核',
    badge: '仅安全管理员可复核',
    badgeTone: 'warn',
    footerTitle: '复核中心',
    footerStatus: '双人复核',
    footerTag: '双人复核',
    footerLine: '本人不可复核本人提交的事项'
  }
}

export function chromeOf(path: string): RouteChrome {
  return CHROME[path] ?? DEFAULT_CHROME
}
