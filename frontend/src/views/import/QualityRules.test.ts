import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchCleanRules, fetchQualityLedger, updateCleanRule } from '../../api/quality'
import { useAuthStore } from '../../stores/auth'
import QualityRules from './QualityRules.vue'

/**
 * T298：清洗规则与质量处理台账测试。
 * 依据：spec.md#REQ-76、AC-94；plan.md#3.2 /api/v1/quality/rules、/api/v1/quality/ledger。
 */

vi.mock('../../api/quality', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/quality')>()
  return {
    ...actual,
    fetchCleanRules: vi.fn(),
    updateCleanRule: vi.fn(),
    fetchQualityLedger: vi.fn()
  }
})

const rulesMock = vi.mocked(fetchCleanRules)
const updateRuleMock = vi.mocked(updateCleanRule)
const ledgerMock = vi.mocked(fetchQualityLedger)

const RULES = [
  {
    ruleCode: 'TRIM',
    ruleName: '去空',
    enabled: true,
    params: null,
    updatedBy: 'admin',
    updatedAt: '2026-11-27T09:00:00'
  },
  {
    ruleCode: 'OUTLIER',
    ruleName: '异常值处理',
    enabled: true,
    params: '{"min":1,"max":100}',
    updatedBy: 'analyst',
    updatedAt: '2026-11-27T10:00:00'
  }
]

async function mountPanel(permissions: string[] = ['数据质量管理']) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role: '数据分析员', permissions, dataScope: '全系统', city: '南京' }
  auth.token = 'jwt-token'
  rulesMock.mockResolvedValue(RULES)
  const wrapper = mount(QualityRules, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

describe('QualityRules 清洗规则与质量台账', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-94 无“数据质量管理”权限点时不展示规则与台账', async () => {
    const wrapper = await mountPanel([])

    expect(wrapper.find('[data-testid="quality-panel"]').exists()).toBe(false)
    expect(rulesMock).not.toHaveBeenCalled()
  })

  it('AC-94 规则启停与参数保存：提交启用状态与参数', async () => {
    updateRuleMock.mockResolvedValue({ ...RULES[1], enabled: false })
    const wrapper = await mountPanel()

    const row = wrapper.get('[data-testid="quality-rule-OUTLIER"]')
    expect(row.text()).toContain('异常值处理')

    await wrapper.get('[data-testid="quality-enabled-OUTLIER"]').setValue(false)
    await wrapper.get('[data-testid="quality-save-OUTLIER"]').trigger('click')
    await flushPromises()

    expect(updateRuleMock).toHaveBeenCalledWith({
      ruleCode: 'OUTLIER',
      enabled: false,
      params: '{"min":1,"max":100}'
    })
    expect(wrapper.get('[data-testid="quality-message"]').text()).toContain('规则已保存')
  })

  it('AC-94 按批次查询质量处理台账：展示问题类型/数据量/动作/处理人', async () => {
    ledgerMock.mockResolvedValue({
      records: [
        {
          id: 5,
          importTaskCode: 'IMP-20261128-001',
          issueType: 'ABNORMAL',
          recordCount: 3,
          action: '标记异常值',
          ruleCode: 'OUTLIER',
          handledBy: 'SYSTEM',
          handledAt: '2026-11-28T10:30:00'
        }
      ],
      total: 1
    })
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="ledger-batch-id"]').setValue('IMP-20261128-001')
    await wrapper.get('[data-testid="ledger-query"]').trigger('click')
    await flushPromises()

    expect(ledgerMock).toHaveBeenCalledWith('IMP-20261128-001', 1, 10)
    const rows = wrapper.get('[data-testid="ledger-table"]').text()
    expect(rows).toContain('ABNORMAL')
    expect(rows).toContain('标记异常值')
    expect(rows).toContain('SYSTEM')
  })

  it('AC-94 台账为空时显式展示空态', async () => {
    ledgerMock.mockResolvedValue({ records: [], total: 0 })
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="ledger-query"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="ledger-empty"]').text()).toContain('暂无台账记录')
  })
})
