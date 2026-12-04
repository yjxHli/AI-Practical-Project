<template>
  <section data-testid="step-analysis">
    <h2>自动分析结果预览</h2>
    <p class="muted">{{ statusText }}</p>
    <p v-if="errorMessage" class="error" data-testid="analysis-error">{{ errorMessage }}</p>

    <template v-if="preview">
      <ol class="stages">
        <li
          v-for="stage in preview.stages"
          :key="stage.code"
          :data-testid="`stage-${stage.code}`"
        >
          <strong>{{ stage.name }}</strong>
          <span :class="['badge', stage.status.toLowerCase()]">{{ stageLabel(stage.status) }}</span>
          <small>{{ stage.detail }}</small>
        </li>
      </ol>

      <p v-if="ai?.summary" class="summary" data-testid="analysis-summary">{{ ai.summary }}</p>

      <template v-if="ai">
        <h3>课程技能点匹配</h3>
        <ul
          v-if="ai.matchedSkillPoints.length > 0"
          class="matched-list"
          data-testid="analysis-matched-skill-points"
        >
          <li v-for="point in ai.matchedSkillPoints" :key="`${point.courseName}-${point.pointName}`">
            <strong>{{ point.pointName }}</strong>
            <small v-if="point.courseName">· {{ point.courseName }}</small>
            <small v-if="point.evidence">— {{ point.evidence }}</small>
          </li>
        </ul>
        <p v-else class="muted">本批次暂未匹配到课程已有技能点</p>

        <template v-if="ai.emergingSkills.length > 0">
          <h3>新兴技能预警</h3>
          <ul class="warning-list" data-testid="analysis-emerging-list">
            <li v-for="skill in ai.emergingSkills" :key="skill">{{ skill }}</li>
          </ul>
        </template>
      </template>

      <div class="metrics">
        <div class="metric">
          <span>识别技能标签</span>
          <strong data-testid="analysis-tag-total">{{ preview.skillTagTotal }}</strong>
          <small v-if="ai">新增技能 {{ ai.newSkillCount }} 项</small>
        </div>
        <div class="metric">
          <span>新兴技能预警</span>
          <strong data-testid="analysis-emerging-skills">{{ emergingCount }}</strong>
          <small>{{ emergingText }}</small>
        </div>
        <div class="metric">
          <span>岗位类别</span>
          <strong data-testid="analysis-job-categories">{{ preview.jobCategoryCount }}</strong>
          <small v-if="ai">新增 {{ ai.newJobFamilyCount }} 个岗位族</small>
        </div>
        <div class="metric">
          <span>分析置信度</span>
          <strong data-testid="analysis-confidence">{{ confidenceText }}</strong>
          <small>{{ confidenceGapText }}</small>
        </div>
        <div class="metric">
          <span>数据质量</span>
          <strong data-testid="analysis-quality">{{ preview.dataQualityRate.toFixed(1) }}%</strong>
        </div>
        <div class="metric">
          <span>模型版本</span>
          <strong data-testid="analysis-model">{{ preview.modelVersion ?? '未记录' }}</strong>
        </div>
      </div>

      <p
        v-if="preview.aiStatus === 'UNAVAILABLE' && preview.aiMessage"
        class="hint"
        data-testid="analysis-ai-status"
      >
        {{ preview.aiMessage }}
      </p>

      <template v-if="ai && ai.skillChanges.length > 0">
        <h3>技能热度变化概览</h3>
        <ul class="heat-list" data-testid="analysis-skill-changes">
          <li v-for="change in ai.skillChanges" :key="change.skillName">
            <div class="heat-head">
              <span>{{ change.skillName }}</span>
              <strong>{{ growthText(change.growthPct) }}</strong>
            </div>
            <div class="bar">
              <div class="bar-inner" :style="{ width: barWidth(change.growthPct) }"></div>
            </div>
          </li>
        </ul>
      </template>

      <h3>本批次技能热度分布</h3>
      <ul data-testid="analysis-top-skills">
        <li v-for="skill in preview.topSkills" :key="skill.skillName">
          {{ skill.skillName }} · {{ skill.recordCount }} 条岗位
        </li>
        <li v-if="preview.topSkills.length === 0" class="muted">本批次暂无技能标签</li>
      </ul>
    </template>

    <div class="actions">
      <button data-testid="analysis-refresh" :disabled="analyzing" @click="refresh">刷新</button>
      <button data-testid="to-result" @click="$emit('to-result')">
        查看导入结果
      </button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import {
  fetchImportAnalysis,
  runImportAnalysis,
  type ImportAnalysisPreview
} from '../../api/imports'

/**
 * 步骤4 自动分析结果预览：GET 只读取阶段与库内统计，阶段状态热更新；
 * 打标完成后自动触发后端基于本批次上传内容调用大模型并返回四阶段结论。
 * Implements: spec.md#REQ-06、AC-80；plan.md#3.2 `/imports/tasks/{id}/analysis`。
 */

const props = defineProps<{ taskId: number }>()
defineEmits<{ (e: 'to-result'): void }>()

const STAGE_LABELS: Record<string, string> = {
  DONE: '完成',
  RUNNING: '进行中',
  PENDING: '待开始',
  FAILED: '失败'
}

/** 打标/分析进行中时的热更新间隔。 */
const POLL_INTERVAL_MS = 3000

