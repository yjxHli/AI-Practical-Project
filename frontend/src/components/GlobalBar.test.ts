import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  fetchNotifications,
  searchGlobal,
  type NotificationVO,
  type SearchHitVO
} from '../api/global'
import { ApiError } from '../types/api'
import GlobalBar from './GlobalBar.vue'

/**
 * 顶部全局栏测试：岗位/技能/企业检索与数据更新通知。
 * 依据：spec.md#REQ-40；plan.md#3.77.0 /api/v1/global/**。
 */

const { pushMock } = vi.hoisted(() => ({ pushMock: vi.fn() }))

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: pushMock })
}))

vi.mock('../api/global', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/global')>()
  return {
    ...actual,
    fetchNotifications: vi.fn(),
    searchGlobal: vi.fn()
  }
})

const notifyMock = vi.mocked(fetchNotifications)
const searchMock = vi.mocked(searchGlobal)

const HITS: SearchHitVO[] = [
  { type: 'JOB', title: 'Java 开发工程师', subtitle: '12 个有效岗位' },
  { type: 'SKILL', title: 'Java', subtitle: '技能 · 编程语言' },
  { type: 'COMPANY', title: 'Java 科技', subtitle: '软件' }
]

const NOTIFICATIONS: NotificationVO[] = [
  {
    taskCode: 'IMP-20261204-001',
    status: 'SUCCESS',
    message: '导入任务 IMP-20261204-001 已完成',
    occurredAt: '2026-12-04T02:15:00'
  }
]

describe('GlobalBar 全局栏', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('REQ-40 检索：调用接口展示岗位/技能/企业命中并可跳转', async () => {
    searchMock.mockResolvedValue(HITS)
    const wrapper = mount(GlobalBar)

    await wrapper.get('[data-testid="global-search-input"]').setValue('Java')
    await wrapper.get('[data-testid="global-search-input"]').trigger('keyup.enter')
    await flushPromises()

    expect(searchMock).toHaveBeenCalledWith('Java')
    const panel = wrapper.get('[data-testid="global-search-results"]')
    expect(panel.text()).toContain('Java 开发工程师')
    expect(panel.text()).toContain('12 个有效岗位')
    expect(panel.text()).toContain('技能 · 编程语言')

    await wrapper.get('[data-testid="global-result-0"]').trigger('click')
    expect(pushMock).toHaveBeenCalledWith('/analysis')
    expect(wrapper.find('[data-testid="global-search-results"]').exists()).toBe(false)
  })

  it('REQ-40 企业命中跳转看板', async () => {
    searchMock.mockResolvedValue(HITS)
    const wrapper = mount(GlobalBar)

    await wrapper.get('[data-testid="global-search-input"]').setValue('Java')
    await wrapper.get('[data-testid="global-search-input"]').trigger('keyup.enter')
    await flushPromises()
    await wrapper.get('[data-testid="global-result-2"]').trigger('click')

    expect(pushMock).toHaveBeenCalledWith('/dashboard')
  })

  it('REQ-40 检索失败：显式展示错误', async () => {
    searchMock.mockRejectedValue(new ApiError('SERVICE_UNAVAILABLE', '依赖服务暂不可用，请稍后重试', 503))
    const wrapper = mount(GlobalBar)

    await wrapper.get('[data-testid="global-search-input"]').setValue('Java')
    await wrapper.get('[data-testid="global-search-input"]').trigger('keyup.enter')
    await flushPromises()

    expect(wrapper.get('[data-testid="global-search-error"]').text()).toContain('依赖服务暂不可用')
  })

  it('REQ-40 空关键词：不发起检索', async () => {
    const wrapper = mount(GlobalBar)

    await wrapper.get('[data-testid="global-search-input"]').setValue('  ')
    await wrapper.get('[data-testid="global-search-input"]').trigger('keyup.enter')
    await flushPromises()

    expect(searchMock).not.toHaveBeenCalled()
  })

  it('REQ-40 通知：调用既有接口并展示数据更新通知', async () => {
    notifyMock.mockResolvedValue(NOTIFICATIONS)
    const wrapper = mount(GlobalBar)

    await wrapper.get('[data-testid="global-notify-button"]').trigger('click')
    await flushPromises()

    expect(notifyMock).toHaveBeenCalledTimes(1)
    const list = wrapper.get('[data-testid="global-notify-list"]')
    expect(list.text()).toContain('导入任务 IMP-20261204-001 已完成')
    expect(wrapper.get('[data-testid="global-notify-badge"]').text()).toBe('1')
  })

  it('REQ-40 通知加载失败：显式展示错误', async () => {
    notifyMock.mockRejectedValue(new ApiError('SERVICE_UNAVAILABLE', '依赖服务暂不可用，请稍后重试', 503))
    const wrapper = mount(GlobalBar)

    await wrapper.get('[data-testid="global-notify-button"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="global-notify-error"]').text()).toContain('依赖服务暂不可用')
  })
})
