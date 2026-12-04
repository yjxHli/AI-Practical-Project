<script setup lang="ts">
import type { JobTrend, Shortage } from '../../api/dashboard'
import JobTrendChart from './JobTrendChart.vue'

/**
 * 趋势图与紧缺双向组件容器：趋势折线复用 JobTrendChart，紧缺双向展示两个数量。
 * 紧缺数据不可用时显式提示，不显示 0（UH-17）。
 * Implements: spec.md#REQ-15、REQ-29、AC-19、AC-35；plan.md#3.2 `/dashboard/shortage`。
 */

defineProps<{
  trend?: JobTrend | null
  shortage?: Shortage | null
  loading?: boolean
  empty?: boolean
}>()
</script>

<template>
  <section class="trend-shortage">
    <JobTrendChart :trend="trend" :loading="loading" :empty="empty" />

    <article class="shortage-card" data-testid="shortage-card">
      <h3>技能紧缺双向</h3>
      <p v-if="loading" data-testid="shortage-loading">加载中…</p>
      <p v-else-if="empty" data-testid="shortage-empty">暂无数据</p>
      <div v-else-if="shortage" class="shortage-metrics">
        <div class="shortage-metric">
          <span data-testid="shortage-course-only-label">课程有、岗位无</span>
          <strong data-testid="shortage-course-only">{{ shortage.courseOnlyCount }}</strong>
        </div>
        <div class="shortage-metric">
          <span data-testid="shortage-job-only-label">岗位要、课程无</span>
          <strong data-testid="shortage-job-only">{{ shortage.jobOnlyCount }}</strong>
        </div>
      </div>
      <p v-else data-testid="shortage-unavailable">紧缺指标暂不可用，请稍后重试</p>
    </article>
  </section>
</template>
