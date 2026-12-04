<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  createCollectTask,
  createManualRecord,
  deleteCollectTask,
  fetchCollectExecutions,
  fetchCollectTasks,
  runCollectTask,
  updateCollectTask,
  type CollectExecution,
  type CollectTask,
  type CollectTaskCommand,
  type ManualRecordCommand
} from '../../api/collect'
import { usePermission } from '../../composables/usePermission'
import { ApiError } from '../../types/api'

/**
 * 采集任务与手工补录功能区：任务列表/新增编辑/启停/删除/手动触发/执行记录 + 手工补录（来源与原始链接必填）。
 * Implements: spec.md#REQ-75、REQ-03、AC-93、AC-95；plan.md#3.2 /collect-tasks、/records/manual。
 */

const { can } = usePermission()
const canImport = computed(() => can('数据导入'))

const tasks = ref<CollectTask[]>([])
const executions = ref<CollectExecution[]>([])
const executionsTitle = ref('')
const editing = ref(false)
const editingId = ref<number | null>(null)
const message = ref('')
const manualMessage = ref('')
const submitting = ref(false)

const form = reactive<CollectTaskCommand>({
  taskName: '',
  sourceChannel: '',
  sourceType: 'FILE',
  targetUrl: '',
  frequency: 'DAILY',
  incremental: true,
  enabled: true
})

const manual = reactive<ManualRecordCommand>({
  companyName: '',
  jobName: '',
  workLocation: '',
  publishDate: '',
  sourceChannel: '',
  sourceUrl: '',
  industry: '',
  salary: '',
  jobText: ''
})

onMounted(() => {
  if (canImport.value) {
    void loadTasks()
  }
})

async function loadTasks(): Promise<void> {
  try {
    tasks.value = await fetchCollectTasks()
  } catch (error) {
    message.value = toMessage(error)
  }
}

function startCreate(): void {
  editing.value = true
  editingId.value = null
  Object.assign(form, {
    taskName: '',
    sourceChannel: '',
    sourceType: 'FILE',
    targetUrl: '',
    frequency: 'DAILY',
    incremental: true,
    enabled: true
  })
}

function startEdit(task: CollectTask): void {
  editing.value = true
  editingId.value = task.id
  Object.assign(form, {
    taskName: task.taskName,
    sourceChannel: task.sourceChannel,
    sourceType: task.sourceType,
    targetUrl: task.targetUrl ?? '',
    frequency: task.frequency,
    incremental: task.incremental,
    enabled: task.enabled
  })
}

