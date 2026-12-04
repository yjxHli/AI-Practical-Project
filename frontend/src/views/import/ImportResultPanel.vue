<template>
  <section class="import-result-panel">
    <p data-testid="result-scope">数据口径：本次导入批次</p>

    <p v-if="errorMessage" data-testid="result-error">{{ errorMessage }}</p>

    <div v-if="result" class="result-body">
      <div class="stat-tags">
        <div data-testid="stat-total">总记录数：{{ result.totalRecords }}</div>
        <div data-testid="stat-valid">有效记录数：{{ result.validRecords }}</div>
        <div data-testid="stat-duplicate">重复记录数：{{ result.duplicateRecords }}</div>
        <div data-testid="stat-missing">缺失字段数量：{{ result.missingFieldRecords }}</div>
      </div>

      <div class="result-main">
        <div class="job-panel">
          <table class="job-table">
            <thead>
              <tr>
                <th>岗位名称</th>
                <th>城市</th>
                <th>月薪</th>
                <th>原始技能标签</th>
                <th>校验是否通过</th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="(job, index) in result.jobPage.records"
                :key="index"
                :data-testid="`job-row-${index}`"
              >
                <td>{{ job.jobName }}</td>
                <td>{{ job.city }}</td>
                <td>{{ job.salary }}</td>
                <td>{{ job.rawTags.join('、') }}</td>
                <td>{{ job.validated ? '通过' : '不通过' }}</td>
              </tr>
            </tbody>
          </table>
          <p v-if="result.jobPage.records.length === 0" data-testid="job-empty">本批次暂无岗位记录</p>
          <div class="job-pagination">
            <button
              data-testid="job-prev-page"
              :disabled="page <= 1"
              @click="changePage(page - 1)"
            >
              上一页
            </button>
            <span data-testid="job-page-info">{{ page }}/{{ totalPages }}</span>
            <button
              data-testid="job-next-page"
              :disabled="page >= totalPages"
              @click="changePage(page + 1)"
            >
              下一页
            </button>
          </div>
        </div>

        <aside class="quality-panel">
          <div data-testid="quality-required">
            必填字段完整率：{{ requiredCompleteText }}
          </div>
          <div data-testid="quality-duplicates">
            重复职位识别数量：{{ result.quality.duplicateJobCount }}
          </div>
          <div data-testid="quality-abnormal-salary">
            异常薪资范围数量：{{ result.quality.abnormalSalaryCount }}
          </div>
          <div data-testid="quality-tag-normalization">
            技能标签归一化完整度：{{ tagNormalizationText }}
          </div>
        </aside>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchImportResult, type ImportResult } from '../../api/imports'

/**
 * 导入结果面板：顶部四统计标签 + 岗位分页列表 + 右侧四质量指标（口径=本次导入批次，ASM-09）。
 * Implements: spec.md#REQ-06、AC-80、INV-09、UH-09；plan.md#3.2 ImportResultVO。
 */

const props = defineProps<{ taskId: number }>()

const PAGE_SIZE = 10

const result = ref<ImportResult | null>(null)
const page = ref(1)
const errorMessage = ref('')

const totalPages = computed(() => {
  const total = result.value?.jobPage.total ?? 0
  return Math.max(1, Math.ceil(total / PAGE_SIZE))
})

/** 分母为 0 时后端返回 null，显式展示“无法计算”，不伪造 0%。 */
const requiredCompleteText = computed(() => {
  const rate = result.value?.quality.requiredFieldCompleteRate
  return typeof rate === 'number' ? `${rate}%` : '无法计算'
})

/** 打标未完成时后端返回“标注进行中”，显式展示文本而不展示数值（INV-09）。 */
const tagNormalizationText = computed(() => {
  const rate = result.value?.quality.tagNormalizationRate
  if (typeof rate === 'number') {
    return `${rate}%`
  }
  return rate ? String(rate) : '无法计算'
})

onMounted(load)

async function load(): Promise<void> {
  errorMessage.value = ''
  try {
    result.value = await fetchImportResult(props.taskId, page.value, PAGE_SIZE)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载导入结果失败，请稍后重试'
  }
}

async function changePage(target: number): Promise<void> {
  if (target < 1 || target > totalPages.value) {
    return
  }
  page.value = target
  await load()
}
</script>
