import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  completeUpload,
  fetchUploadStatus,
  initUpload,
  uploadChunk,
  type ImportTaskResult
} from '../api/imports'

/**
 * 导入上传 Store：分片进度、断点续传、超限显式拒绝与任务回显（不写业务规则，仅编排 API）。
 * Implements: spec.md#REQ-03、NFR-07、AC-86、AC-87；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

/** 单文件上限 3GB（NFR-07，与后端 import.max-file-size 一致）。 */
export const MAX_FILE_SIZE_BYTES = 3 * 1024 * 1024 * 1024

export type UploadPhase = 'idle' | 'uploading' | 'interrupted' | 'completed' | 'failed'

export const useImportStore = defineStore('import', () => {
  const uploadId = ref('')
  const chunkSize = ref(0)
  const totalChunks = ref(0)
  const uploadedSeqs = ref<number[]>([])
  const phase = ref<UploadPhase>('idle')
  const errorMessage = ref('')
  const task = ref<ImportTaskResult | null>(null)

  const progress = computed(() =>
    totalChunks.value === 0
      ? 0
      : Math.round((uploadedSeqs.value.length / totalChunks.value) * 100)
  )

  function reset(): void {
    uploadId.value = ''
    chunkSize.value = 0
    totalChunks.value = 0
    uploadedSeqs.value = []
    phase.value = 'idle'
    errorMessage.value = ''
    task.value = null
  }

  /** 开始上传：先做 3GB 客户端显式拦截，再初始化并续传未完成分片（AC-86）。 */
  async function start(file: File): Promise<ImportTaskResult | null> {
    reset()
    if (file.size > MAX_FILE_SIZE_BYTES) {
      phase.value = 'failed'
      errorMessage.value = '文件超出大小限制（3GB），请压缩或拆分后再上传'
      return null
    }
    let init
    try {
      init = await initUpload({
        fileName: file.name,
        fileSize: file.size,
        md5: fingerprint(file)
      })
    } catch (error) {
      // 服务端拒绝（如 413 超限）必须显式提示，不能沉默失败（AC-86/INV-07）
      phase.value = 'failed'
      errorMessage.value = messageOf(error)
      return null
    }
    uploadId.value = init.uploadId
    chunkSize.value = init.chunkSize
    totalChunks.value = Math.ceil(file.size / init.chunkSize)
    let status
    try {
      status = await fetchUploadStatus(init.uploadId)
    } catch (error) {
      phase.value = 'failed'
      errorMessage.value = messageOf(error)
      return null
    }
    uploadedSeqs.value = [...status.uploadedSeqs].sort((a, b) => a - b)
    return uploadRemaining(file)
  }

  /** 中断后继续：沿用 uploadId 与已上传分片，只补传缺失分片（AC-86 断点续传）。 */
  async function resume(file: File): Promise<ImportTaskResult> {
    if (!uploadId.value || chunkSize.value <= 0) {
      throw new Error('没有可继续的上传会话，请重新选择文件')
    }
    return uploadRemaining(file)
  }

  async function uploadRemaining(file: File): Promise<ImportTaskResult> {
    phase.value = 'uploading'
    errorMessage.value = ''
    for (let seq = 0; seq < totalChunks.value; seq += 1) {
      if (uploadedSeqs.value.includes(seq)) {
        continue
      }
      const startByte = seq * chunkSize.value
      const chunk = file.slice(startByte, Math.min(startByte + chunkSize.value, file.size))
      try {
        await uploadChunk(uploadId.value, seq, chunk)
      } catch (error) {
        phase.value = 'interrupted'
        errorMessage.value = `${messageOf(error)}（已保留上传进度，可继续上传）`
        throw error
      }
      uploadedSeqs.value = [...uploadedSeqs.value, seq].sort((a, b) => a - b)
    }
    // 分片全部完成不等于任务生成成功：合并/解析失败必须显式提示并解除“上传中”，否则界面永久卡住。
    let created: ImportTaskResult
    try {
      created = await completeUpload(uploadId.value)
    } catch (error) {
      phase.value = 'failed'
      errorMessage.value = messageOf(error)
      throw error
    }
    task.value = created
    phase.value = 'completed'
    return created
  }

  /** 断点指纹：文件名 + 大小 + 修改时间（后端仅用于会话定位，避免大文件前端哈希开销）。 */
  function fingerprint(file: File): string {
    return `${file.name}:${file.size}:${file.lastModified}`
  }

  function messageOf(error: unknown): string {
    return error instanceof Error ? error.message : '上传中断'
  }

  return {
    uploadId,
    chunkSize,
    totalChunks,
    uploadedSeqs,
    phase,
    errorMessage,
    task,
    progress,
    start,
    resume,
    reset
  }
})
