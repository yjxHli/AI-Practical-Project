<script setup lang="ts">
import { reactive, ref } from 'vue'
import {
  correctJobFamily,
  deleteDataRecord,
  fetchRecordTraceability,
  updateDataRecord,
  updateDuplicateFlag,
  type RecordTraceability
} from '../api/dataQuality'
import { ApiError } from '../types/api'

/**
 * 数据质量管理页：按记录 ID 定位后编辑/删除、重复标记取消与重新标记、岗位族人工校正；
 * AI 协同/软数智云标记为 AI 打标结果，页面不提供修改入口（INV-04）；维护操作提示审计留痕。
 * Implements: spec.md#REQ-57、AC-59、REQ-11、AC-13、INV-04；plan.md#3.1 /data-quality、#3.2 /api/v1/data/records/**。
 */

const JOB_FAMILIES = [
  { value: 'SOFTWARE_RD', label: '软件研发' },
  { value: 'DATA_AI', label: '数据与 AI' },
  { value: 'TEST_OPS', label: '测试运维' },
  { value: 'PRODUCT_DESIGN', label: '产品设计' }
]

const recordIdInput = ref('')
const locatedId = ref<number | null>(null)
const trace = ref<RecordTraceability | null>(null)
const message = ref('')
const duplicate = ref(false)
const jobFamily = ref('')

const form = reactive({
  companyName: '',
  jobName: '',
  workLocation: '',
  publishDate: '',
  industry: '',
  salary: '',
  jobText: '',
  educationRequirement: '',
  workExperience: ''
})

async function locate(): Promise<void> {
  const id = Number(recordIdInput.value)
  if (!Number.isInteger(id) || id <= 0) {
    message.value = '请输入合法的记录 ID'
    return
  }
  try {
    const result = await fetchRecordTraceability(id)
    locatedId.value = id
    trace.value = result
    message.value = `已定位记录 ${id}`
  } catch (error) {
    locatedId.value = null
    trace.value = null
    message.value = toMessage(error)
  }
}

