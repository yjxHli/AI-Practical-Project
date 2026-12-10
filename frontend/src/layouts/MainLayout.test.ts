import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchSyncStatus } from '../api/global'
import { ROLES } from '../composables/usePermission'
import { useAuthStore } from '../stores/auth'
import MainLayout from './MainLayout.vue'

/**
 * T022：左右分栏后台布局测试。
 * 依据：plan.md#3.1 路由表；工程约定（左侧固定导航侧边栏可折叠 + 顶部全局栏 + 主内容区）；
 * spec.md#REQ-01、AC-02（右上角退出登录回登录页）。
 */

vi.mock('../api/auth', () => ({
  login: vi.fn(),
  logout: vi.fn().mockResolvedValue(undefined),
  me: vi.fn()
}))

vi.mock('../api/global', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/global')>()
  return { ...actual, fetchSyncStatus: vi.fn() }
})

const fetchSyncStatusMock = vi.mocked(fetchSyncStatus)

beforeEach(() => {
  fetchSyncStatusMock.mockResolvedValue({
    lastUpdatedAt: '2026-12-01T10:00:00',
    label: '季度更新'
  })
})

const PAGE_TITLES: Array<[string, string]> = [
  ['/dashboard', '产业数据看板'],
  ['/analysis', '岗位与技能分析'],
  ['/suggestions', '专业调整建议'],
  ['/courses', '课程与技能点'],
  ['/import', '数据导入与分析'],
  ['/data-quality', '数据质量管理'],
  ['/collect', '数据采集与补录'],
  ['/reports', '报告与成果'],
  ['/admin', '系统管理']
]

/** 原型侧边栏分组（顺序与组内顺序一致）。 */
const NAV_GROUPS = ['工作台', '分析与建议', '专业建设', '数据与成果', '系统']

function createTestRouter(): Router {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      {
        path: '/login',
        component: { template: '<div class="stub-login">login</div>' },
        meta: { title: '登录' }
      },
      ...PAGE_TITLES.map(([path, title]) => ({
        path,
        component: { template: `<div class="stub-view" data-page="${path}">${title}</div>` },
        meta: { title }
      }))
    ]
  })
}

async function mountLayout() {
  const router = createTestRouter()
  await router.push('/dashboard')
  await router.isReady()
  // 数据分析员可见全部 8 个业务页面，用于覆盖完整导航结构。
  const pinia = createPinia()
  const authStore = useAuthStore(pinia)
  authStore.user = { role: ROLES.DATA_ANALYST, permissions: [], dataScope: '全校', city: '南京' }
  authStore.token = 'jwt-token'
  const wrapper = mount(MainLayout, { global: { plugins: [pinia, router] } })
  return { wrapper, router, authStore }
}

describe('MainLayout', () => {
  it('三段结构齐备：左侧导航侧边栏 + 顶部全局栏 + 主内容区', async () => {
    const { wrapper } = await mountLayout()

    expect(wrapper.find('.layout__sidebar').exists()).toBe(true)
    expect(wrapper.find('.layout__topbar').exists()).toBe(true)
    expect(wrapper.find('.layout__main').exists()).toBe(true)
  })

  it('左侧导航覆盖 9 个业务页面（数据分析员可见范围，不含登录页）', async () => {
    const { wrapper } = await mountLayout()

    const links = wrapper.findAll('.layout__nav .nav-item')
    expect(links.map((link) => link.attributes('data-path'))).toEqual(PAGE_TITLES.map(([path]) => path))
    expect(links.map((link) => link.text())).toEqual(PAGE_TITLES.map(([, title]) => title))
  })

  it('导航按原型分组：工作台/分析与建议/专业建设/数据与成果/系统', async () => {
    const { wrapper } = await mountLayout()

    const groups = wrapper.findAll('.nav-group')
    expect(groups.map((group) => group.find('.nav-group__title').text())).toEqual(NAV_GROUPS)
    expect(groups.map((group) => group.findAll('.nav-item').length)).toEqual([1, 2, 1, 4, 1])
  })

  it('侧边栏固定 232px（对齐原型，不提供折叠）', async () => {
    const { wrapper } = await mountLayout()

    expect(wrapper.find('.layout__sidebar').classes()).toContain('w-[232px]')
    expect(wrapper.find('.layout__toggle').exists()).toBe(false)
  })

  it('顶部全局栏展示当前页面标题，主内容区渲染路由页面', async () => {
    const { wrapper } = await mountLayout()

    expect(wrapper.find('.layout__topbar').text()).toContain('产业数据看板')
    expect(wrapper.find('.layout__main .stub-view').attributes('data-page')).toBe('/dashboard')
  })

  it('AC-02 右上角退出登录：清空会话并回到登录页', async () => {
    const { wrapper, router, authStore } = await mountLayout()

    expect(wrapper.find('[data-testid="current-role"]').text()).toBe('数据分析员')

    await wrapper.get('[data-testid="logout-button"]').trigger('click')
    await flushPromises()

    expect(authStore.token).toBe('')
    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('REQ-40 页头同步状态展示真实同步时间与季度标签', async () => {
    const { wrapper } = await mountLayout()
    await flushPromises()

    expect(wrapper.get('[data-testid="sync-status-text"]').text()).toBe('数据已同步')
    expect(wrapper.get('[data-testid="sync-updated-at"]').text()).toBe('2026-12-01 10:00')
    expect(wrapper.get('[data-testid="sync-badge"]').text()).toBe('季度更新')
  })

  it('REQ-40 同步状态获取失败时显式展示异常而不是静态正常文案', async () => {
    fetchSyncStatusMock.mockRejectedValue(new Error('network down'))
    const { wrapper } = await mountLayout()
    await flushPromises()

    expect(wrapper.get('[data-testid="sync-status-text"]').text()).toBe('同步异常')
    expect(wrapper.get('[data-testid="sync-updated-at"]').text()).toContain('同步状态获取失败')
    expect(wrapper.get('[data-testid="sync-badge"]').text()).toBe('获取失败')
    expect(wrapper.get('[data-testid="sync-badge"]').classes()).toContain('border-[#f0dcb8]')
  })
})
