/**
 * 左侧导航菜单（与 plan.md#3.1 路由表一一对应，登录页不进入业务导航）。
 * 分组与顺序对齐产品原型：工作台 / 分析与建议 / 专业建设 / 数据与成果 / 系统。
 */

export interface NavItem {
  path: string
  title: string
  group: string
}

export interface NavGroup {
  title: string
  items: NavItem[]
}

export const NAV_ITEMS: NavItem[] = [
  { path: '/dashboard', title: '产业数据看板', group: '工作台' },
  { path: '/analysis', title: '岗位与技能分析', group: '分析与建议' },
  { path: '/suggestions', title: '专业调整建议', group: '分析与建议' },
  { path: '/courses', title: '课程与技能点', group: '专业建设' },
  { path: '/import', title: '数据导入与分析', group: '数据与成果' },
  { path: '/data-quality', title: '数据质量管理', group: '数据与成果' },
  { path: '/collect', title: '数据采集与补录', group: '数据与成果' },
  { path: '/reports', title: '报告与成果', group: '数据与成果' },
  { path: '/params', title: '参数配置', group: '系统' },
  { path: '/review', title: '关键操作复核', group: '系统' },
  { path: '/admin', title: '系统管理', group: '系统' }
]

/** 按声明顺序把可见菜单聚合为分组（同名连续分组归为一组）。 */
export function groupNavItems(items: readonly NavItem[]): NavGroup[] {
  const groups: NavGroup[] = []
  for (const item of items) {
    const last = groups[groups.length - 1]
    if (last && last.title === item.group) {
      last.items.push(item)
    } else {
      groups.push({ title: item.group, items: [item] })
    }
  }
  return groups
}