async function save(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  if (!form.companyName.trim() || !form.jobName.trim()
      || !form.workLocation.trim() || !form.publishDate.trim()) {
    message.value = '请填写必填字段：公司名称/岗位名称/工作地点/发布日期'
    return
  }
  try {
    await updateDataRecord(locatedId.value as number, {
      companyName: form.companyName.trim(),
      jobName: form.jobName.trim(),
      workLocation: form.workLocation.trim(),
      publishDate: form.publishDate.trim(),
      industry: form.industry.trim(),
      salary: form.salary.trim(),
      jobText: form.jobText.trim(),
      educationRequirement: form.educationRequirement.trim(),
      workExperience: form.workExperience.trim()
    })
    message.value = '记录已保存，操作已记入审计留痕（操作日志）'
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function remove(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  try {
    await deleteDataRecord(locatedId.value as number)
    message.value = '记录已删除，操作已记入审计留痕（操作日志）'
    locatedId.value = null
    trace.value = null
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function saveDuplicate(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  try {
    await updateDuplicateFlag(locatedId.value as number, duplicate.value)
    message.value = duplicate.value
      ? '已重新标记重复，操作已记入审计留痕（操作日志）'
      : '已取消重复标记，记录重新进入统计，操作已记入审计留痕（操作日志）'
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function saveJobFamily(): Promise<void> {
  if (!requireLocated()) {
    return
  }
  if (!jobFamily.value) {
    message.value = '请选择岗位族后再校正'
    return
  }
  try {
    await correctJobFamily(locatedId.value as number, jobFamily.value)
    message.value = '岗位族校正已生效（以人工结果为准），操作已记入审计留痕（操作日志）'
  } catch (error) {
    message.value = toMessage(error)
  }
}

function requireLocated(): boolean {
  if (locatedId.value === null) {
    message.value = '请先输入记录 ID 并定位后再维护'
    return false
  }
  return true
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}
</script>

<template>
  <section class="data-quality" data-testid="data-quality-view">
    <header class="page-header">
      <h2>数据质量管理</h2>
      <span class="hint">按记录 ID 定位后维护；所有维护操作均记入操作日志</span>
    </header>

    <section class="locate-bar">
      <label for="dq-record-id">记录 ID</label>
      <input id="dq-record-id" v-model="recordIdInput" data-testid="dq-record-id" placeholder="输入岗位记录 ID" />
      <button type="button" data-testid="dq-locate" @click="locate">定位</button>
    </section>

    <p v-if="message" class="message" data-testid="dq-message">{{ message }}</p>

    <section v-if="trace" class="trace" data-testid="dq-trace">
      <h3>数据溯源</h3>
      <p>来源渠道：{{ trace.sourceChannel }}</p>
      <p>采集/导入时间：{{ trace.collectedAt }}</p>
      <p>原始链接：{{ trace.sourceUrl }}</p>
    </section>

    <section class="edit-form">
      <h3>编辑记录</h3>
      <div class="field-grid">
        <input v-model="form.companyName" data-testid="dq-form-company" placeholder="公司名称（必填）" aria-label="公司名称" />
        <input v-model="form.jobName" data-testid="dq-form-job" placeholder="岗位名称（必填）" aria-label="岗位名称" />
        <input v-model="form.workLocation" data-testid="dq-form-city" placeholder="工作地点（必填）" aria-label="工作地点" />
        <input v-model="form.publishDate" data-testid="dq-form-date" placeholder="发布日期（必填）" aria-label="发布日期" />
        <input v-model="form.industry" data-testid="dq-form-industry" placeholder="行业" aria-label="行业" />
        <input v-model="form.salary" data-testid="dq-form-salary" placeholder="薪资" aria-label="薪资" />
        <input v-model="form.jobText" data-testid="dq-form-jobtext" placeholder="岗位描述" aria-label="岗位描述" />
        <input v-model="form.educationRequirement" data-testid="dq-form-education" placeholder="学历要求" aria-label="学历要求" />
        <input v-model="form.workExperience" data-testid="dq-form-experience" placeholder="经验要求" aria-label="经验要求" />
      </div>
      <div class="actions">
        <button type="button" class="primary" data-testid="dq-save" @click="save">保存编辑</button>
        <button type="button" class="danger" data-testid="dq-delete" @click="remove">删除记录</button>
      </div>
    </section>

    <section class="duplicate">
      <h3>重复标记维护</h3>
      <label>
        <input v-model="duplicate" type="checkbox" data-testid="dq-duplicate" />
        标记为重复（取消勾选后记录重新进入统计）
      </label>
      <button type="button" data-testid="dq-duplicate-save" @click="saveDuplicate">保存重复标记</button>
    </section>

    <section class="job-family">
      <h3>岗位族人工校正</h3>
      <select v-model="jobFamily" data-testid="dq-job-family" aria-label="岗位族">
        <option value="">请选择岗位族</option>
        <option v-for="item in JOB_FAMILIES" :key="item.value" :value="item.value">{{ item.label }}</option>
      </select>
      <button type="button" data-testid="dq-job-family-save" @click="saveJobFamily">保存岗位族</button>
    </section>

    <p class="readonly" data-testid="dq-ai-readonly">
      AI 协同标记与软数智云标记由 AI 打标自动维护，不可人工修改（INV-04）。
    </p>
  </section>
</template>

<style scoped>
.data-quality {
  padding: 16px;
}

.page-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.hint {
  color: #6b7280;
  font-size: 12px;
}

.locate-bar,
.actions,
.field-grid {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin: 12px 0;
}

.message {
  color: #b45309;
}

.trace,
.edit-form,
.duplicate,
.job-family {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid #e5e7eb;
}

.readonly {
  margin-top: 16px;
  color: #6b7280;
  font-size: 13px;
}

.danger {
  color: #b91c1c;
}

.primary {
  font-weight: 600;
}
</style>
