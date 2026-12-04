import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../types/api'
import { fetchParams, submitParamUpdate } from '../../api/params'
import { useAuthStore } from '../../stores/auth'
import ParamPanel from './ParamPanel.vue'

/**
 * T302：参数配置功能区测试。
 * 依据：spec.md#REQ-63、AC-75、REQ-74、AC-92；plan.md#3.2 /api/v1/admin/params。
 */

vi.mock('../../api/params', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/params')>()
  return {
    ...actual,
    fetchParams: vi.fn(),
    submitParamUpdate: vi.fn()
  }
})

const paramsMock = vi.mocked(fetchParams)
const submitMock = vi.mocked(submitParamUpdate)

const PARAMS = [
  {
    key: 'import.match.timeoutMinutes',
    value: '30',
    description: '导入映射匹配超时（分钟）'
  },
  {
    key: 'skill.heat.frequencyWeight',
    value: '0.4',
    description: '技能热度-需求频次权重'
  }
]

async function mountPanel(permissions: string[] = ['参数配置']) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role: '系统管理员', permissions, dataScope: '全系统', city: '南京' }
  auth.token = 'jwt-token'
  paramsMock.mockResolvedValue(PARAMS)
  const wrapper = mount(ParamPanel, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

describe('ParamPanel 参数配置', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-75 无“参数配置”权限点时不展示功能区', async () => {
    const wrapper = await mountPanel([])

    expect(wrapper.find('[data-testid="params-panel"]').exists()).toBe(false)
    expect(paramsMock).not.toHaveBeenCalled()
  })

  it('AC-75 参数列表：展示 key/当前值/说明', async () => {
    const wrapper = await mountPanel()

    const row = wrapper.get('[data-testid="param-row-import.match.timeoutMinutes"]')
    expect(row.text()).toContain('import.match.timeoutMinutes')
    expect(row.text()).toContain('导入映射匹配超时（分钟）')
    expect((wrapper.get('[data-testid="param-input-import.match.timeoutMinutes"]')
      .element as HTMLInputElement).value).toBe('30')
  })

  it('AC-92 提交变更：生成复核单并提示待复核（不声称已生效）', async () => {
    submitMock.mockResolvedValue({ approvalId: 10 })
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="param-input-import.match.timeoutMinutes"]').setValue('45')
    await wrapper.get('[data-testid="param-submit-import.match.timeoutMinutes"]').trigger('click')
    await flushPromises()

    expect(submitMock).toHaveBeenCalledWith('import.match.timeoutMinutes', { value: '45' })
    const message = wrapper.get('[data-testid="params-message"]').text()
    expect(message).toContain('已提交复核')
    expect(message).toContain('10')
    expect(message).toContain('通过后生效')
  })

  it('AC-92 提交失败：显式展示后端错误', async () => {
    submitMock.mockRejectedValue(new ApiError('PARAM_INVALID', '参数值必须为数值：abc', 400))
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="param-input-import.match.timeoutMinutes"]').setValue('abc')
    await wrapper.get('[data-testid="param-submit-import.match.timeoutMinutes"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="params-message"]').text()).toContain('参数值必须为数值')
  })

  it('AC-75 参数值为空：本地拦截，不提交复核', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="param-input-import.match.timeoutMinutes"]').setValue(' ')
    await wrapper.get('[data-testid="param-submit-import.match.timeoutMinutes"]').trigger('click')
    await flushPromises()

    expect(submitMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="params-message"]').text()).toContain('参数值不能为空')
  })
})
