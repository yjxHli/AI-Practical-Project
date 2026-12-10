<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  createCollectTask,
  createManualRecord,
  deleteCollectTask,
  fetchCollectExecutions,
  fetchCollectStats,
  fetchCollectTasks,
  runCollectTask,
  updateCollectTask,
  type CollectExecution,
  type CollectStats,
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
const enabledTaskCount = computed(() => tasks.value.filter((task) => task.enabled).length)

/** 采集频率展示文案（每日/每周/每月）。 */
function frequencyLabel(value: string): string {
  if (value === 'DAILY') {
    return '每日'
  }
  if (value === 'WEEKLY') {
    return '每周'
  }
  if (value === 'MONTHLY') {
    return '每月'
  }
  return value
}

const tasks = ref<CollectTask[]>([])
const stats = ref<CollectStats | null>(null)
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

/** 采集统计卡：接口不可用时保持“—”，不伪造数据。 */
async function loadStats(): Promise<void> {
  try {
    stats.value = await fetchCollectStats()
  } catch {
    stats.value = null
  }
}

async function loadTasks(): Promise<void> {
  try {
    tasks.value = await fetchCollectTasks()
    await loadStats()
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
    await loadStats()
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
  <section v-if="canImport" data-testid="collect-panel">
    <section class="grid grid-cols-2 gap-3.5 xl:grid-cols-3">
      <div class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="text-[11px] text-[#677b8f]">启用任务</div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">{{ enabledTaskCount }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">当前可执行的采集任务</div>
      </div>
      <div class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="text-[11px] text-[#677b8f]">今日执行</div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">{{ stats ? stats.todayExecutionCount : '—' }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">按任务执行记录统计</div>
      </div>
      <div class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="text-[11px] text-[#677b8f]">补录记录</div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">{{ stats ? stats.manualRecordCount : '—' }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">手工补录写入正式记录</div>
      </div>
    </section>

    <section class="mt-4 grid grid-cols-12 gap-4">
      <article class="col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-7">
        <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
          <div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">采集任务</h3>
            <p class="mt-0.5 text-[10px] text-[#8b9aa9]">文件与模板拉取任务；支持手动触发与执行记录查看</p>
          </div>
          <button
            class="flex h-7 items-center gap-1 rounded bg-[#eef6fc] px-2.5 text-[9px] text-[#22638e] hover:bg-[#e2f0fa]"
            type="button"
            data-testid="collect-new"
            @click="startCreate"
          >
            <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
            新增采集任务
          </button>
        </div>

        <p v-if="message" class="mx-4 mt-3 rounded-sm border border-[#f0dcb8] bg-[#fffaf1] px-3 py-2 text-[9px] text-[#9c6a22]" data-testid="collect-message">{{ message }}</p>

        <div v-if="tasks.length" class="overflow-x-auto">
          <table class="w-full min-w-[620px] border-collapse text-left">
            <thead class="bg-[#f7f9fb] text-[10px] text-[#718396]">
              <tr>
                <th class="px-4 py-2.5 font-medium">任务</th>
                <th class="px-3 py-2.5 font-medium">数据源</th>
                <th class="px-3 py-2.5 font-medium">类型</th>
                <th class="px-3 py-2.5 font-medium">频率</th>
                <th class="px-3 py-2.5 font-medium">状态</th>
                <th class="px-4 py-2.5 text-right font-medium">操作</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#edf2f6] text-[10px] text-[#455b6f]">
              <tr v-for="task in tasks" :key="task.id" class="hover:bg-[#fafcfe]" data-testid="collect-task-row">
                <td class="px-4 py-2.5 font-medium text-[#2f4b62]">{{ task.taskName }}</td>
                <td class="px-3 py-2.5">{{ task.sourceChannel }}</td>
                <td class="px-3 py-2.5">{{ task.sourceType === 'FILE' ? '文件拉取' : '模板文件' }}</td>
                <td class="px-3 py-2.5">{{ frequencyLabel(task.frequency) }}</td>
                <td class="px-3 py-2.5">
                  <span class="rounded-sm border px-1.5 py-0.5 text-[8px]" :class="task.enabled ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]' : 'border-[#dae2ea] bg-[#f5f7f9] text-[#748696]'">
                    {{ task.enabled ? '启用' : '停用' }}
                  </span>
                </td>
                <td class="px-4 py-2.5 text-right">
                  <div class="flex flex-wrap justify-end gap-x-2 gap-y-1 text-[9px]">
                    <button class="text-[#236a9b] hover:underline" type="button" data-testid="collect-run" @click="triggerRun(task)">立即执行</button>
                    <button class="text-[#236a9b] hover:underline" type="button" data-testid="collect-executions" @click="loadExecutions(task)">执行记录</button>
                    <button class="text-[#236a9b] hover:underline" type="button" data-testid="collect-edit" @click="startEdit(task)">编辑</button>
                    <button class="text-[#a8382f] hover:underline" type="button" data-testid="collect-delete" @click="removeTask(task)">删除</button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="px-4 py-6 text-center text-[10px] text-[#93a1af]">暂无采集任务</p>

        <form v-if="editing" class="border-t border-[#edf2f7] bg-[#fbfcfd] px-4 py-3" data-testid="collect-form" @submit.prevent="saveTask">
          <div class="grid grid-cols-2 gap-2.5">
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">任务名称</label>
              <input v-model="form.taskName" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" data-testid="collect-name" required />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">来源渠道</label>
              <input v-model="form.sourceChannel" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" data-testid="collect-source" required />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">来源类型</label>
              <select v-model="form.sourceType" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" data-testid="collect-source-type">
                <option value="FILE">文件拉取</option>
                <option value="TEMPLATE">模板文件</option>
              </select>
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">目标地址</label>
              <input v-model="form.targetUrl" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" data-testid="collect-target" />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">频率</label>
              <select v-model="form.frequency" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" data-testid="collect-frequency">
                <option value="DAILY">每日</option>
                <option value="WEEKLY">每周</option>
                <option value="MONTHLY">每月</option>
              </select>
            </div>
            <div class="flex items-end gap-4 text-[10px] text-[#4c6579]">
              <label class="flex items-center gap-1.5"><input v-model="form.incremental" type="checkbox" data-testid="collect-incremental" />增量更新</label>
              <label class="flex items-center gap-1.5"><input v-model="form.enabled" type="checkbox" data-testid="collect-enabled" />启用</label>
            </div>
          </div>
          <div class="mt-3 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="editing = false">取消</button>
            <button class="h-8 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a]" type="submit" data-testid="collect-save">保存</button>
          </div>
        </form>

        <div v-if="executions.length" class="border-t border-[#edf2f7] px-4 py-2.5" data-testid="collect-executions-list">
          <div class="text-[9px] text-[#8a99a7]">{{ executionsTitle }} · 执行记录</div>
          <ul class="mt-1.5 space-y-1 text-[9px] text-[#6b7f90]">
            <li v-for="execution in executions" :key="execution.taskCode">
              {{ execution.taskCode }} · {{ execution.collectStatus }}
              <span v-if="execution.totalRecords != null"> · 导入 {{ execution.totalRecords }} 条</span>
              <span v-if="execution.errorMessage" class="text-[#a8382f]"> · {{ execution.errorMessage }}</span>
            </li>
          </ul>
        </div>
      </article>

      <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-5">
        <div class="flex items-center gap-2">
          <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">手工补录</h3>
        </div>
        <form class="mt-3 space-y-2.5" data-testid="manual-form" @submit.prevent="submitManual">
          <div class="grid grid-cols-2 gap-2">
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">岗位名称</label>
              <input v-model="manual.jobName" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" placeholder="如：AI 应用开发工程师" data-testid="manual-job" required />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">公司名称</label>
              <input v-model="manual.companyName" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" placeholder="如：南京云启软件" data-testid="manual-company" required />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">工作地点</label>
              <input v-model="manual.workLocation" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" placeholder="如：南京" data-testid="manual-location" required />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">发布日期</label>
              <input v-model="manual.publishDate" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" type="date" data-testid="manual-publish-date" required />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">来源渠道 <span class="text-[#a8382f]">*</span></label>
              <input v-model="manual.sourceChannel" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" placeholder="如：企业官网" data-testid="manual-source-channel" required />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">行业（可空）</label>
              <input v-model="manual.industry" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" data-testid="manual-industry" />
            </div>
          </div>
          <div>
            <label class="text-[9.5px] font-medium text-[#536b7e]">来源链接 <span class="text-[#a8382f]">*</span></label>
            <input v-model="manual.sourceUrl" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" placeholder="https://" data-testid="manual-source-url" required />
          </div>
          <div class="grid grid-cols-2 gap-2">
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">薪资（可空）</label>
              <input v-model="manual.salary" class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] outline-none" data-testid="manual-salary" />
            </div>
            <div>
              <label class="text-[9.5px] font-medium text-[#536b7e]">岗位描述（可空）</label>
              <textarea v-model="manual.jobText" class="mt-1 w-full rounded border border-[#d7e2ec] bg-white px-2 py-2 text-[10px] outline-none" rows="2" data-testid="manual-job-text" />
            </div>
          </div>
          <p v-if="manualMessage" class="rounded-sm border border-[#cfe3d9] bg-[#f2fbf7] px-2.5 py-1.5 text-[9px] text-[#177f59]" data-testid="manual-message">{{ manualMessage }}</p>
          <div class="flex justify-end">
            <button class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60" type="submit" :disabled="submitting" data-testid="manual-submit">
              提交补录
            </button>
          </div>
        </form>
        <div class="mt-3 border-t border-[#edf2f7] pt-2.5">
          <div class="text-[9px] text-[#8a99a7]">补录记录</div>
          <p class="mt-1.5 text-[9px] text-[#93a1af]">暂无本次补录记录。</p>
        </div>
      </article>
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
