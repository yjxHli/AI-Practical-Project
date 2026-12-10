import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchBrandStats } from '../api/brand'
import { login as loginApi } from '../api/auth'
import { ApiError } from '../types/api'
import LoginView from './LoginView.vue'

/**
 * T045：登录页测试（品牌信息 + 三统计指标与定位文案实时联动）。
 * 依据：spec.md#REQ-28、AC-33；AC-01/AC-02（页面级登录交互）。
 */

vi.mock('../api/brand', () => ({
  fetchBrandStats: vi.fn()
}))

vi.mock('../api/auth', () => ({
  login: vi.fn(),
  logout: vi.fn(),
  me: vi.fn()
}))

const brandStatsMock = vi.mocked(fetchBrandStats)
const loginMock = vi.mocked(loginApi)

const STATS = {
  jobDemand: 12456,
  skillTags: 386,
  enterprises: 28416,
  cities: 27,
  records: 1246800
}

function createTestRouter(): Router {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: { template: '<div />' }, meta: { public: true } },
      { path: '/dashboard', component: { template: '<div />' } }
    ]
  })
}

async function mountLogin(): Promise<{ wrapper: ReturnType<typeof mount>; router: Router }> {
  const router = createTestRouter()
  await router.push('/login')
  const wrapper = mount(LoginView, {
    global: { plugins: [createPinia(), router] }
  })
  await flushPromises()
  return { wrapper, router }
}

beforeEach(() => {
  localStorage.clear()
  vi.clearAllMocks()
})

describe('LoginView', () => {
  it('AC-33 展示品牌信息：正式名称、项目图标、定位文案、建设单位署名与品牌提示', async () => {
    brandStatsMock.mockResolvedValue(STATS)

    const { wrapper } = await mountLogin()
    const text = wrapper.text()

    expect(text).toContain('产业数据库与人才需求预测系统')
    expect(text).toContain('2026 产业人才智库')
    expect(wrapper.find('[data-testid="brand-icon"]').exists()).toBe(true)
    expect(text).toContain('聚焦长三角软件与信息技术产业')
    expect(text).toContain('南京工业职业技术大学')
    expect(text).toContain('计算机与软件学院')
    expect(text).toContain('人工智能学院')
    expect(text).toContain('产业人才智库项目组')
  })

  it('AC-33 三统计指标与定位文案数字随 /brand/stats 实际数据联动（去重口径）', async () => {
    brandStatsMock.mockResolvedValue(STATS)

    const { wrapper } = await mountLogin()

    expect(wrapper.get('[data-testid="stat-job-demand"]').text()).toContain('12,456')
    expect(wrapper.get('[data-testid="stat-skill-tags"]').text()).toContain('386')
    expect(wrapper.get('[data-testid="stat-enterprises"]').text()).toContain('28,416')
    expect(wrapper.get('[data-testid="coverage"]').text()).toContain('27')
    expect(wrapper.get('[data-testid="coverage"]').text()).toContain('28,416')
    expect(wrapper.get('[data-testid="coverage"]').text()).toContain('1,246,800')
  })

  it('品牌统计加载失败时显式展示错误与 traceId，不使用伪造数字', async () => {
    brandStatsMock.mockRejectedValue(
      new ApiError('SERVICE_UNAVAILABLE', '依赖服务暂不可用，请稍后重试', 503, 'trace-brand')
    )

    const { wrapper } = await mountLogin()

    const error = wrapper.get('[data-testid="brand-error"]').text()
    expect(error).toContain('依赖服务暂不可用')
    expect(error).toContain('trace-brand')
    expect(wrapper.get('[data-testid="stat-job-demand"]').text()).toContain('—')
  })

  it('AC-01 登录成功：提交凭据后进入默认页', async () => {
    brandStatsMock.mockResolvedValue(STATS)
    loginMock.mockResolvedValue({
      token: 'jwt-token',
      user: { role: '数据分析员', permissions: ['数据导入'], dataScope: '专业', city: '南京' }
    })

    const { wrapper, router } = await mountLogin()
    await wrapper.get('[data-testid="account"]').setValue('analyst')
    await wrapper.get('[data-testid="password"]').setValue('secret')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(loginMock).toHaveBeenCalledWith({ account: 'analyst', password: 'secret', rememberMe: false })
    expect(router.currentRoute.value.path).toBe('/dashboard')
  })

  it('AC-02 凭据错误：显式提示错误文案且停留登录页', async () => {
    brandStatsMock.mockResolvedValue(STATS)
    loginMock.mockRejectedValue(new ApiError('UNAUTHORIZED', '账号或密码错误', 401, 'trace-bad'))

    const { wrapper, router } = await mountLogin()
    await wrapper.get('[data-testid="account"]').setValue('analyst')
    await wrapper.get('[data-testid="password"]').setValue('wrong')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="login-error"]').text()).toContain('账号或密码错误')
    expect(router.currentRoute.value.path).toBe('/login')
  })
})
