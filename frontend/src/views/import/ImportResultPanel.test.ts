import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchImportResult, type ImportResult } from '../../api/imports'
import ImportResultPanel from './ImportResultPanel.vue'

/**
 * T104：导入结果面板测试（四统计标签、岗位分页五字段、四质量指标、“标注进行中”占位）。
 * 依据：spec.md#REQ-06、AC-80、INV-09、UH-09；plan.md#3.2 ImportResultVO。
 */

vi.mock('../../api/imports', () => ({
  fetchImportResult: vi.fn()
}))

const fetchImportResultMock = vi.mocked(fetchImportResult)

function result(overrides: Partial<ImportResult> = {}): ImportResult {
  return {
    totalRecords: 1000,
    validRecords: 900,
    duplicateRecords: 80,
    missingFieldRecords: 20,
    jobPage: {
      records: [
        {
          jobName: 'Java开发工程师',
          city: '南京',
          salary: '15-25K',
          rawTags: ['Java', 'Spring'],
          validated: true
        },
        {
          jobName: '数据开发工程师',
          city: '苏州',
          salary: '18-30K',
          rawTags: [],
          validated: false
        }
      ],
      total: 25
    },
    quality: {
      requiredFieldCompleteRate: 98.5,
      duplicateJobCount: 80,
      abnormalSalaryCount: 3,
      tagNormalizationRate: '标注进行中'
    },
    ...overrides
  }
}

async function mountPanel(payload: ImportResult = result()) {
  fetchImportResultMock.mockResolvedValue(payload)
  const wrapper = mount(ImportResultPanel, { props: { taskId: 7 } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  // 结果面板在“标注进行中”时会轮询，统一用假定时器避免跨用例定时器泄漏。
  vi.useFakeTimers()
})

afterEach(() => {
  vi.useRealTimers()
})

describe('ImportResultPanel', () => {
  it('AC-80 顶部四个统计标签且口径为本次导入批次（ASM-09）', async () => {
    const wrapper = await mountPanel()

    expect(fetchImportResultMock).toHaveBeenCalledWith(7, 1, 10)
    expect(wrapper.get('[data-testid="result-scope"]').text()).toContain('本次导入批次')
    expect(wrapper.get('[data-testid="stat-total"]').text()).toContain('1000')
    expect(wrapper.get('[data-testid="stat-valid"]').text()).toContain('900')
    expect(wrapper.get('[data-testid="stat-duplicate"]').text()).toContain('80')
    expect(wrapper.get('[data-testid="stat-missing"]').text()).toContain('20')
  })

  it('AC-80 岗位分页列表：展示岗位名称、城市、月薪、原始技能标签、校验是否通过', async () => {
    const wrapper = await mountPanel()

    const firstRow = wrapper.get('[data-testid="job-row-0"]').text()
    expect(firstRow).toContain('Java开发工程师')
    expect(firstRow).toContain('南京')
    expect(firstRow).toContain('15-25K')
    expect(firstRow).toContain('Java / Spring')
    expect(firstRow).toContain('通过')

    expect(wrapper.get('[data-testid="job-row-1"]').text()).toContain('待复核')
  })

  it('AC-80 打标未完成：技能标签归一化完整度显式展示“标注进行中”，不展示数值（INV-09/UH-09）', async () => {
    const wrapper = await mountPanel()

    const tagQuality = wrapper.get('[data-testid="quality-tag-normalization"]')
    expect(tagQuality.text()).toContain('标注进行中')
    expect(tagQuality.text()).not.toContain('%')
    expect(wrapper.get('[data-testid="quality-required"]').text()).toContain('98.5%')
    expect(wrapper.get('[data-testid="quality-duplicates"]').text()).toContain('80')
    expect(wrapper.get('[data-testid="quality-abnormal-salary"]').text()).toContain('3')
  })

  it('AC-80 打标完成：技能标签归一化完整度按百分比展示', async () => {
    const wrapper = await mountPanel(
      result({
        quality: {
          requiredFieldCompleteRate: 100,
          duplicateJobCount: 0,
          abnormalSalaryCount: 0,
          tagNormalizationRate: 87.5
        }
      })
    )

    expect(wrapper.get('[data-testid="quality-tag-normalization"]').text()).toContain('87.5%')
  })

  it('AC-80 岗位分页：翻页按页码重新查询并刷新列表', async () => {
    const wrapper = await mountPanel()

    fetchImportResultMock.mockResolvedValue(
      result({
        jobPage: {
          records: [
            {
              jobName: '测试开发工程师',
              city: '杭州',
              salary: '12-20K',
              rawTags: ['Python'],
              validated: true
            }
          ],
          total: 25
        }
      })
    )

    await wrapper.get('[data-testid="job-next-page"]').trigger('click')
    await flushPromises()

    expect(fetchImportResultMock).toHaveBeenLastCalledWith(7, 2, 10)
    expect(wrapper.get('[data-testid="job-row-0"]').text()).toContain('测试开发工程师')
    expect(wrapper.get('[data-testid="job-page-info"]').text()).toContain('2/3')
  })

  it('AC-80/INV-09 异步打标完成后自动刷新，无需手动翻页即可展示归一化数值', async () => {
    vi.useFakeTimers()
    fetchImportResultMock
      .mockResolvedValueOnce(result())
      .mockResolvedValueOnce(
        result({
          quality: {
            requiredFieldCompleteRate: 100,
            duplicateJobCount: 0,
            abnormalSalaryCount: 0,
            tagNormalizationRate: 87.5
          }
        })
      )

    const wrapper = mount(ImportResultPanel, { props: { taskId: 7 } })
    await flushPromises()
    expect(wrapper.get('[data-testid="quality-tag-normalization"]').text()).toContain('标注进行中')

    await vi.advanceTimersByTimeAsync(3000)
    await flushPromises()

    expect(fetchImportResultMock).toHaveBeenCalledTimes(2)
    expect(wrapper.get('[data-testid="quality-tag-normalization"]').text()).toContain('87.5%')
    wrapper.unmount()
  })

  it('AC-80/INV-09 打标超时后显式提示手动刷新，不无限轮询', async () => {
    vi.useFakeTimers()
    fetchImportResultMock.mockResolvedValue(result())

    const wrapper = mount(ImportResultPanel, { props: { taskId: 7 } })
    await flushPromises()

    await vi.advanceTimersByTimeAsync(183_000)
    await flushPromises()

    expect(wrapper.get('[data-testid="result-refresh-hint"]').text()).toContain('请稍后手动刷新')
    const callsAtTimeout = fetchImportResultMock.mock.calls.length
    await vi.advanceTimersByTimeAsync(30_000)
    await flushPromises()
    expect(fetchImportResultMock.mock.calls.length).toBe(callsAtTimeout)
    wrapper.unmount()
  })
})
