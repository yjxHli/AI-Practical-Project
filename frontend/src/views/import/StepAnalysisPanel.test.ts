import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  fetchImportAnalysis,
  runImportAnalysis,
  type ImportAnalysisPreview
} from '../../api/imports'
import StepAnalysisPanel from './StepAnalysisPanel.vue'

/**
 * T325：步骤4 自动分析测试（AC-80）。
 * 阶段状态轮询热更新；打标完成后自动触发后端 AI 分析；四阶段、指标与失败提示。
 */

vi.mock('../../api/imports', () => ({
  fetchImportAnalysis: vi.fn(),
  runImportAnalysis: vi.fn()
}))

const fetchAnalysisMock = vi.mocked(fetchImportAnalysis)
const runAnalysisMock = vi.mocked(runImportAnalysis)

const COMPLETED: ImportAnalysisPreview = {
  taskCode: 'IMP-20261112-018',
  status: 'COMPLETED',
  stages: [
    { code: 'NORMALIZE', name: '岗位标准化', status: 'DONE', detail: '岗位类别 86 类' },
    { code: 'SKILL_EXTRACT', name: '技能抽取', status: 'DONE', detail: '326 个标签' },
    { code: 'HEAT', name: '热度计算', status: 'DONE', detail: '模型版本 v3.6' },
    { code: 'PREDICT', name: '趋势预测', status: 'DONE', detail: '详见岗位与技能分析' }
  ],
  skillTagTotal: 326,
  jobCategoryCount: 86,
  dataQualityRate: 97.8,
  modelVersion: 'v3.6',
  topSkills: [
    { skillName: '大模型应用开发', recordCount: 120 },
    { skillName: 'RAG 工程', recordCount: 80 }
  ],
  aiAnalysis: {
    summary: '本批次技能需求向 AI 工程集中',
    newSkillCount: 18,
    emergingSkills: ['Agent', 'RAG'],
    matchedSkillPoints: [
      { pointName: 'Java 后端开发', courseName: '软件工程', evidence: '岗位要求 Java、Spring Boot' }
    ],
    confidencePct: 94.6,
    confidenceBenchmarkGapPp: 3.1,
    newJobFamilyCount: 3,
    skillChanges: [{ skillName: '大模型应用开发', growthPct: 18.6 }]
  },
  aiStatus: 'OK',
  aiMessage: null
}

