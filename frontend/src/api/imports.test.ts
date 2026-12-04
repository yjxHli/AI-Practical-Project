import { AxiosError, type AxiosAdapter, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { http } from './http'
import { completeUpload, fetchUploadStatus, initUpload, uploadChunk } from './imports'
import { ApiError } from '../types/api'

/**
 * T098：前端导入 API 测试（分片上传、断点查询、超限 413 显式文案、任务创建回显）。
 * 依据：spec.md#REQ-03、AC-86、AC-87；plan.md#3.3 唯一 HTTP 出口、#3.2 上传接口表。
 */

const originalAdapter = http.defaults.adapter

interface Captured {
  config?: AxiosRequestConfig
}

function respond(status: number, body: unknown, captured: Captured = {}): AxiosAdapter {
  return async (config): Promise<AxiosResponse> => {
    captured.config = config
    const response: AxiosResponse = { data: body, status, statusText: String(status), headers: {}, config }
    if (status >= 200 && status < 300) {
      return response
    }
    throw new AxiosError(`Request failed with status code ${status}`, String(status), config, {}, response)
  }
}

function useAdapter(adapter: AxiosAdapter): void {
  http.defaults.adapter = adapter
}

afterEach(() => {
  http.defaults.adapter = originalAdapter
  localStorage.clear()
})

describe('imports api', () => {
  it('AC-86 分片上传：init 提交文件名/大小/断点指纹，chunk 以 FormData 上传，complete 返回任务编码', async () => {
    const initCaptured: Captured = {}
    useAdapter(
      respond(
        200,
        {
          code: '0',
          message: '操作成功',
          data: { uploadId: 'u1', chunkSize: 10 * 1024 * 1024 },
          traceId: 'trace-init'
        },
        initCaptured
      )
    )

    const init = await initUpload({ fileName: 'jobs.xlsx', fileSize: 25, md5: 'jobs.xlsx:25:1700000000000' })

    expect(init).toEqual({ uploadId: 'u1', chunkSize: 10 * 1024 * 1024 })
    expect(initCaptured.config?.url).toBe('/imports/upload/init')
    expect(initCaptured.config?.method).toBe('post')
    expect(JSON.parse(String(initCaptured.config?.data))).toEqual({
      fileName: 'jobs.xlsx',
      fileSize: 25,
      md5: 'jobs.xlsx:25:1700000000000'
    })

    const chunkCaptured: Captured = {}
    useAdapter(
      respond(
        200,
        { code: '0', message: '操作成功', data: { uploadedSeqs: [0] }, traceId: 'trace-chunk' },
        chunkCaptured
      )
    )

    await uploadChunk('u1', 0, new Blob(['abc']))

    expect(chunkCaptured.config?.url).toBe('/imports/upload/chunk')
    expect(chunkCaptured.config?.method).toBe('put')
    const form = chunkCaptured.config?.data as FormData
    expect(form.get('uploadId')).toBe('u1')
    expect(form.get('seq')).toBe('0')
    expect(form.get('file')).toBeInstanceOf(Blob)

    const statusCaptured: Captured = {}
    useAdapter(
      respond(
        200,
        { code: '0', message: '操作成功', data: { uploadedSeqs: [0] }, traceId: 'trace-status' },
        statusCaptured
      )
    )

    await expect(fetchUploadStatus('u1')).resolves.toEqual({ uploadedSeqs: [0] })
    expect(statusCaptured.config?.url).toBe('/imports/upload/u1/status')
    expect(statusCaptured.config?.method).toBe('get')

    const completeCaptured: Captured = {}
    useAdapter(
      respond(
        200,
        {
          code: '0',
          message: '操作成功',
          data: {
            id: 7,
            taskCode: 'IMP-20261127-001',
            fileName: 'jobs.xlsx',
            fileSizeBytes: 25,
            totalRecords: 2,
            status: 'PENDING',
            companyIndustries: []
          },
          traceId: 'trace-complete'
        },
        completeCaptured
      )
    )

    const task = await completeUpload('u1')

    expect(task.id).toBe(7)
    expect(task.taskCode).toBe('IMP-20261127-001')
    expect(task.status).toBe('PENDING')
    expect(completeCaptured.config?.url).toBe('/imports/upload/u1/complete')
    expect(completeCaptured.config?.method).toBe('post')
  })

  it('AC-86 超过 3GB：413 显式拒绝，ApiError 保留超限 code 与文案', async () => {
    useAdapter(
      respond(413, {
        code: 'PAYLOAD_TOO_LARGE',
        message: '文件超过大小上限（3GB）',
        data: null,
        traceId: 'trace-413'
      })
    )

    const error = await initUpload({ fileName: 'big.xlsx', fileSize: 4_000_000_000, md5: 'big' }).catch(
      (e: unknown) => e
    )

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({
      code: 'PAYLOAD_TOO_LARGE',
      httpStatus: 413,
      message: '文件超过大小上限（3GB）',
      traceId: 'trace-413'
    })
  })
})