const preview = ref<ImportAnalysisPreview | null>(null)
const errorMessage = ref('')
const analyzing = ref(false)

const ai = computed(() => preview.value?.aiAnalysis ?? null)

const emergingCount = computed(() => (ai.value ? String(ai.value.emergingSkills.length) : '—'))
const emergingText = computed(() => {
  if (!ai.value) {
    return ''
  }
  return ai.value.emergingSkills.length > 0 ? ai.value.emergingSkills.join('、') : '暂无预警'
})
const confidenceText = computed(() =>
  ai.value?.confidencePct != null ? `${ai.value.confidencePct.toFixed(1)}%` : '—'
)
const confidenceGapText = computed(() => {
  const gap = ai.value?.confidenceBenchmarkGapPp
  if (gap == null) {
    return ''
  }
  return `${gap >= 0 ? '高于' : '低于'}基准 ${Math.abs(gap).toFixed(1)}pp`
})

function growthText(value: number | null): string {
  if (value == null) {
    return '—'
  }
  return `${value >= 0 ? '+' : ''}${value.toFixed(1)}%`
}

function barWidth(value: number | null): string {
  if (value == null) {
    return '0%'
  }
  return `${Math.max(6, Math.min(100, Math.abs(value) * 4))}%`
}

const statusText = computed(() => {
  const status = preview.value?.status
  if (status === 'FAILED') {
    return '自动分析失败，请在任务列表查看原因后重试。'
  }
  if (status === 'ANALYZING') {
    return '自动分析进行中，阶段状态将自动更新。'
  }
  if (preview.value?.aiStatus === 'NOT_RUN') {
    return 'AI 分析将自动开始，请稍候。'
  }
  return '分析结果已生成，数据已写入产业数据库。'
})

function stageLabel(status: string): string {
  return STAGE_LABELS[status] ?? status
}

let pollTimer: ReturnType<typeof setTimeout> | null = null
let unmounted = false

onMounted(async () => {
  await refresh()
  schedulePoll()
})

onBeforeUnmount(() => {
  unmounted = true
  stopPoll()
})

/** 进入本步骤后：打标已完成且尚未分析时自动触发 AI 分析。 */
async function refresh(): Promise<void> {
  errorMessage.value = ''
  try {
    preview.value = await fetchImportAnalysis(props.taskId)
    if (preview.value.status === 'COMPLETED' && preview.value.aiStatus === 'NOT_RUN') {
      await runAnalysis()
    }
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载分析结果失败，请稍后重试'
  }
}

/** 轮询热更新：打标未完成时持续刷新阶段状态，完成或失败后停止。 */
function schedulePoll(): void {
  stopPoll()
  if (unmounted || !shouldPoll()) {
    return
  }
  pollTimer = setTimeout(async () => {
    pollTimer = null
    await refresh()
    schedulePoll()
  }, POLL_INTERVAL_MS)
}

function shouldPoll(): boolean {
  const status = preview.value?.status
  return status != null && status !== 'COMPLETED' && status !== 'FAILED'
}

function stopPoll(): void {
  if (pollTimer !== null) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

async function runAnalysis(): Promise<void> {
  errorMessage.value = ''
  analyzing.value = true
  try {
    preview.value = await runImportAnalysis(props.taskId)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : 'AI 分析失败，请稍后重试'
  } finally {
    analyzing.value = false
  }
}
</script>

<style scoped>
.muted {
  color: #6b7280;
}
.error {
  color: #dc2626;
}
.stages {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 12px;
  padding: 0;
  list-style: none;
}
.stages li {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}
.badge {
  align-self: flex-start;
  border-radius: 999px;
  padding: 1px 8px;
  font-size: 12px;
  background: #e5e7eb;
}
.badge.done {
  background: #dcfce7;
  color: #166534;
}
.badge.running {
  background: #dbeafe;
  color: #1d4ed8;
}
.badge.failed {
  background: #fee2e2;
  color: #b91c1c;
}
.metrics {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
  margin: 16px 0;
}
.metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  background: #f9fafb;
  border-radius: 8px;
}
.metric small {
  color: #6b7280;
  font-size: 12px;
}
.summary {
  margin: 12px 0 0;
  padding: 10px 12px;
  background: #f0f7ff;
  border-left: 3px solid #1d4ed8;
  border-radius: 6px;
  color: #1f2937;
  font-size: 13px;
}
.hint {
  color: #b45309;
  font-size: 12px;
}
.matched-list {
  display: grid;
  gap: 6px;
  padding-left: 18px;
  font-size: 13px;
}
.matched-list small {
  margin-left: 6px;
  color: #6b7280;
}
.warning-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 0;
  list-style: none;
}
.warning-list li {
  padding: 2px 10px;
  border-radius: 999px;
  background: #fef3c7;
  color: #92400e;
  font-size: 12px;
}
.heat-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 12px 24px;
  padding: 0;
  list-style: none;
}
.heat-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  font-size: 13px;
  margin-bottom: 6px;
}
.bar {
  height: 8px;
  background: #e5e7eb;
  border-radius: 999px;
  overflow: hidden;
}
.bar-inner {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #1d4ed8, #60a5fa);
}
.actions {
  display: flex;
  gap: 12px;
  margin-top: 16px;
}
</style>
