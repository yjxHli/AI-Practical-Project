import { AxiosError, type AxiosAdapter, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { http } from './http'
import {
  adoptSuggestion,
  fetchSuggestionTask,
  fetchSuggestions,
  generateSuggestions,
  preCheckSuggestion,
  type SuggestionGenCommand,
  type SuggestionItem,
  type SuggestionList,
  type SuggestionTaskProgress
} from './suggestions'

/**
 * T233：前端 suggestions API 测试（生成预估/发起、进度轮询、清单筛选、采纳与 409 冲突、错误映射）。
 * 依据：spec.md#REQ-19、REQ-21、AC-24、AC-26；plan.md#3.3 唯一 HTTP 出口。
 */

const originalAdapter = http.defaults.adapter

interface Captured {
  config?: AxiosRequestConfig
}

function respond(status: number, body: unknown, captured: Captured = {}): AxiosAdapter {
  return async (config): Promise<AxiosResponse> => {
    captured.config = config
    const response: AxiosResponse = {
      data: body,
      status,
      statusText: String(status),
      headers: {},
      config
    }
    if (status >= 200 && status < 300) {
      return response
    }
    throw new AxiosError(`Request failed with status code ${status}`, String(status), config, {}, response)
  }
}

afterEach(() => {
  http.defaults.adapter = originalAdapter
  localStorage.clear()
})

const COMMAND: SuggestionGenCommand = {
  academicYear: '2025-2026',
  versionNo: 'V1',
  periodType: 'QUARTER',
  periodValue: '2026Q3',
  scopes: ['DIRECTION', 'SKILL_POINT'],
  remark: '聚焦软件方向'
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

describe('suggestions api', () => {
  it('AC-24 生成前预估：POST /suggestions/pre-check 携带目标体系/周期/范围/补充说明', async () => {
    const captured: Captured = {}
    const estimate = { estimatedCount: 6, estimatedDurationSeconds: 12, sampleSize: 300 }
    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: estimate, traceId: 't1' }, captured)

    const result = await preCheckSuggestion(COMMAND)

    expect(result).toEqual(estimate)
    expect(captured.config?.url).toBe('/suggestions/pre-check')
    expect(captured.config?.method).toBe('post')
    expect(JSON.parse(String(captured.config?.data))).toEqual(COMMAND)
  })

  it('AC-24 发起生成返回 taskId，进度轮询返回当前状态与百分比', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(200, {
      code: '0',
      message: '操作成功',
      data: { taskId: 'SUG-abc' },
      traceId: 't2'
    }, captured)

    await expect(generateSuggestions(COMMAND)).resolves.toEqual({ taskId: 'SUG-abc' })
    expect(captured.config?.url).toBe('/suggestions/generate')
    expect(captured.config?.method).toBe('post')

    const progress: SuggestionTaskProgress = {
      taskId: 'SUG-abc',
      status: 'COMPLETED',
      progressPercent: 100,
      message: '生成完成',
      createdAt: '2026-11-30T10:00:00'
    }
    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: progress, traceId: 't3' }, captured)

    await expect(fetchSuggestionTask('SUG-abc')).resolves.toEqual(progress)
    expect(captured.config?.url).toBe('/suggestions/tasks/SUG-abc')
    expect(captured.config?.method).toBe('get')
  })

  it('AC-24 进度任务不存在：保留语义化 code 与 traceId，不伪造完成', async () => {
    http.defaults.adapter = respond(404, {
      code: 'NOT_FOUND',
      message: '建议生成任务不存在: SUG-404',
      data: null,
      traceId: 'trace-404'
    })

    await expect(fetchSuggestionTask('SUG-404')).rejects.toMatchObject({
      code: 'NOT_FOUND',
      httpStatus: 404,
      traceId: 'trace-404'
    })
  })

  it('AC-47 清单按类型/状态筛选下发参数，统计卡与条目一并解析', async () => {
    const captured: Captured = {}
    const list: SuggestionList = {
      stats: {
        total: 3,
        directionCount: 1,
        courseContentCount: 1,
        skillPointCount: 1,
        highPriorityCount: 0,
        directionNewCount: 0,
        directionOptimizeCount: 0,
        courseNewCount: 0,
        courseRefactorCount: 0
      },
      items: [ITEM]
    }
    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: list, traceId: 't4' }, captured)

    await expect(fetchSuggestions({ type: 'SKILL_POINT', status: 'PENDING' })).resolves.toEqual(list)
    expect(captured.config?.url).toBe('/suggestions')
    expect(captured.config?.method).toBe('get')
    expect(captured.config?.params).toEqual({ type: 'SKILL_POINT', status: 'PENDING' })
  })

  it('AC-47 未筛选时不上送空字符串参数', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(200, {
      code: '0',
      message: '操作成功',
      data: { stats: { total: 0, directionCount: 0, courseContentCount: 0, skillPointCount: 0 }, items: [] },
      traceId: 't5'
    }, captured)

    await fetchSuggestions({})

    expect(captured.config?.params).toEqual({})
  })

  it('AC-26 采纳建议：POST /suggestions/{id}/adopt 返回已确认条目', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(200, {
      code: '0',
      message: '操作成功',
      data: { ...ITEM, status: '已确认', version: 2 },
      traceId: 't6'
    }, captured)

    const adopted = await adoptSuggestion(1)

    expect(adopted.status).toBe('已确认')
    expect(adopted.version).toBe(2)
    expect(captured.config?.url).toBe('/suggestions/1/adopt')
    expect(captured.config?.method).toBe('post')
  })

  it('AC-26 采纳冲突 409：保留语义化 code 与 traceId', async () => {
    http.defaults.adapter = respond(409, {
      code: 'CONFLICT',
      message: '建议已被其他操作更新，请刷新后重试',
      data: null,
      traceId: 'trace-409'
    })

    await expect(adoptSuggestion(1)).rejects.toMatchObject({
      code: 'CONFLICT',
      httpStatus: 409,
      traceId: 'trace-409'
    })
  })
})
