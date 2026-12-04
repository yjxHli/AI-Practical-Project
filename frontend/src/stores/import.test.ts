import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { completeUpload, fetchUploadStatus, initUpload, uploadChunk } from '../api/imports'
import { ApiError } from '../types/api'
import { MAX_FILE_SIZE_BYTES, useImportStore } from './import'

/**
 * T098：前端 import store 测试（超限拒绝、分片进度、断点续传、任务回显）。
 * 依据：spec.md#REQ-03、AC-86、AC-87；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

vi.mock('../api/imports', () => ({
  initUpload: vi.fn(),
  uploadChunk: vi.fn(),
  fetchUploadStatus: vi.fn(),
  completeUpload: vi.fn()
}))

const initMock = vi.mocked(initUpload)
const uploadChunkMock = vi.mocked(uploadChunk)
const fetchUploadStatusMock = vi.mocked(fetchUploadStatus)
const completeUploadMock = vi.mocked(completeUpload)

const TASK = {
  id: 7,
  taskCode: 'IMP-20261127-001',
  fileName: 'jobs.xlsx',
  fileSizeBytes: 25,
  totalRecords: 2,
  status: 'PENDING',
  companyIndustries: []
}

function fakeFile(name: string, size: number): File {
  const file = new File(['x'], name)
  Object.defineProperty(file, 'size', { value: size })
  return file
}

beforeEach(() => {
  setActivePinia(createPinia())
  vi.clearAllMocks()
})

describe('import store', () => {
  it('AC-86 超过 3GB：显式拒绝并提示超限，不发起上传', async () => {
    const store = useImportStore()

    const task = await store.start(fakeFile('big.xlsx', MAX_FILE_SIZE_BYTES + 1))

    expect(task).toBeNull()
    expect(store.phase).toBe('failed')
    expect(store.errorMessage).toContain('3GB')
    expect(initMock).not.toHaveBeenCalled()
  })

  it('AC-86 服务端 413：显式展示超限文案并进入失败态，不继续分片', async () => {
    initMock.mockRejectedValue(
      new ApiError('PAYLOAD_TOO_LARGE', '文件超过大小上限（3GB）', 413)
    )
    const store = useImportStore()

    const task = await store.start(fakeFile('jobs.xlsx', 1024))

    expect(task).toBeNull()
    expect(store.phase).toBe('failed')
    expect(store.errorMessage).toContain('3GB')
    expect(uploadChunkMock).not.toHaveBeenCalled()
  })

  it('AC-86 分片上传：按服务端分片大小顺序上传并更新进度，完成后回显任务编码', async () => {
    initMock.mockResolvedValue({ uploadId: 'u1', chunkSize: 10 * 1024 * 1024 })
    fetchUploadStatusMock.mockResolvedValue({ uploadedSeqs: [] })
    uploadChunkMock.mockResolvedValue({ uploadedSeqs: [] })
    completeUploadMock.mockResolvedValue(TASK)
    const store = useImportStore()

    const task = await store.start(fakeFile('jobs.xlsx', 25 * 1024 * 1024))

    expect(uploadChunkMock.mock.calls.map((call) => call[1])).toEqual([0, 1, 2])
    expect(store.progress).toBe(100)
    expect(store.phase).toBe('completed')
    expect(task?.taskCode).toBe('IMP-20261127-001')
    expect(store.task?.taskCode).toBe('IMP-20261127-001')
  })

  it('AC-86 断点续传：沿用 uploadId 跳过已上传分片，中断后继续仅补传剩余分片', async () => {
    initMock.mockResolvedValue({ uploadId: 'u1', chunkSize: 10 })
    fetchUploadStatusMock.mockResolvedValue({ uploadedSeqs: [0] })
    uploadChunkMock
      .mockResolvedValueOnce({ uploadedSeqs: [0, 1] })
      .mockRejectedValueOnce(new ApiError('NETWORK_ERROR', '网络连接异常'))
    const store = useImportStore()
    const file = fakeFile('jobs.xlsx', 30)

    const failed = await store.start(file).catch((error: unknown) => error)

    expect(failed).toBeInstanceOf(ApiError)
    expect(store.phase).toBe('interrupted')
    expect(store.errorMessage).toContain('继续上传')
    expect(store.uploadedSeqs).toEqual([0, 1])

    uploadChunkMock.mockResolvedValue({ uploadedSeqs: [0, 1, 2] })
    completeUploadMock.mockResolvedValue(TASK)

    const task = await store.resume(file)

    expect(uploadChunkMock.mock.calls.map((call) => call[1])).toEqual([1, 2, 2])
    expect(store.phase).toBe('completed')
    expect(task?.taskCode).toBe('IMP-20261127-001')
  })
})
