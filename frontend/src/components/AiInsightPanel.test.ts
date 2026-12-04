import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchAiInsight, type AiInsight } from '../api/analysis'
import AiInsightPanel from './AiInsightPanel.vue'

/**
 * AI 洞察卡测试：摘要、新兴技能预警、置信度与热度变化展示；模型不可用时显式提示。
 * Implements: spec.md#REQ-32、REQ-42；plan.md#3.2 /api/v1/analysis/ai-insight。
 */

vi.mock('../api/analysis', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/analysis')>()
  return { ...actual, fetchAiInsight: vi.fn() }
})

const fetchAiInsightMock = vi.mocked(fetchAiInsight)

const FILTER = {
  periodType: 'QUARTER' as const,
  periodValue: '2026Q3',
  region: '',
  industry: '',
  jobFamily: ''
}

const INSIGHT: AiInsight = {
  periodLabel: '2026Q3',
  status: 'OK',
  message: null,
  summary: '技能需求向 AI 工程集中',
  totalJobs: 1200,
  skillTagTotal: 326,
  newSkillCount: 18,
  emergingSkills: [
    { skillName: 'Agent 开发', growthPct: 28.4, warningLevel: '高预警', heatIndex: 79.8 },
    { skillName: 'RAG 工程', growthPct: 25.1, warningLevel: '高预警', heatIndex: 77.2 }
  ],
  confidencePct: 94.6,
  confidenceBenchmarkGapPp: 3.1,
  skillChanges: [{ skillName: '大模型应用开发', growthPct: 18.6, heatIndex: 92.4 }]
}

async function mountPanel(insight: AiInsight): Promise<VueWrapper> {
  fetchAiInsightMock.mockResolvedValue(insight)
  const wrapper = mount(AiInsightPanel, { props: { filter: FILTER } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('AiInsightPanel', () => {
  it('REQ-42 展示 AI 摘要、新兴技能预警、置信度与热度变化', async () => {
    const wrapper = await mountPanel(INSIGHT)

    expect(wrapper.get('[data-testid="ai-insight-summary"]').text()).toContain('AI 工程')
    expect(wrapper.get('[data-testid="ai-insight-tag-total"]').text()).toBe('326')
    expect(wrapper.get('[data-testid="ai-insight-emerging-count"]').text()).toBe('2')
    expect(wrapper.get('[data-testid="ai-insight-confidence"]').text()).toBe('94.6%')
    expect(wrapper.get('[data-testid="ai-insight-emerging"]').text()).toContain('Agent 开发')
    expect(wrapper.get('[data-testid="ai-insight-emerging"]').text()).toContain('高预警')
    expect(wrapper.get('[data-testid="ai-insight-changes"]').text()).toContain('+18.6%')
  })

  it('REQ-42 模型不可用：显式展示原因且不伪造置信度', async () => {
    const wrapper = await mountPanel({
      ...INSIGHT,
      status: 'UNAVAILABLE',
      message: 'AI 洞察暂不可用：未配置可用的 AI 模型',
      summary: null,
      confidencePct: null,
      confidenceBenchmarkGapPp: null
    })

    expect(wrapper.get('[data-testid="ai-insight-status"]').text()).toContain('未配置')
    expect(wrapper.get('[data-testid="ai-insight-confidence"]').text()).toBe('—')
  })
})
