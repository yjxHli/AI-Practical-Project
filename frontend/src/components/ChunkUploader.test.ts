import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { completeUpload, fetchUploadStatus, initUpload, uploadChunk } from '../api/imports'
import { parseImportFile } from '../utils/importFilePreview'
import ChunkUploader from './ChunkUploader.vue'

/**
 * T327：上传步骤交互测试（AC-86/AC-87/AC-100）。
 * 选择文件后先本地解析并展示预览（≤50MB），不立即上传；点击“下一步：字段映射”才执行分片上传。
 */

vi.mock('../api/imports', () => ({
  initUpload: vi.fn(),
  fetchUploadStatus: vi.fn(),
  uploadChunk: vi.fn(),
  completeUpload: vi.fn()
}))

vi.mock('../utils/importFilePreview', () => ({
  parseImportFile: vi.fn()
}))

const initUploadMock = vi.mocked(initUpload)
const statusMock = vi.mocked(fetchUploadStatus)
const uploadChunkMock = vi.mocked(uploadChunk)
const completeUploadMock = vi.mocked(completeUpload)
const parseImportFileMock = vi.mocked(parseImportFile)

const TASK = {
  id: 7,
  taskCode: 'IMP-20261201-003',
  fileName: 'jobs.xlsx',
  fileSizeBytes: 3,
  totalRecords: 2,
  status: 'PENDING',
  companyIndustries: []
}

function mountUploader() {
  const pinia = createPinia()
  setActivePinia(pinia)
  return mount(ChunkUploader, { global: { plugins: [pinia] } })
}

async function selectFile(selectorWrapper: ReturnType<typeof mountUploader>, file: File) {
  const input = selectorWrapper.get('[data-testid="file-input"]')
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
}

beforeEach(() => {
  vi.clearAllMocks()
  parseImportFileMock.mockResolvedValue({
    kind: 'parsed',
    rowCount: 2,
    columnCount: 4,
    headers: ['公司名称', '岗位名称', '工作城市', '发布日期'],
    missingRequiredFields: ['行业分类', '技能要求']
  })
})

describe('ChunkUploader', () => {
  it('选择文件后展示文件名/大小/已就绪与本地解析预览，且不立即上传', async () => {
    const wrapper = mountUploader()

    await selectFile(wrapper, new File(['abc'], 'jobs.xlsx'))
    await flushPromises()

    expect(wrapper.get('[data-testid="file-card-name"]').text()).toBe('jobs.xlsx')
    expect(wrapper.get('[data-testid="file-card-size"]').text()).toBe('1 KB')
    expect(wrapper.get('[data-testid="file-card-status"]').text()).toBe('已就绪')
    expect(wrapper.get('[data-testid="file-parse-info"]').text()).toContain('2 行')
    expect(wrapper.get('[data-testid="file-parse-info"]').text()).toContain('缺少必填字段')
    expect(initUploadMock).not.toHaveBeenCalled()
  })

  it('AC-100 超过 50MB 不本地解析：提示转后台，超过 500MB 提示分批处理', async () => {
    parseImportFileMock.mockResolvedValue({ kind: 'skipped', batch: true })
    const wrapper = mountUploader()
    const big = new File(['x'], 'jobs.csv')
    Object.defineProperty(big, 'size', { value: 600 * 1024 * 1024 })

    await selectFile(wrapper, big)
    await flushPromises()

    const limit = wrapper.get('[data-testid="file-parse-limit"]').text()
    expect(limit).toContain('解析由后台处理')
    expect(limit).toContain('500MB 分批处理')
  })

  it('AC-100 浏览器端解析失败：显式兜底提示且禁止进入下一步', async () => {
    parseImportFileMock.mockResolvedValue({
      kind: 'failed',
      reason: '前端解析受限，请转后台处理：文件损坏'
    })
    const wrapper = mountUploader()

    await selectFile(wrapper, new File(['abc'], 'jobs.json'))
    await flushPromises()

    expect(wrapper.get('[data-testid="file-parse-error"]').text()).toContain('请转后台处理')
    expect(wrapper.get('[data-testid="to-mapping"]').attributes('disabled')).toBeDefined()
  })

  it('未选择文件时“下一步”禁用', () => {
    const wrapper = mountUploader()

    expect(wrapper.get('[data-testid="to-mapping"]').attributes('disabled')).toBeDefined()
  })

  it('点击下一步才执行分片上传，完成后抛出 completed 任务', async () => {
    initUploadMock.mockResolvedValue({ uploadId: 'u1', chunkSize: 1024 })
    statusMock.mockResolvedValue({ uploadedSeqs: [] })
    uploadChunkMock.mockResolvedValue({ uploadedSeqs: [0] })
    completeUploadMock.mockResolvedValue(TASK)
    const wrapper = mountUploader()
    await selectFile(wrapper, new File(['abc'], 'jobs.xlsx'))
    await flushPromises()

    await wrapper.get('[data-testid="to-mapping"]').trigger('click')
    await flushPromises()

    expect(initUploadMock).toHaveBeenCalledTimes(1)
    expect(uploadChunkMock).toHaveBeenCalledTimes(1)
    expect(completeUploadMock).toHaveBeenCalledWith('u1')
    expect(wrapper.emitted('completed')?.[0]?.[0]).toEqual(TASK)
  })
})