async function saveTask(): Promise<void> {
  try {
    const command: CollectTaskCommand = { ...form, targetUrl: form.targetUrl || null }
    if (editingId.value == null) {
      await createCollectTask(command)
    } else {
      await updateCollectTask(editingId.value, command)
    }
    message.value = '采集任务已保存'
    editing.value = false
    await loadTasks()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function removeTask(task: CollectTask): Promise<void> {
  try {
    await deleteCollectTask(task.id)
    message.value = '采集任务已删除'
    await loadTasks()
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function triggerRun(task: CollectTask): Promise<void> {
  try {
    const result = await runCollectTask(task.id)
    message.value = result.runId == null
      ? '任务已停用，未执行'
      : `已触发采集，导入任务编号 ${result.runId}`
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function loadExecutions(task: CollectTask): Promise<void> {
  try {
    executions.value = await fetchCollectExecutions(task.id)
    executionsTitle.value = task.taskName
  } catch (error) {
    message.value = toMessage(error)
  }
}

async function submitManual(): Promise<void> {
  if (!requiredFilled()) {
    manualMessage.value = '请填写公司名称、岗位名称、工作地点、发布日期、来源渠道与原始链接'
    return
  }
  submitting.value = true
  try {
    const created = await createManualRecord({
      companyName: manual.companyName.trim(),
      jobName: manual.jobName.trim(),
      workLocation: manual.workLocation.trim(),
      publishDate: manual.publishDate.trim(),
      sourceChannel: manual.sourceChannel.trim(),
      sourceUrl: manual.sourceUrl.trim(),
      industry: manual.industry?.trim() || null,
      salary: manual.salary?.trim() || null,
      jobText: manual.jobText?.trim() || null
    })
    manualMessage.value = `补录成功，记录编号 ${created.id}`
    resetManual()
  } catch (error) {
    manualMessage.value = toMessage(error)
  } finally {
    submitting.value = false
  }
}

function requiredFilled(): boolean {
  return [
    manual.companyName,
    manual.jobName,
    manual.workLocation,
    manual.publishDate,
    manual.sourceChannel,
    manual.sourceUrl
  ].every((value) => value != null && value.trim().length > 0)
}

function resetManual(): void {
  Object.assign(manual, {
    companyName: '',
    jobName: '',
    workLocation: '',
    publishDate: '',
    sourceChannel: '',
    sourceUrl: '',
    industry: '',
    salary: '',
    jobText: ''
  })
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}
</script>

<template>
  <section v-if="canImport" class="collect-panel" data-testid="collect-panel">
    <header class="panel-header">
      <h3>采集任务</h3>
      <button type="button" data-testid="collect-new" @click="startCreate">新增采集任务</button>
    </header>

    <p v-if="message" class="panel-message" data-testid="collect-message">{{ message }}</p>

    <table v-if="tasks.length" class="collect-table">
      <thead>
        <tr>
          <th>任务名称</th>
          <th>来源渠道</th>
          <th>来源类型</th>
          <th>频率</th>
          <th>状态</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="task in tasks" :key="task.id" data-testid="collect-task-row">
          <td>{{ task.taskName }}</td>
          <td>{{ task.sourceChannel }}</td>
          <td>{{ task.sourceType }}</td>
          <td>{{ task.frequency }}</td>
          <td>{{ task.enabled ? '启用' : '停用' }}</td>
          <td class="row-actions">
            <button type="button" data-testid="collect-edit" @click="startEdit(task)">编辑</button>
            <button type="button" data-testid="collect-run" @click="triggerRun(task)">手动触发</button>
            <button type="button" data-testid="collect-executions" @click="loadExecutions(task)">
              执行记录
            </button>
            <button type="button" data-testid="collect-delete" @click="removeTask(task)">删除</button>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else class="empty-state">暂无采集任务</p>

    <form v-if="editing" class="collect-form" data-testid="collect-form" @submit.prevent="saveTask">
      <label>
        任务名称
        <input v-model="form.taskName" data-testid="collect-name" required />
      </label>
      <label>
        来源渠道
        <input v-model="form.sourceChannel" data-testid="collect-source" required />
      </label>
      <label>
        来源类型
        <select v-model="form.sourceType" data-testid="collect-source-type">
          <option value="FILE">文件拉取</option>
          <option value="TEMPLATE">模板文件</option>
        </select>
      </label>
      <label>
        目标地址
        <input v-model="form.targetUrl" data-testid="collect-target" />
      </label>
      <label>
        频率
        <select v-model="form.frequency" data-testid="collect-frequency">
          <option value="DAILY">每日</option>
          <option value="WEEKLY">每周</option>
          <option value="MONTHLY">每月</option>
        </select>
      </label>
      <label class="checkbox">
        <input v-model="form.incremental" type="checkbox" data-testid="collect-incremental" />
        增量更新
      </label>
      <label class="checkbox">
        <input v-model="form.enabled" type="checkbox" data-testid="collect-enabled" />
        启用
      </label>
      <button type="submit" data-testid="collect-save">保存</button>
    </form>

    <div v-if="executions.length" class="executions" data-testid="collect-executions-list">
      <h4>{{ executionsTitle }} · 执行记录</h4>
      <ul>
        <li v-for="execution in executions" :key="execution.taskCode">
          {{ execution.taskCode }} · {{ execution.collectStatus }}
          <span v-if="execution.totalRecords != null"> · 导入 {{ execution.totalRecords }} 条</span>
          <span v-if="execution.errorMessage" class="error-text"> · {{ execution.errorMessage }}</span>
        </li>
      </ul>
    </div>

    <section class="manual-record">
      <h4>手工补录</h4>
      <form data-testid="manual-form" @submit.prevent="submitManual">
        <label>
          公司名称
          <input v-model="manual.companyName" data-testid="manual-company" required />
        </label>
        <label>
          岗位名称
          <input v-model="manual.jobName" data-testid="manual-job" required />
        </label>
        <label>
          工作地点
          <input v-model="manual.workLocation" data-testid="manual-location" required />
        </label>
        <label>
          发布日期
          <input v-model="manual.publishDate" type="date" data-testid="manual-publish-date" required />
        </label>
        <label>
          行业（可空，缺省按企业匹配）
          <input v-model="manual.industry" data-testid="manual-industry" />
        </label>
        <label>
          来源渠道
          <input v-model="manual.sourceChannel" data-testid="manual-source-channel" />
        </label>
        <label>
          原始链接
          <input v-model="manual.sourceUrl" data-testid="manual-source-url" />
        </label>
        <label>
          薪资（可空）
          <input v-model="manual.salary" data-testid="manual-salary" />
        </label>
        <label>
          岗位描述（可空，技能由 AI 抽取）
          <textarea v-model="manual.jobText" data-testid="manual-job-text" />
        </label>
        <button type="submit" :disabled="submitting" data-testid="manual-submit">提交补录</button>
      </form>
      <p v-if="manualMessage" class="panel-message" data-testid="manual-message">{{ manualMessage }}</p>
    </section>
  </section>
</template>

<style scoped>
.collect-panel {
  margin-top: 24px;
  padding: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.collect-table {
  width: 100%;
  margin-top: 12px;
  border-collapse: collapse;
  font-size: 14px;
}

.collect-table th,
.collect-table td {
  padding: 8px;
  border-bottom: 1px solid #e5e7eb;
  text-align: left;
}

.row-actions {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.collect-form,
.manual-record form {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 10px;
  margin-top: 12px;
}

.collect-form label,
.manual-record label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}

.checkbox {
  flex-direction: row;
  align-items: center;
}

.panel-message,
.error-text {
  color: #b45309;
}

.empty-state {
  color: #6b7280;
  font-size: 14px;
}

.executions ul {
  margin: 8px 0 0;
  padding-left: 18px;
  font-size: 13px;
}

.manual-record {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px dashed #e5e7eb;
}
</style>
