<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { fetchAiInsight, type AiInsight } from '../api/analysis'
import type { DashboardFilter } from '../api/dashboard'

/**
 * 看板/岗位与技能分析页 AI 洞察卡：展示大模型摘要、新兴技能预警、置信度与技能热度变化。
 * 数据随筛选条件变化自动刷新；模型不可用时显式展示原因，不伪造置信度。
 * Implements: spec.md#REQ-32、REQ-42；plan.md#3.2 /api/v1/analysis/ai-insight。
 */

const props = defineProps<{ filter: DashboardFilter }>()

const insight = ref<AiInsight | null>(null)
const loading = ref(false)
const errorMessage = ref('')

const confidenceText = computed(() =>
  insight.value?.confidencePct != null ? `${insight.value.confidencePct.toFixed(1)}%` : '—'
)
const gapText = computed(() => {
  const gap = insight.value?.confidenceBenchmarkGapPp
  if (gap == null) {
    return ''
  }
  return `${gap >= 0 ? '高于' : '低于'}基准 ${Math.abs(gap).toFixed(1)}pp`
})
const emergingNames = computed(() =>
  insight.value && insight.value.emergingSkills.length > 0
    ? insight.value.emergingSkills.map((item) => item.skillName).join('、')
    : '暂无预警'
)
const statusText = computed(() => {
  if (loading.value) {
    return '分析中'
  }
  if (insight.value?.status === 'OK') {
    return 'AI 自动分析完成'
  }
  return 'AI 洞察不可用'
})

function growthText(value: number | null): string {
  if (value == null) {
    return '—'
  }
  return `${value >= 0 ? '+' : ''}${value.toFixed(1)}%`
}

function warningClass(level: string): string {
  return level === '高预警' ? 'high' : 'medium'
}

function barWidth(value: number | null): string {
  if (value == null) {
    return '0%'
  }
  return `${Math.max(6, Math.min(100, Math.abs(value) * 4))}%`
}

async function load(): Promise<void> {
  loading.value = true
  errorMessage.value = ''
  try {
    insight.value = await fetchAiInsight({ ...props.filter })
  } catch (cause) {
    insight.value = null
    errorMessage.value = cause instanceof Error ? cause.message : 'AI 洞察加载失败'
  } finally {
    loading.value = false
  }
}

watch(() => props.filter, load, { deep: true })
onMounted(load)
</script>

<template>
  <section class="ai-panel" data-testid="ai-insight">
    <header class="ai-head">
      <div>
        <h3>AI 分析洞察</h3>
        <p class="muted">基于当前筛选周期的岗位与技能统计，由大模型生成</p>
      </div>
      <span
        :class="['status-badge', insight?.status === 'OK' ? 'ok' : 'warn']"
        data-testid="ai-insight-status-badge"
      >
        {{ statusText }}
      </span>
    </header>

    <p v-if="loading" class="muted">AI 分析中…</p>
    <p v-else-if="errorMessage" class="error" data-testid="ai-insight-error">{{ errorMessage }}</p>
    <template v-else-if="insight">
      <p v-if="insight.summary" class="summary" data-testid="ai-insight-summary">
        {{ insight.summary }}
      </p>
      <p
        v-if="insight.status !== 'OK' && insight.message"
        class="hint"
        data-testid="ai-insight-status"
      >
        {{ insight.message }}
      </p>

      <div class="metrics">
        <div class="metric">
          <span>识别技能标签</span>
          <strong data-testid="ai-insight-tag-total">{{ insight.skillTagTotal }}</strong>
          <small>新增技能 {{ insight.newSkillCount }} 项</small>
        </div>
        <div class="metric">
          <span>新兴技能预警</span>
          <strong data-testid="ai-insight-emerging-count">{{ insight.emergingSkills.length }}</strong>
          <small>{{ emergingNames }}</small>
        </div>
        <div class="metric">
          <span>有效岗位</span>
          <strong>{{ insight.totalJobs }}</strong>
          <small>周期 {{ insight.periodLabel }}</small>
        </div>
        <div class="metric">
          <span>分析置信度</span>
          <strong data-testid="ai-insight-confidence">{{ confidenceText }}</strong>
          <small>{{ gapText }}</small>
        </div>
      </div>

      <div v-if="insight.emergingSkills.length > 0" class="block" data-testid="ai-insight-emerging">
        <h4>新兴技能预警</h4>
        <ul class="emerging-list">
          <li v-for="skill in insight.emergingSkills" :key="skill.skillName">
            <div class="row">
              <span>{{ skill.skillName }}</span>
              <em :class="['warning', warningClass(skill.warningLevel)]">{{ skill.warningLevel }}</em>
              <strong>{{ growthText(skill.growthPct) }}</strong>
            </div>
          </li>
        </ul>
      </div>

      <div v-if="insight.skillChanges.length > 0" class="block" data-testid="ai-insight-changes">
        <h4>技能热度变化</h4>
        <ul class="change-list">
          <li v-for="change in insight.skillChanges" :key="change.skillName">
            <div class="row">
              <span>{{ change.skillName }}</span>
              <strong>{{ growthText(change.growthPct) }}</strong>
            </div>
            <div class="row heat-row">
              <span class="muted">热度指数</span>
              <span class="heat">{{ change.heatIndex ?? '—' }}</span>
            </div>
            <div class="bar">
              <div class="bar-inner" :style="{ width: barWidth(change.growthPct) }"></div>
            </div>
          </li>
        </ul>
      </div>
    </template>
  </section>
</template>

<style scoped>
.ai-panel {
  padding: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  color: #111827;
}

.ai-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.ai-head h3 {
  margin: 0 0 4px;
  font-size: 15px;
}

.status-badge {
  border-radius: 999px;
  padding: 2px 10px;
  font-size: 12px;
  white-space: nowrap;
}

.status-badge.ok {
  background: #dcfce7;
  color: #166534;
}

.status-badge.warn {
  background: #fef3c7;
  color: #92400e;
}

.summary {
  margin: 0 0 12px;
  padding: 10px 12px;
  background: #f0f7ff;
  border-left: 3px solid #1d4ed8;
  border-radius: 6px;
  font-size: 13px;
}

.metrics {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
}

.metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  background: #f9fafb;
  border-radius: 8px;
}

.metric strong {
  font-size: 22px;
}

.metric small {
  color: #6b7280;
  font-size: 12px;
}

.block {
  margin-top: 16px;
}

.block h4 {
  margin: 0 0 8px;
  font-size: 13px;
}

.emerging-list,
.change-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.emerging-list li {
  padding: 8px 0;
  border-bottom: 1px solid #eef2f6;
}

.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 13px;
}

.warning {
  border-radius: 4px;
  padding: 1px 6px;
  font-size: 11px;
  font-style: normal;
}

.warning.high {
  background: #fdeeea;
  color: #ad4f3c;
}

.warning.medium {
  background: #fff6e6;
  color: #976518;
}

.change-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  gap: 12px 24px;
}

.bar {
  height: 8px;
  margin-top: 6px;
  background: #e5e7eb;
  border-radius: 999px;
  overflow: hidden;
}

.heat-row {
  margin-top: 2px;
  font-size: 12px;
}

.heat {
  font-weight: 600;
  color: #244864;
}

.bar-inner {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #1d4ed8, #60a5fa);
}

.muted {
  color: #6b7280;
  margin: 0;
}

.error {
  color: #b91c1c;
}

.hint {
  color: #b45309;
  font-size: 12px;
}
</style>