async function mountPanel(preview: ImportAnalysisPreview) {
  fetchAnalysisMock.mockResolvedValue(preview)
  const wrapper = mount(StepAnalysisPanel, { props: { taskId: 7 } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('StepAnalysisPanel', () => {
  it('AC-80 已完成任务展示四阶段完成与本批次指标', async () => {
    const wrapper = await mountPanel(COMPLETED)

    expect(wrapper.get('[data-testid="stage-NORMALIZE"]').text()).toContain('完成')
    expect(wrapper.get('[data-testid="stage-PREDICT"]').text()).toContain('完成')
    expect(wrapper.get('[data-testid="analysis-tag-total"]').text()).toBe('326')
    expect(wrapper.get('[data-testid="analysis-job-categories"]').text()).toBe('86')
    expect(wrapper.get('[data-testid="analysis-quality"]').text()).toBe('97.8%')
    expect(wrapper.get('[data-testid="analysis-model"]').text()).toBe('v3.6')
    expect(wrapper.get('[data-testid="analysis-top-skills"]').text()).toContain('大模型应用开发')
    expect(wrapper.get('[data-testid="analysis-top-skills"]').text()).toContain('120')
  })

  it('AC-80 分析中任务：阶段显示进行中/待开始并提示自动更新', async () => {
    const analyzing: ImportAnalysisPreview = {
      ...COMPLETED,
      status: 'ANALYZING',
      modelVersion: null,
      stages: [
        { code: 'NORMALIZE', name: '岗位标准化', status: 'DONE', detail: '岗位类别 86 类' },
        { code: 'SKILL_EXTRACT', name: '技能抽取', status: 'RUNNING', detail: '326 个标签' },
        { code: 'HEAT', name: '热度计算', status: 'PENDING', detail: '模型版本未记录' },
        { code: 'PREDICT', name: '趋势预测', status: 'PENDING', detail: '详见岗位与技能分析' }
      ]
    }
    const wrapper = await mountPanel(analyzing)

    expect(wrapper.text()).toContain('自动分析进行中')
    expect(wrapper.text()).toContain('阶段状态将自动更新')
    expect(wrapper.get('[data-testid="stage-SKILL_EXTRACT"]').text()).toContain('进行中')
    expect(wrapper.get('[data-testid="stage-HEAT"]').text()).toContain('待开始')
    expect(wrapper.get('[data-testid="analysis-model"]').text()).toBe('未记录')
    wrapper.unmount()
  })

  it('AC-80 分析失败显式提示，查看导入结果触发事件', async () => {
    const wrapper = await mountPanel({ ...COMPLETED, status: 'FAILED' })
    expect(wrapper.text()).toContain('自动分析失败')

    await wrapper.get('[data-testid="to-result"]').trigger('click')
    expect(wrapper.emitted('to-result')).toHaveLength(1)
  })

  it('AC-80 刷新重新请求分析结果', async () => {
    const wrapper = await mountPanel(COMPLETED)
    const before = fetchAnalysisMock.mock.calls.length

    await wrapper.get('[data-testid="analysis-refresh"]').trigger('click')
    await flushPromises()

    expect(fetchAnalysisMock.mock.calls.length).toBe(before + 1)
  })

  it('REQ-06 已完成任务支持重新分析，覆盖展示最新 AI 结果', async () => {
    const wrapper = await mountPanel(COMPLETED)
    const rerun = wrapper.get('[data-testid="analysis-rerun"]')
    runAnalysisMock.mockResolvedValue({
      ...COMPLETED,
      aiAnalysis: { ...COMPLETED.aiAnalysis!, confidencePct: 91.2 }
    })

    await rerun.trigger('click')
    await flushPromises()

    expect(runAnalysisMock).toHaveBeenCalledWith(7)
    expect(wrapper.get('[data-testid="analysis-confidence"]').text()).toBe('91.2%')
  })

  it('REQ-06 分析未完成时不展示重新分析按钮', async () => {
    const wrapper = await mountPanel({ ...COMPLETED, status: 'ANALYZING' })
    expect(wrapper.find('[data-testid="analysis-rerun"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it('REQ-06 展示大模型分析：新增技能、新兴技能、置信度与热度变化', async () => {
    const wrapper = await mountPanel(COMPLETED)

    expect(wrapper.get('[data-testid="analysis-tag-total"]').text()).toBe('326')
    expect(wrapper.text()).toContain('新增技能 18 项')
    expect(wrapper.get('[data-testid="analysis-emerging-skills"]').text()).toBe('2')
    expect(wrapper.text()).toContain('Agent、RAG')
    expect(wrapper.get('[data-testid="analysis-matched-skill-points"]').text())
      .toContain('Java 后端开发')
    expect(wrapper.get('[data-testid="analysis-matched-skill-points"]').text()).toContain('软件工程')
    expect(wrapper.get('[data-testid="analysis-emerging-list"]').text()).toContain('RAG')
    expect(wrapper.get('[data-testid="analysis-confidence"]').text()).toBe('94.6%')
    expect(wrapper.text()).toContain('高于基准 3.1pp')
    expect(wrapper.get('[data-testid="analysis-skill-changes"]').text()).toContain('+18.6%')
  })

  it('REQ-06 进入分析步骤后：已完成且未分析时自动触发 AI，并展示结果', async () => {
    const notRun: ImportAnalysisPreview = {
      ...COMPLETED,
      aiAnalysis: null,
      aiStatus: 'NOT_RUN',
      aiMessage: null
    }
    fetchAnalysisMock.mockResolvedValue(notRun)
    runAnalysisMock.mockResolvedValue(COMPLETED)

    const wrapper = mount(StepAnalysisPanel, { props: { taskId: 7 } })
    await flushPromises()

    expect(runAnalysisMock).toHaveBeenCalledWith(7)
    expect(wrapper.get('[data-testid="analysis-tag-total"]').text()).toBe('326')
    expect(wrapper.find('[data-testid="analysis-run"]').exists()).toBe(false)
  })

  it('REQ-06 已分析结果不自动重复调用，且不再展示手动分析按钮', async () => {
    const wrapper = await mountPanel(COMPLETED)
    expect(runAnalysisMock).not.toHaveBeenCalled()
    expect(wrapper.find('[data-testid="analysis-run"]').exists()).toBe(false)
  })

  it('AC-80 打标进行中热更新：轮询刷新阶段，完成后自动触发 AI 分析', async () => {
    vi.useFakeTimers()
    try {
      const analyzing: ImportAnalysisPreview = {
        ...COMPLETED,
        status: 'ANALYZING',
        aiAnalysis: null,
        aiStatus: 'NOT_RUN',
        stages: [
          { code: 'NORMALIZE', name: '岗位标准化', status: 'DONE', detail: '岗位类别 86 类' },
          { code: 'SKILL_EXTRACT', name: '技能抽取', status: 'RUNNING', detail: '0 个标签' },
          { code: 'HEAT', name: '热度计算', status: 'PENDING', detail: '模型版本未记录' },
          { code: 'PREDICT', name: '趋势预测', status: 'PENDING', detail: '详见岗位与技能分析' }
        ]
      }
      const completedNotRun: ImportAnalysisPreview = {
        ...COMPLETED,
        aiAnalysis: null,
        aiStatus: 'NOT_RUN'
      }
      fetchAnalysisMock.mockResolvedValueOnce(analyzing)
      fetchAnalysisMock.mockResolvedValue(completedNotRun)
      runAnalysisMock.mockResolvedValue(COMPLETED)

      const wrapper = mount(StepAnalysisPanel, { props: { taskId: 7 } })
      await vi.advanceTimersByTimeAsync(0)

      expect(wrapper.get('[data-testid="stage-SKILL_EXTRACT"]').text()).toContain('进行中')

      await vi.advanceTimersByTimeAsync(3000)
      await vi.advanceTimersByTimeAsync(0)

      expect(fetchAnalysisMock.mock.calls.length).toBeGreaterThanOrEqual(2)
      expect(runAnalysisMock).toHaveBeenCalledWith(7)
      expect(wrapper.get('[data-testid="stage-SKILL_EXTRACT"]').text()).toContain('完成')
      wrapper.unmount()
    } finally {
      vi.useRealTimers()
    }
  })
})
