<template>
  <div class="chunk-uploader">
    <div
      class="dropzone"
      data-testid="upload-dropzone"
      @dragover.prevent
      @drop.prevent="onDrop"
    >
      <span class="dropzone-icon">⇪</span>
      <p class="dropzone-title">拖拽文件到此处，或选择本地文件</p>
      <p class="dropzone-hint">支持 XLSX、CSV、JSON 格式，单个文件不超过 3GB</p>
      <label class="file-btn" :class="{ 'file-btn--disabled': uploading }">
        选择文件
        <input
          type="file"
          class="file-input"
          accept=".xlsx,.csv,.json"
          data-testid="file-input"
          :disabled="uploading"
          @change="onSelect"
        />
      </label>
    </div>

    <div v-if="selectedFile" class="file-card" data-testid="file-card">
      <strong data-testid="file-card-name">{{ selectedFile.name }}</strong>
      <span data-testid="file-card-size">{{ sizeText }}</span>
      <span class="file-status" data-testid="file-card-status">{{ statusText }}</span>
    </div>

    <p v-if="previewing" class="parse-hint" data-testid="file-parse-pending">正在解析文件…</p>
    <p v-else-if="preview?.kind === 'parsed'" class="parse-hint" data-testid="file-parse-info">
      已识别 {{ preview.rowCount }} 行 · {{ preview.columnCount }} 列；
      <span v-if="preview.missingRequiredFields.length > 0" class="parse-warning">
        缺少必填字段：{{ preview.missingRequiredFields.join('、') }}
      </span>
      <span v-else>必填字段齐全</span>
    </p>
    <p
      v-else-if="preview?.kind === 'skipped'"
      class="parse-warning"
      data-testid="file-parse-limit"
    >
      文件较大（{{ sizeText }}）：前端仅执行体积校验与分批提示，解析由后台处理{{
        preview.batch ? '；将按 500MB 分批处理' : ''
      }}
    </p>
    <p v-else-if="preview?.kind === 'failed'" class="error" data-testid="file-parse-error">
      {{ preview.reason }}
    </p>

    <p v-if="store.totalChunks > 0" data-testid="upload-progress">
      上传进度：{{ store.progress }}%（{{ store.uploadedSeqs.length }}/{{ store.totalChunks }} 分片）
    </p>
    <p v-if="store.errorMessage" class="error" data-testid="upload-error">{{ store.errorMessage }}</p>
    <p v-if="store.task" data-testid="task-code">
      已生成导入任务：{{ store.task.taskCode }}，共 {{ store.task.totalRecords }} 条记录，状态
      {{ store.task.status }}
    </p>
    <button v-if="store.phase === 'interrupted'" data-testid="resume-upload" @click="onResume">
      继续上传
    </button>

    <div class="features">
      <div class="feature">
        <span class="feature-icon">◎</span>
        <div>
          <strong>智能识别</strong>
          <p>自动识别字段类型与映射关系</p>
        </div>
      </div>
      <div class="feature">
        <span class="feature-icon">✓</span>
        <div>
          <strong>自动校验</strong>
          <p>上传即校验必填字段与重复数据</p>
        </div>
      </div>
      <div class="feature">
        <span class="feature-icon">↗</span>
        <div>
          <strong>极速分析</strong>
          <p>一键分析技能标签与岗位画像</p>
        </div>
      </div>
    </div>

    <div class="actions">
      <button
        class="primary"
        data-testid="to-mapping"
        :disabled="nextDisabled"
        @click="onNext"
      >
        下一步：字段映射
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

<style scoped>
.dropzone {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 36px 16px;
  border: 1px dashed #b9cdf3;
  border-radius: 10px;
  background: #f8fbff;
}

.dropzone-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  margin-bottom: 4px;
  border-radius: 50%;
  background: #e8f0ff;
  color: var(--color-accent, #2f6bff);
  font-size: 20px;
}

.dropzone-title {
  font-size: 15px;
  margin: 0;
  color: var(--color-text, #1f2a3d);
}

.dropzone-hint {
  color: var(--color-text-muted, #7b8798);
  margin: 0;
  font-size: 12px;
}

.file-btn {
  display: inline-block;
  margin-top: 8px;
  padding: 7px 16px;
  border-radius: 6px;
  background: var(--color-accent, #2f6bff);
  color: #ffffff;
  font-size: 13px;
  cursor: pointer;
}

.file-btn--disabled {
  background: #c7d4e9;
  cursor: not-allowed;
}

.file-input {
  display: none;
}

.file-card {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  padding: 10px 14px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 8px;
}

.file-status {
  margin-left: auto;
  color: var(--color-success, #22a06b);
}

.error {
  color: var(--color-danger, #d14343);
}

.parse-hint {
  margin: 8px 0 0;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.parse-warning {
  color: var(--color-warning, #d98b1f);
}

.features {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px solid var(--color-border, #e6eaf2);
}

.feature {
  display: flex;
  gap: 8px;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.feature strong {
  display: block;
  margin-bottom: 2px;
  color: var(--color-text, #1f2a3d);
  font-size: 13px;
}

.feature p {
  margin: 0;
  line-height: 1.5;
}

.feature-icon {
  color: var(--color-accent, #2f6bff);
}

.actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.primary {
  background: var(--color-accent, #2f6bff);
  color: #fff;
  border: none;
  border-radius: 6px;
  padding: 8px 16px;
}

.primary:disabled {
  background: #c7d4e9;
}

@media (max-width: 900px) {
  .features {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
