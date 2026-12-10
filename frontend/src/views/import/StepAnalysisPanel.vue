<template>
  <section data-testid="step-analysis">
    <div class="flex flex-wrap items-start justify-between gap-2">
      <div>
        <h4 class="text-[13px] font-semibold text-[#25465e]">自动分析结果预览</h4>
        <p class="mt-0.5 text-[9px] text-[#8595a4]">{{ statusText }}</p>
      </div>
      <span
        v-if="preview && preview.status === 'COMPLETED'"
        class="flex items-center gap-1 rounded-sm border border-[#bfe3d4] bg-[#f2fbf7] px-2 py-1 text-[9px] font-medium text-[#177f59]"
      >
        <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-check-circle-bold" /></svg>
        分析完成
      </span>
      <span v-else-if="preview" class="rounded-sm border border-[#f0ddb8] bg-[#fffaf1] px-2 py-1 text-[9px] font-medium text-[#96661e]">
        {{ stageLabel(preview.status) }}
      </span>
    </div>
    <p v-if="errorMessage" class="mt-2 rounded-sm border border-[#f0c8bf] bg-[#fff4f1] px-2.5 py-1.5 text-[9px] text-[#a8382f]" data-testid="analysis-error">{{ errorMessage }}</p>

    <template v-if="preview">
      <div class="mt-3 flex items-center gap-2 overflow-x-auto rounded-sm border border-[#dce8f2] bg-[#f8fbfe] px-3 py-3">
        <template v-for="(stage, index) in preview.stages" :key="stage.code">
          <div class="flex min-w-[130px] items-center gap-2" :data-testid="`stage-${stage.code}`">
            <span
              class="grid h-5 w-5 place-items-center rounded-full text-[9px]"
              :class="stage.status === 'DONE'
                ? 'bg-[#218467] text-white'
                : stage.status === 'RUNNING'
                  ? 'bg-[#2f7dab] text-white'
                  : stage.status === 'FAILED'
                    ? 'bg-[#b6564c] text-white'
                    : 'border border-[#c9d7e3] bg-[#f6f9fb] text-[#8091a1]'"
            >
              {{ stage.status === 'DONE' ? '✓' : index + 1 }}
            </span>
            <div>
              <div class="text-[9px] font-medium text-[#31536b]">{{ stage.name }}</div>
              <div class="text-[7.5px] text-[#8b9aa8]">{{ stageLabel(stage.status) }} · {{ stage.detail }}</div>
            </div>
          </div>
          <div v-if="index < preview.stages.length - 1" class="h-px min-w-[18px] flex-1 bg-[#c7dceb]"></div>
        </template>
      </div>

      <div class="mt-3 grid grid-cols-2 gap-2.5 xl:grid-cols-4">
        <div class="rounded-sm border border-[#e0eaf2] bg-white p-3">
          <div class="text-[8.5px] text-[#8393a1]">识别技能标签</div>
          <div class="num mt-1 text-[18px] font-semibold text-[#1f415a]" data-testid="analysis-tag-total">{{ preview.skillTagTotal }}</div>
          <div v-if="ai" class="mt-1 text-[7.5px] text-[#93a1ad]">新增技能 {{ ai.newSkillCount }} 项</div>
        </div>
        <div class="rounded-sm border border-[#e0eaf2] bg-white p-3">
          <div class="text-[8.5px] text-[#8393a1]">新兴技能预警</div>
          <div class="num mt-1 text-[18px] font-semibold text-[#1f415a]" data-testid="analysis-emerging-skills">{{ emergingCount }}</div>
          <div class="mt-1 text-[7.5px] text-[#93a1ad]">{{ emergingText }}</div>
        </div>
        <div class="rounded-sm border border-[#e0eaf2] bg-white p-3">
          <div class="text-[8.5px] text-[#8393a1]">岗位类别</div>
          <div class="num mt-1 text-[18px] font-semibold text-[#1f415a]" data-testid="analysis-job-categories">{{ preview.jobCategoryCount }}</div>
          <div v-if="ai" class="mt-1 text-[7.5px] text-[#93a1ad]">新增 {{ ai.newJobFamilyCount }} 个岗位族</div>
        </div>
        <div class="rounded-sm border border-[#e0eaf2] bg-white p-3">
          <div class="text-[8.5px] text-[#8393a1]">分析置信度</div>
          <div class="num mt-1 text-[18px] font-semibold text-[#16815b]" data-testid="analysis-confidence">{{ confidenceText }}</div>
          <div class="mt-1 text-[7.5px] text-[#93a1ad]">{{ confidenceGapText }}</div>
        </div>
        <div class="rounded-sm border border-[#e0eaf2] bg-white p-3">
          <div class="text-[8.5px] text-[#8393a1]">数据质量</div>
          <div class="num mt-1 text-[18px] font-semibold text-[#1f415a]" data-testid="analysis-quality">{{ preview.dataQualityRate.toFixed(1) }}%</div>
          <div class="mt-1 text-[7.5px] text-[#93a1ad]">本批次校验通过率</div>
        </div>
        <div class="rounded-sm border border-[#e0eaf2] bg-white p-3">
          <div class="text-[8.5px] text-[#8393a1]">模型版本</div>
          <div class="mt-1 truncate text-[11px] font-semibold text-[#2f5069]" data-testid="analysis-model">{{ preview.modelVersion ?? '未记录' }}</div>
          <div class="mt-1 text-[7.5px] text-[#93a1ad]">外部大模型分析</div>
        </div>
      </div>

      <div v-if="ai?.summary" class="mt-3 rounded-sm border border-[#dce8f2] bg-[#f9fbfd] p-3">
        <div class="text-[9px] font-semibold text-[#36566e]">AI 分析结论</div>
        <p class="mt-1 text-[9px] leading-4 text-[#5d7487]" data-testid="analysis-summary">{{ ai.summary }}</p>
      </div>

      <div v-if="ai" class="mt-3 grid grid-cols-2 gap-3">
        <div class="rounded-sm border border-[#dce8f2] bg-white p-3">
          <div class="text-[9px] font-semibold text-[#36566e]">课程技能点匹配</div>
          <div v-if="ai.matchedSkillPoints.length > 0" class="mt-2 flex flex-wrap gap-1.5" data-testid="analysis-matched-skill-points">
            <span
              v-for="point in ai.matchedSkillPoints"
              :key="`${point.courseName}-${point.pointName}`"
              class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[8px] text-[#34668a]"
              :title="`${point.courseName ?? ''} ${point.evidence ?? ''}`"
            >
              {{ point.pointName }}<template v-if="point.courseName"> · {{ point.courseName }}</template>
            </span>
          </div>
          <p v-else class="mt-2 text-[8px] text-[#93a1af]">本批次暂未匹配到课程已有技能点</p>
        </div>
        <div class="rounded-sm border border-[#dce8f2] bg-white p-3">
          <div class="text-[9px] font-semibold text-[#36566e]">新兴技能预警</div>
          <div v-if="ai.emergingSkills.length > 0" class="mt-2 flex flex-wrap gap-1.5" data-testid="analysis-emerging-list">
            <span v-for="skill in ai.emergingSkills" :key="skill" class="rounded-sm bg-[#fff5e6] px-1.5 py-0.5 text-[8px] text-[#96661e]">{{ skill }}</span>
          </div>
          <p v-else class="mt-2 text-[8px] text-[#93a1af]">暂无预警技能</p>
        </div>
      </div>

      <p
        v-if="preview.aiStatus === 'UNAVAILABLE' && preview.aiMessage"
        class="mt-3 rounded-sm border border-[#f0ddb8] bg-[#fffaf1] px-3 py-2 text-[9px] text-[#846538]"
        data-testid="analysis-ai-status"
      >
        {{ preview.aiMessage }}
      </p>

      <div v-if="ai && ai.skillChanges.length > 0" class="mt-3 rounded-sm border border-[#dce8f2] bg-[#f9fbfd] p-3">
        <div class="text-[9px] font-semibold text-[#36566e]">技能热度变化预览</div>
        <div class="mt-2 grid grid-cols-2 gap-x-5 gap-y-2" data-testid="analysis-skill-changes">
          <div v-for="change in ai.skillChanges" :key="change.skillName">
            <div class="flex justify-between text-[8px]">
              <span class="text-[#5d7487]">{{ change.skillName }}</span>
              <span class="num text-[#16815b]">{{ growthText(change.growthPct) }}</span>
            </div>
            <div class="mt-1 h-1.5 overflow-hidden rounded-full bg-[#e9eff4]">
              <div class="h-full rounded-full bg-[#1f6b9e]" :style="{ width: barWidth(change.growthPct) }"></div>
            </div>
          </div>
        </div>
      </div>

      <div class="mt-3 rounded-sm border border-[#dce8f2] bg-white p-3">
        <div class="text-[9px] font-semibold text-[#36566e]">本批次技能热度分布</div>
        <div v-if="preview.topSkills.length > 0" class="mt-2 flex flex-wrap gap-1.5" data-testid="analysis-top-skills">
          <span v-for="skill in preview.topSkills" :key="skill.skillName" class="rounded-sm bg-[#f1f6fa] px-2 py-1 text-[8px] text-[#4a7089]">
            {{ skill.skillName }} · {{ skill.recordCount }} 条
          </span>
        </div>
        <p v-else class="mt-2 text-[8px] text-[#93a1af]">本批次暂无技能标签</p>
      </div>
    </template>

    <div class="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-[#edf2f6] pt-3">
      <span class="text-[8px] text-[#9aa7b4]">当前阶段：自动分析 · 阶段状态将自动更新</span>
      <div class="flex items-center gap-2">
        <button
          v-if="preview && preview.status === 'COMPLETED'"
          class="flex h-8 items-center gap-1.5 rounded border border-[#d3dfe9] bg-white px-3 text-[10px] text-[#5d7284] hover:bg-[#f7fafc] disabled:opacity-60"
          type="button"
          data-testid="analysis-rerun"
          :disabled="analyzing"
          @click="runAnalysis"
        >
          重新分析
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded border border-[#d3dfe9] bg-white px-3 text-[10px] text-[#5d7284] hover:bg-[#f7fafc] disabled:opacity-60"
          type="button"
          data-testid="analysis-refresh"
          :disabled="analyzing"
          @click="refresh"
        >
          <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-refresh-circle-linear" /></svg>
          刷新
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a]"
          type="button"
          data-testid="to-result"
          @click="$emit('to-result')"
        >
          查看导入结果
          <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
        </button>
      </div>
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
  if (preview.value?.aiStatus === 'RUNNING') {
    return 'AI 分析进行中，请稍候。'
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
  if (status == null) {
    return false
  }
  if (status !== 'COMPLETED' && status !== 'FAILED') {
    return true
  }
  // 任务已完成但 AI 分析仍在执行（其他标签页/上次请求触发）时继续轮询结果。
  return preview.value?.aiStatus === 'RUNNING'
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
  schedulePoll()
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
</style>
