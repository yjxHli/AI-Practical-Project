<template>
  <section class="mapping-panel">
    <p v-if="view" class="mb-2 text-[9px] text-[#8a99a7]" data-testid="mapping-task-code">
      任务编码：{{ view.taskCode }} · 当前阶段：字段映射 · 已自动匹配 {{ mappedCount }} / {{ rules.length }} 个字段
    </p>

    <div v-if="view" class="flex flex-wrap items-center justify-between gap-2 rounded-sm border border-[#d9e6f1] bg-[#f7fbfe] px-3 py-2.5" data-testid="mapping-file-bar">
      <div class="flex items-center gap-2.5">
        <svg class="ic text-[22px] text-[#218467]" aria-hidden="true"><use href="#i-file-check-bold-duotone" /></svg>
        <div>
          <div class="text-[10px] font-medium text-[#31536b]" data-testid="mapping-file-name">{{ view.fileName }}</div>
          <div class="text-[8px] text-[#8192a1]" data-testid="mapping-file-meta">{{ fileMeta }}</div>
        </div>
      </div>
      <div class="flex flex-wrap items-center gap-4 text-[9px]">
        <span class="text-[#607b8e]">自动匹配 <strong class="num text-[#1d6697]" data-testid="mapping-progress">{{ mappedCount }} / {{ rules.length }}</strong></span>
        <div class="h-1.5 w-[90px] overflow-hidden rounded-full bg-[#dfeaf3]">
          <div class="h-full rounded-full bg-[#2b7dab]" :style="{ width: `${progressPercent}%` }"></div>
        </div>
        <button
          class="rounded border border-[#cfe0ec] bg-white px-2 py-1 text-[8px] text-[#2c6a91] hover:bg-[#f3f9fd]"
          type="button"
          data-testid="automatch"
          @click="onAutomatch"
        >
          自动匹配剩余字段
        </button>
      </div>
    </div>

    <p v-if="errorMessage" class="mt-2.5 rounded-sm border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="mapping-error">{{ errorMessage }}</p>
    <p v-if="feedback" class="mt-2.5 rounded-sm border border-[#cfe3d9] bg-[#f2fbf7] px-3 py-2 text-[9px] text-[#177f59]" data-testid="mapping-feedback">{{ feedback }}</p>

    <div v-if="pendingConfirmCount > 0" class="mt-2.5 flex items-start gap-2 rounded-sm border border-[#f0ddb8] bg-[#fffaf1] px-3 py-2 text-[9px] leading-4 text-[#846538]" data-testid="mapping-pending-warning">
      <svg class="ic mt-0.5 shrink-0 text-[12px] text-[#b88534]" aria-hidden="true"><use href="#i-danger-triangle-linear" /></svg>
      <span>检测到 {{ pendingConfirmCount }} 个字段需要人工确认。AI 语义匹配已给出建议，请核对后保存映射。</span>
    </div>

    <div v-if="rules.length > 0" class="mt-3 overflow-x-auto rounded border border-[#e3ebf3]">
      <table class="w-full min-w-[760px] border-collapse text-left">
        <thead class="bg-[#f6f9fb] text-[9px] text-[#718396]">
          <tr>
            <th class="px-3 py-2 font-medium">源文件字段</th>
            <th class="px-3 py-2 font-medium">示例值</th>
            <th class="px-3 py-2 font-medium">系统字段</th>
            <th class="px-3 py-2 font-medium">匹配方式</th>
            <th class="px-3 py-2 font-medium">置信度</th>
            <th class="px-3 py-2 font-medium">状态</th>
          </tr>
        </thead>
        <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
          <tr
            v-for="(rule, index) in rules"
            :key="rule.sourceCol"
            :class="rule.needConfirm ? 'bg-[#f8fbfe]' : ''"
            :data-testid="`rule-${rule.sourceCol}`"
          >
            <td class="px-3 py-2 font-medium text-[#2e4b61]">{{ rule.sourceCol }}</td>
            <td class="px-3 py-2 text-[#718596]" :data-testid="`mapping-sample-${rule.sourceCol}`">
              {{ sampleOf(rule.sourceCol) }}
            </td>
            <td class="px-3 py-2">
              <select
                v-model="rules[index].targetField"
                class="h-6 min-w-[106px] rounded border bg-white px-1.5 text-[9px] outline-none"
                :class="rule.needConfirm ? 'border-[#e3c98f] bg-[#fffdf8] text-[#825f24]' : 'border-[#d7e3ed] text-[#31536b]'"
                :data-testid="`mapping-target-${rule.sourceCol}`"
              >
                <option value="">请选择系统字段</option>
                <option v-for="field in dictionary" :key="field.field" :value="field.field">
                  {{ field.label }}
                </option>
              </select>
            </td>
            <td class="px-3 py-2" :data-testid="`mapping-method-${rule.sourceCol}`">
              <span class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[8px] text-[#3d6c8a]">{{ methodLabel(rule.source) }}</span>
            </td>
            <td class="num px-3 py-2" :class="rule.needConfirm ? 'text-[#9b773b]' : 'text-[#637f93]'">
              {{ rule.confidence === null ? '—' : `${rule.confidence}%` }}
            </td>
            <td class="px-3 py-2">
              <span
                class="rounded-sm px-1.5 py-0.5 text-[8px]"
                :class="rule.targetField && !rule.needConfirm ? 'bg-[#eaf7f1] text-[#1a7d5b]' : 'bg-[#fff5e5] text-[#96661e]'"
                :data-testid="`mapping-status-${rule.sourceCol}`"
              >
                {{ statusLabel(rule) }}
              </span>
              <span
                v-if="rule.needConfirm"
                :data-testid="`mapping-confirm-${rule.sourceCol}`"
                class="ml-1 text-[8px] text-[#96661e]"
              >
                待确认
              </span>
              <span
                v-if="rule.suggestion"
                :data-testid="`mapping-suggestion-${rule.sourceCol}`"
                class="mt-1 block text-[8px] text-[#93a1ae]"
              >
                {{ rule.suggestion }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="industries.length > 0" class="mt-3 rounded border border-[#e3ebf3] bg-[#fbfcfd] p-3" data-testid="industry-section">
      <h3 class="text-[10px] font-semibold text-[#31536b]">待确认企业行业（文件未提供行业）</h3>
      <div class="mt-2 space-y-2">
        <div v-for="(industry, index) in industries" :key="industry.companyName" class="flex flex-wrap items-center gap-2">
          <span class="min-w-[140px] text-[9px] text-[#536b7e]">{{ industry.companyName }}</span>
          <span v-if="industry.needConfirm" class="rounded-sm bg-[#fff5e5] px-1.5 py-0.5 text-[8px] text-[#96661e]">需人工确认</span>
          <input
            v-model="industries[index].industry"
            class="h-7 flex-1 rounded border border-[#d7e3ed] bg-white px-2 text-[9px] outline-none"
            placeholder="请输入企业行业"
            :data-testid="`industry-input-${industry.companyName}`"
          />
        </div>
      </div>
    </div>

    <p
      v-if="missingRequiredLabels.length > 0"
      class="mt-2.5 rounded-sm border border-[#f0ddb8] bg-[#fffaf1] px-3 py-2 text-[9px] text-[#846538]"
      data-testid="mapping-required-warning"
    >
      必填字段未映射：{{ missingRequiredLabels.join('、') }}（保存后相关记录将进入校验失败明细）
    </p>

    <div class="mt-2 flex items-center justify-between text-[8px] text-[#93a1ae]">
      <span>显示 {{ rules.length }} / {{ rules.length }} 个字段（系统字段为下拉可修改）</span>
      <span>字段映射将影响后续字段校验与数据分析</span>
    </div>

    <div class="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-[#edf2f6] pt-3">
      <button
        class="flex h-8 items-center gap-1 rounded border border-[#e6c4c4] bg-white px-3 text-[10px] text-[#a8382f] hover:bg-[#fdf4f3] disabled:opacity-60"
        type="button"
        data-testid="abandon-mapping"
        :disabled="busy"
        @click="onAbandon"
      >
        放弃匹配
      </button>
      <div class="flex items-center gap-2">
        <button
          class="h-8 rounded border border-[#d3dfe9] px-3 text-[10px] text-[#5d7284] hover:bg-[#f7fafc] disabled:opacity-60"
          type="button"
          data-testid="save-mapping"
          :disabled="busy"
          @click="onSave"
        >
          保存映射
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
          type="button"
          data-testid="start-validation"
          :disabled="busy"
          @click="onValidate"
        >
          开始数据校验
          <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
        </button>
      </div>
    </div>

    <div v-if="showAbandonConfirm" class="mt-3 rounded-sm border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2.5" data-testid="abandon-confirm">
      <p class="text-[9px] text-[#a8382f]">放弃匹配将终止本次导入且不产生任何入库数据。</p>
      <button
        class="mt-2 h-7 rounded border border-[#e6c4c4] bg-white px-3 text-[9px] font-medium text-[#a8382f] hover:bg-[#fdf4f3]"
        type="button"
        data-testid="confirm-abandon"
        @click="onConfirmAbandon"
      >
        确认放弃
      </button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  abandonImportTask,
  automatchMapping,
  confirmMapping,
  fetchImportSpec,
  fetchMapping,
  startValidation,
  type ImportFieldDict,
  type ImportTaskResult,
  type MappingConfirmCommand,
  type MappingView
} from '../../api/imports'

/**
 * 字段映射界面：文件信息条、自动匹配进度、示例值/匹配方式/状态列、置信度与待确认提示、
 * 企业行业确认、自动匹配、保存映射、开始数据校验与放弃。
 * Implements: spec.md#REQ-04、REQ-05、AC-05、AC-77、AC-78（v2.50.0）；plan.md#3.2 mapping/validate 接口。
 */

const props = defineProps<{ taskId: number }>()
const emit = defineEmits<{ confirmed: [task: ImportTaskResult]; abandoned: [] }>()

interface EditableRule {
  sourceCol: string
  targetField: string
  confidence: number | null
  source: string
  suggestion: string | null
  needConfirm: boolean
}

interface EditableIndustry {
  companyName: string
  industry: string
  needConfirm: boolean
}

const SOURCE_LABEL: Record<string, string> = {
  CACHE: '自动匹配',
  ALIAS: '自动匹配',
  AI: 'AI 语义匹配',
  MANUAL: '人工匹配',
  RULE: '规则解析'
}

const view = ref<MappingView | null>(null)
const dictionary = ref<ImportFieldDict[]>([])
const requiredFields = ref<string[]>([])
const rules = ref<EditableRule[]>([])
const industries = ref<EditableIndustry[]>([])
const errorMessage = ref('')
const feedback = ref('')
const showAbandonConfirm = ref(false)
const busy = ref(false)

const mappedCount = computed(() => rules.value.filter((rule) => rule.targetField).length)

/** 自动匹配进度（原型文件信息条右侧进度条）。 */
const progressPercent = computed(() =>
  rules.value.length === 0 ? 0 : Math.round((mappedCount.value / rules.value.length) * 100)
)

const pendingConfirmCount = computed(
  () => rules.value.filter((rule) => rule.needConfirm).length
)

const fileMeta = computed(() => {
  const current = view.value
  if (!current) {
    return ''
  }
  const size = current.fileSizeBytes === null ? '大小未知' : formatBytes(current.fileSizeBytes)
  const records = current.totalRecords === null ? '记录数未知' : `${current.totalRecords} 条记录`
  return `${size} · ${records}`
})

const missingIndustryCount = computed(
  () => industries.value.filter((industry) => industry.industry.trim() === '').length
)

/** 必填字段（公司名称/岗位名称/工作地点/发布日期）未被任何列映射时显式提示。 */
const missingRequiredLabels = computed(() => {
  const fieldByLabel = new Map(dictionary.value.map((item) => [item.label, item.field]))
  const mapped = new Set(rules.value.map((rule) => rule.targetField).filter(Boolean))
  return requiredFields.value.filter((label) => {
    const field = fieldByLabel.get(label) ?? label
    return !mapped.has(field)
  })
})

onMounted(load)

async function load(): Promise<void> {
  try {
    const [mapping, spec] = await Promise.all([fetchMapping(props.taskId), fetchImportSpec()])
    dictionary.value = spec.fieldDictionary
    requiredFields.value = spec.requiredFields
    applyView(mapping)
  } catch (error) {
    errorMessage.value = messageOf(error)
  }
}

function applyView(mapping: MappingView): void {
  view.value = mapping
  rules.value = mapping.rules.map((rule) => ({
    sourceCol: rule.sourceCol,
    targetField: rule.targetField ?? '',
    confidence: rule.confidence,
    source: rule.source,
    suggestion: rule.suggestion,
    needConfirm: rule.needConfirm
  }))
  industries.value = mapping.companyIndustries.map((item) => ({
    companyName: item.companyName,
    industry: item.matchedIndustry ?? '',
    needConfirm: item.needConfirm
  }))
}

async function onAutomatch(): Promise<void> {
  errorMessage.value = ''
  try {
    applyView(await automatchMapping(props.taskId))
    feedback.value = '已自动匹配剩余字段，请核对后保存映射'
  } catch (error) {
    errorMessage.value = messageOf(error)
  }
}

/** 保存映射：仅写入映射缓存与企业行业，不触发校验入库。 */
async function onSave(): Promise<void> {
  errorMessage.value = ''
  feedback.value = ''
  if (!ensureIndustriesConfirmed('请先确认所有企业行业后再保存映射')) {
    return
  }
  busy.value = true
  try {
    await confirmMapping(props.taskId, buildCommand())
    feedback.value = '字段映射已保存'
  } catch (error) {
    errorMessage.value = messageOf(error)
  } finally {
    busy.value = false
  }
}

/** 开始数据校验：先保存映射，再显式触发校验入库。 */
async function onValidate(): Promise<void> {
  errorMessage.value = ''
  feedback.value = ''
  if (!ensureIndustriesConfirmed('请先确认所有企业行业后再开始数据校验')) {
    return
  }
  busy.value = true
  try {
    const task = await confirmMapping(props.taskId, buildCommand())
    await startValidation(props.taskId)
    feedback.value = '数据校验已完成，正在展示校验结果'
    emit('confirmed', task)
  } catch (error) {
    errorMessage.value = messageOf(error)
  } finally {
    busy.value = false
  }
}

function ensureIndustriesConfirmed(message: string): boolean {
  if (missingIndustryCount.value > 0) {
    errorMessage.value = message
    return false
  }
  return true
}

function buildCommand(): MappingConfirmCommand {
  return {
    rules: rules.value.map((rule) => ({
      sourceCol: rule.sourceCol,
      targetField: rule.targetField,
      confirmed: true
    })),
    companyIndustries: industries.value.map((industry) => ({
      companyName: industry.companyName,
      industry: industry.industry.trim(),
      confirmed: true
    }))
  }
}

function onAbandon(): void {
  errorMessage.value = ''
  feedback.value = ''
  showAbandonConfirm.value = true
}

async function onConfirmAbandon(): Promise<void> {
  try {
    await abandonImportTask(props.taskId)
    showAbandonConfirm.value = false
    feedback.value = '已放弃匹配，本次导入终止，不产生任何入库数据'
    emit('abandoned')
  } catch (error) {
    errorMessage.value = messageOf(error)
  }
}

function sampleOf(sourceCol: string): string {
  const current = view.value
  if (!current) {
    return '—'
  }
  const index = current.headers.indexOf(sourceCol)
  const sample = index >= 0 ? current.firstRow[index] : undefined
  return sample === undefined || sample === null || sample === '' ? '—' : sample
}

function methodLabel(source: string): string {
  return SOURCE_LABEL[source] ?? source
}

function statusLabel(rule: EditableRule): string {
  return rule.targetField && !rule.needConfirm ? '已映射' : '待确认'
}

function formatBytes(bytes: number): string {
  if (bytes >= 1024 * 1024 * 1024) {
    return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`
  }
  if (bytes >= 1024 * 1024) {
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  }
  return `${Math.max(1, Math.round(bytes / 1024))} KB`
}

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '操作失败，请稍后重试'
}
</script>

<style scoped>
.mapping-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.stage-summary {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.stage-task {
  margin: 0;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.stage-hint {
  margin: 0;
  color: var(--color-text, #1f2a3d);
  font-size: 13px;
}

.file-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  padding: 14px 16px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 10px;
  background: #f8fbff;
}

.file-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.file-info strong {
  font-size: 14px;
  color: var(--color-text, #1f2a3d);
}

.file-info span {
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.match-progress {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.match-progress progress {
  width: 140px;
  accent-color: var(--color-accent, #2f6bff);
}

.error {
  margin: 0;
  color: var(--color-danger, #d14343);
  font-size: 13px;
}

.feedback {
  margin: 0;
  color: var(--color-success, #22a06b);
  font-size: 13px;
}

.warning {
  margin: 0;
  padding: 10px 14px;
  border: 1px solid #fde68a;
  border-radius: 8px;
  background: #fffbeb;
  color: #92400e;
  font-size: 12px;
}

.table-wrap {
  overflow: auto;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 10px;
  background: var(--color-surface, #ffffff);
}

.mapping-rules {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.mapping-rules th {
  padding: 10px 12px;
  background: #f7f9fc;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
  font-weight: 600;
  text-align: left;
  white-space: nowrap;
}

.mapping-rules td {
  padding: 10px 12px;
  border-top: 1px solid var(--color-border, #e6eaf2);
  vertical-align: middle;
}

.source-col {
  font-weight: 600;
  white-space: nowrap;
}

.sample-col {
  max-width: 240px;
  overflow: hidden;
  color: var(--color-text-muted, #7b8798);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.target-col select {
  width: 100%;
  min-width: 150px;
}

.method-tag {
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.confidence-col {
  white-space: nowrap;
}

.status-col {
  white-space: nowrap;
}

.status-chip {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 12px;
}

.status-chip--mapped {
  background: #e7f6ef;
  color: var(--color-success, #22a06b);
}

.status-chip--pending {
  background: #fdf3e3;
  color: var(--color-warning, #d98b1f);
}

.need-confirm {
  margin-left: 6px;
  color: var(--color-warning, #d98b1f);
  font-size: 12px;
}

.mapping-suggestion {
  display: block;
  margin-top: 4px;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
  white-space: normal;
}

.mapping-footer {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.industry-section h3 {
  margin: 0 0 8px;
  font-size: 14px;
  color: var(--color-text, #1f2a3d);
}

.industry-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
  font-size: 13px;
}

.industry-row input {
  flex: 1;
}

.industry-need-confirm {
  color: var(--color-warning, #d98b1f);
  font-size: 12px;
}

.mapping-warning {
  margin: 0;
  color: var(--color-warning, #d98b1f);
  font-size: 12px;
}

.mapping-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

.abandon-confirm {
  padding: 12px 14px;
  border: 1px solid #f5c2c2;
  border-radius: 8px;
  background: #fdecec;
  color: var(--color-danger, #d14343);
  font-size: 13px;
}
</style>
