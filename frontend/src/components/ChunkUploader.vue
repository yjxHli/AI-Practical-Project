<template>
  <div>
    <div
      class="rounded-md border-2 border-dashed border-[#bcd3e4] bg-[#f8fbfe] px-6 py-10 text-center"
      data-testid="upload-dropzone"
      @dragover.prevent
      @drop.prevent="onDrop"
    >
      <div class="mx-auto grid h-14 w-14 place-items-center rounded-full bg-[#e6f2fc]">
        <svg class="ic text-[30px] text-[#1d6b9f]" aria-hidden="true"><use href="#i-cloud-upload-bold-duotone" /></svg>
      </div>
      <h4 class="mt-3 text-[14px] font-semibold text-[#25475f]">拖拽文件到此处，或选择本地文件</h4>
      <p class="mt-1.5 text-[10px] text-[#7d8f9f]">支持 XLSX、CSV、JSON 格式，单个文件不超过 3GB</p>
      <div class="mt-4 flex items-center justify-center gap-2">
        <label
          class="flex h-8 cursor-pointer items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a]"
          :class="{ 'cursor-not-allowed opacity-60': uploading }"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-folder-open-linear" /></svg>
          选择文件
          <input
            type="file"
            class="hidden"
            accept=".xlsx,.csv,.json"
            data-testid="file-input"
            :disabled="uploading"
            @change="onSelect"
          />
        </label>
      </div>
    </div>

    <div
      v-if="selectedFile"
      class="mx-auto mt-4 flex max-w-[460px] items-center justify-between rounded border border-[#cfe2ef] bg-white px-3 py-2"
      data-testid="file-card"
    >
      <div class="flex items-center gap-2">
        <svg class="ic text-[18px] text-[#218467]" aria-hidden="true"><use href="#i-file-check-bold-duotone" /></svg>
        <div class="text-left">
          <div class="text-[10px] font-medium text-[#36566e]" data-testid="file-card-name">{{ selectedFile.name }}</div>
          <div class="text-[8px] text-[#8d9ba9]" data-testid="file-card-size">{{ sizeText }}</div>
        </div>
      </div>
      <span class="rounded-sm bg-[#eaf7f1] px-2 py-0.5 text-[8px] text-[#177f59]" data-testid="file-card-status">{{ statusText }}</span>
    </div>

    <p v-if="previewing" class="mt-2 text-[10px] text-[#7d8f9f]" data-testid="file-parse-pending">正在解析文件…</p>
    <p v-else-if="preview?.kind === 'parsed'" class="mt-2 text-[10px] text-[#7d8f9f]" data-testid="file-parse-info">
      已识别 {{ preview.rowCount }} 行 · {{ preview.columnCount }} 列；
      <span v-if="preview.missingRequiredFields.length > 0" class="text-[#b07b2a]">
        缺少必填字段：{{ preview.missingRequiredFields.join('、') }}
      </span>
      <span v-else>必填字段齐全</span>
    </p>
    <p
      v-else-if="preview?.kind === 'skipped'"
      class="mt-2 text-[10px] text-[#b07b2a]"
      data-testid="file-parse-limit"
    >
      文件较大（{{ sizeText }}）：前端仅执行体积校验与分批提示，解析由后台处理{{
        preview.batch ? '；将按 500MB 分批处理' : ''
      }}
    </p>
    <p v-else-if="preview?.kind === 'failed'" class="mt-2 text-[10px] text-[#a8382f]" data-testid="file-parse-error">
      {{ preview.reason }}
    </p>

    <p v-if="store.totalChunks > 0" class="mt-2 text-[10px] text-[#7d8f9f]" data-testid="upload-progress">
      上传进度：{{ store.progress }}%（{{ store.uploadedSeqs.length }}/{{ store.totalChunks }} 分片）
    </p>
    <p v-if="store.errorMessage" class="mt-2 text-[10px] text-[#a8382f]" data-testid="upload-error">{{ store.errorMessage }}</p>
    <p v-if="store.task" class="mt-2 text-[10px] text-[#7d8f9f]" data-testid="task-code">
      已生成导入任务：{{ store.task.taskCode }}，共 {{ store.task.totalRecords }} 条记录，状态
      {{ store.task.status }}
    </p>
    <button
      v-if="store.phase === 'interrupted'"
      class="mt-2 h-8 rounded border border-[#cfdce7] bg-white px-4 text-[10px] text-[#3d617b] hover:bg-[#f7fafc]"
      data-testid="resume-upload"
      type="button"
      @click="onResume"
    >
      继续上传
    </button>

    <div class="mt-3 grid grid-cols-3 gap-2.5 max-[900px]:grid-cols-1">
      <div class="rounded-sm border border-[#e3ecf3] bg-white p-3">
        <div class="flex items-center gap-1.5 text-[9px] font-medium text-[#415c72]">
          <svg class="ic text-[13px] text-[#2d78a6]" aria-hidden="true"><use href="#i-file-text-linear" /></svg>
          智能识别
        </div>
        <p class="mt-1 text-[8.5px] leading-4 text-[#8192a1]">自动识别字段类型与映射关系。</p>
      </div>
      <div class="rounded-sm border border-[#e3ecf3] bg-white p-3">
        <div class="flex items-center gap-1.5 text-[9px] font-medium text-[#415c72]">
          <svg class="ic text-[13px] text-[#2d78a6]" aria-hidden="true"><use href="#i-shield-check-linear" /></svg>
          隐私处理
        </div>
        <p class="mt-1 text-[8.5px] leading-4 text-[#8192a1]">联系方式脱敏存储，原文保留可追溯。</p>
      </div>
      <div class="rounded-sm border border-[#e3ecf3] bg-white p-3">
        <div class="flex items-center gap-1.5 text-[9px] font-medium text-[#415c72]">
          <svg class="ic text-[13px] text-[#2d78a6]" aria-hidden="true"><use href="#i-document-text-linear" /></svg>
          覆盖范围
        </div>
        <p class="mt-1 text-[8.5px] leading-4 text-[#8192a1]">支持 XLSX / CSV / JSON，单文件不超过 3GB。</p>
      </div>
    </div>

    <div class="mt-4 flex justify-end">
      <button
        class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
        data-testid="to-mapping"
        type="button"
        :disabled="nextDisabled"
        @click="onNext"
      >
        下一步：字段映射
        <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ImportTaskResult } from '../api/imports'
