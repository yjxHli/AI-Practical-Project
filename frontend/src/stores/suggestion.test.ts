import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  adoptSuggestion,
  fetchSuggestionTask,
  fetchSuggestions,
  generateSuggestions,
  preCheckSuggestion,
  type SuggestionEstimate,
  type SuggestionItem,
  type SuggestionList,
  type SuggestionTaskProgress
} from '../api/suggestions'
import { ApiError } from '../types/api'
import { useSuggestionStore } from './suggestion'

/**
 * T233：前端 suggestion store 测试（生成预估/任务进度轮询、完成与失败显式、采纳流转与 409、筛选联动）。
 * 依据：spec.md#REQ-19、REQ-21、AC-24、AC-26；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

vi.mock('../api/suggestions', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/suggestions')>()
  return {
    ...actual,
    preCheckSuggestion: vi.fn(),
    generateSuggestions: vi.fn(),
    fetchSuggestionTask: vi.fn(),
    fetchSuggestions: vi.fn(),
    adoptSuggestion: vi.fn()
  }
})

const preCheckMock = vi.mocked(preCheckSuggestion)
const generateMock = vi.mocked(generateSuggestions)
const progressMock = vi.mocked(fetchSuggestionTask)
const listMock = vi.mocked(fetchSuggestions)
const adoptMock = vi.mocked(adoptSuggestion)

const COMMAND = {
  academicYear: '2025-2026',
  versionNo: 'V1',
  periodType: 'QUARTER' as const,
  periodValue: '2026Q3',
  scopes: ['DIRECTION' as const],
  remark: ''
}

const ITEM: SuggestionItem = {
  id: 1,
  adjNo: 'ADJ-20261130-001',
  type: '知识技能点',
  priority: '高',
  description: '新增技能点：Java',
  dataTags: ['Java'],
  source: '岗位技能需求：Java',
  confidence: null,
  status: '待确认',
  owner: '软件学院',
  targetGrade: '2025级',
  impact: '软件工程专业',
  version: 1
}

const OTHER: SuggestionItem = { ...ITEM, id: 2, adjNo: 'ADJ-20261130-002', description: '课程内容更新' }

const LIST: SuggestionList = {
  stats: {
    total: 2,
    directionCount: 0,
    courseContentCount: 1,
    skillPointCount: 1,
    highPriorityCount: 0,
    directionNewCount: 0,
    directionOptimizeCount: 0,
    courseNewCount: 0,
    courseRefactorCount: 0
  },
  items: [ITEM, OTHER]
}

const RUNNING: SuggestionTaskProgress = {
  taskId: 'SUG-1',
  status: 'RUNNING',
  progressPercent: 40,
  message: '生成中',
  createdAt: '2026-11-30T10:00:00'
}

const COMPLETED: SuggestionTaskProgress = { ...RUNNING, status: 'COMPLETED', progressPercent: 100, message: '生成完成' }
const FAILED: SuggestionTaskProgress = { ...RUNNING, status: 'FAILED', progressPercent: 40, message: 'AI 服务不可用' }

const sleep = vi.fn().mockResolvedValue(undefined)

beforeEach(() => {
  setActivePinia(createPinia())
  vi.clearAllMocks()
})

describe('suggestion store', () => {
  it('AC-24 生成前预估：展示预计条数、耗时与样本量', async () => {
    const estimate: SuggestionEstimate = { estimatedCount: 6, estimatedDurationSeconds: 12, sampleSize: 300 }
    preCheckMock.mockResolvedValue(estimate)
    const store = useSuggestionStore()

    await store.preCheck(COMMAND)

    expect(preCheckMock).toHaveBeenCalledWith(COMMAND)
    expect(store.estimate).toEqual(estimate)
    expect(store.estimating).toBe(false)
    expect(store.estimateError).toBeNull()
  })

  it('AC-24 预估接口不可用：显式错误态并保留 traceId', async () => {
    preCheckMock.mockRejectedValue(
      new ApiError('SERVICE_UNAVAILABLE', '依赖服务暂不可用，请稍后重试', 503, 'trace-503')
    )
    const store = useSuggestionStore()

    await store.preCheck(COMMAND)

    expect(store.estimate).toBeNull()
    expect(store.estimateError).toEqual({
      message: '依赖服务暂不可用，请稍后重试',
      code: 'SERVICE_UNAVAILABLE',
      traceId: 'trace-503'
    })
  })

  it('AC-24 异步生成：发起任务后轮询进度，完成时状态为 COMPLETED 且进度 100', async () => {
    generateMock.mockResolvedValue({ taskId: 'SUG-1' })
    progressMock.mockResolvedValueOnce(RUNNING).mockResolvedValueOnce(COMPLETED)
    const store = useSuggestionStore()

    await store.generate(COMMAND, { intervalMs: 1, sleep })

    expect(generateMock).toHaveBeenCalledWith(COMMAND)
    expect(progressMock).toHaveBeenNthCalledWith(1, 'SUG-1')
    expect(progressMock).toHaveBeenNthCalledWith(2, 'SUG-1')
    expect(store.task?.status).toBe('COMPLETED')
    expect(store.task?.progressPercent).toBe(100)
    expect(store.generating).toBe(false)
    expect(store.taskError).toBeNull()
  })

  it('AC-24 生成任务失败：显式失败提示，不标记为完成', async () => {
    generateMock.mockResolvedValue({ taskId: 'SUG-1' })
    progressMock.mockResolvedValue(FAILED)
    const store = useSuggestionStore()

    await store.generate(COMMAND, { intervalMs: 1, sleep })

    expect(store.task?.status).toBe('FAILED')
    expect(store.taskError).toEqual({ message: 'AI 服务不可用', code: 'TASK_FAILED' })
    expect(store.generating).toBe(false)
  })

  it('AC-24 生成发起失败：错误映射保留 code 与 traceId', async () => {
    generateMock.mockRejectedValue(new ApiError('PARAM_INVALID', '无可分析数据', 400, 'trace-400'))
    const store = useSuggestionStore()

    await store.generate(COMMAND, { intervalMs: 1, sleep })

    expect(store.taskError).toEqual({ message: '无可分析数据', code: 'PARAM_INVALID', traceId: 'trace-400' })
    expect(store.generating).toBe(false)
  })

  it('AC-47 类型/状态筛选联动：按新条件请求并更新统计卡与清单', async () => {
    listMock.mockResolvedValue(LIST)
    const store = useSuggestionStore()
    store.setFilter({ type: 'SKILL_POINT', status: 'PENDING' })

    await store.loadList()

    expect(listMock).toHaveBeenCalledWith({ type: 'SKILL_POINT', status: 'PENDING' })
    expect(store.stats).toEqual(LIST.stats)
    expect(store.items).toEqual(LIST.items)
  })

  it('AC-47 重置筛选恢复全量查询', async () => {
    listMock.mockResolvedValue(LIST)
    const store = useSuggestionStore()
    store.setFilter({ type: 'DIRECTION', status: 'PENDING' })

    store.resetFilter()
    await store.loadList()

    expect(listMock).toHaveBeenCalledWith({})
  })

  it('AC-26 逐条采纳：仅该条状态变为已确认，其余条目不变', async () => {
    listMock.mockResolvedValue(LIST)
    adoptMock.mockResolvedValue({ ...ITEM, status: '已确认', version: 2 })
    const store = useSuggestionStore()
    await store.loadList()

    await store.adopt(1)

    expect(adoptMock).toHaveBeenCalledWith(1)
    expect(store.items[0]?.status).toBe('已确认')
    expect(store.items[0]?.version).toBe(2)
    expect(store.items[1]).toEqual(OTHER)
    expect(store.adoptError).toBeNull()
    expect(store.adoptingId).toBeNull()
  })

  it('AC-26 采纳冲突 409：提示并发冲突并保留原状态', async () => {
    listMock.mockResolvedValue(LIST)
    adoptMock.mockRejectedValue(
      new ApiError('CONFLICT', '建议已被其他操作更新，请刷新后重试', 409, 'trace-409')
    )
    const store = useSuggestionStore()
    await store.loadList()

    await store.adopt(1)

    expect(store.adoptError).toEqual({
      message: '建议已被其他操作更新，请刷新后重试',
      code: 'CONFLICT',
      traceId: 'trace-409'
    })
    expect(store.items[0]?.status).toBe('待确认')
    expect(store.adoptingId).toBeNull()
  })
})