import { MAX_FILE_SIZE_BYTES, useImportStore } from '../stores/import'
import { parseImportFile, type ImportFilePreview } from '../utils/importFilePreview'

/**
 * 分片上传组件：拖拽/选择文件 → 本地解析预览（≤50MB）→ 下一步上传（分片进度、断点续传、超限显式提示）。
 * 选择文件后不立即上传，由“下一步：字段映射”触发，符合“先确认再上传”的交互。
 * Implements: spec.md#REQ-03、NFR-12、AC-86、AC-87、AC-100；plan.md#3.3 前后端联动（v3.79.0）。
 */

const emit = defineEmits<{ completed: [task: ImportTaskResult] }>()

const store = useImportStore()
const selectedFile = ref<File | null>(null)
const preview = ref<ImportFilePreview | null>(null)
const previewing = ref(false)
let parseToken = 0

const uploading = computed(
  () => store.phase === 'uploading' || store.phase === 'interrupted'
)

const nextDisabled = computed(
  () =>
    selectedFile.value === null ||
    uploading.value ||
    previewing.value ||
    preview.value?.kind === 'failed'
)

const sizeText = computed(() => {
  if (!selectedFile.value) {
    return ''
  }
  const bytes = selectedFile.value.size
  if (bytes >= 1024 * 1024 * 1024) {
    return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`
  }
  if (bytes >= 1024 * 1024) {
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  }
  return `${Math.max(1, Math.round(bytes / 1024))} KB`
})

const statusText = computed(() => {
  switch (store.phase) {
    case 'uploading':
      return '上传中'
    case 'interrupted':
      return '上传中断'
    case 'failed':
      return '上传失败'
    case 'completed':
      return '已上传'
    default:
      return '已就绪'
  }
})

async function pickFile(files: FileList | null): Promise<void> {
  const file = files?.[0] ?? null
  if (!file) {
    return
  }
  store.reset()
  selectedFile.value = file
  preview.value = null
  const token = ++parseToken
  if (file.size > MAX_FILE_SIZE_BYTES) {
    preview.value = { kind: 'failed', reason: '文件超出大小限制（3GB），请压缩或拆分后再上传' }
    return
  }
  previewing.value = true
  const result = await parseImportFile(file)
  if (token !== parseToken) {
    return
  }
  preview.value = result
  previewing.value = false
}

function onSelect(event: Event): void {
  void pickFile((event.target as HTMLInputElement).files)
}

function onDrop(event: DragEvent): void {
  void pickFile(event.dataTransfer?.files ?? null)
}

async function onNext(): Promise<void> {
  if (!selectedFile.value || nextDisabled.value) {
    return
  }
  try {
    const task = await store.start(selectedFile.value)
    if (task) {
      emit('completed', task)
    }
  } catch {
    // 失败原因已由 store 显式记录并展示（超限/中断），此处仅避免未处理的 Promise 拒绝。
  }
}

async function onResume(): Promise<void> {
  if (!selectedFile.value) {
    return
  }
  try {
    const task = await store.resume(selectedFile.value)
    emit('completed', task)
  } catch {
    // 同上：错误文案由 store 维护并展示。
  }
}
</script>

