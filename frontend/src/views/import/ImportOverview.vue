<template>
  <section class="mt-4">
    <div class="grid grid-cols-2 gap-3.5 xl:grid-cols-3">
      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <span class="text-[11px] text-[#677b8f]">本周导入任务</span>
          <svg class="ic text-[18px] text-[#2d78aa]" aria-hidden="true"><use href="#i-upload-square-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
          {{ weekTotal }}<span class="ml-1 text-[10px] font-normal text-[#8191a2]">个</span>
        </div>
        <div class="mt-1 flex flex-wrap gap-2 text-[10px] text-[#8c9ba9]">
          <span data-testid="overview-completed">完成 {{ overview?.weekCompletedCount ?? '—' }}</span>
          <span data-testid="overview-analyzing">分析中 {{ overview?.weekAnalyzingCount ?? '—' }}</span>
          <span data-testid="overview-pending">待处理 {{ overview?.weekPendingCount ?? '—' }}</span>
        </div>
      </article>

      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <span class="text-[11px] text-[#677b8f]">今日处理记录</span>
          <svg class="ic text-[18px] text-[#5b6db7]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
          <span data-testid="overview-today-processed">{{ overview ? overview.todayProcessedRecords : '—' }}</span>
          <span class="ml-1 text-[10px] font-normal text-[#8191a2]">条</span>
        </div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">
          <span data-testid="overview-today-valid">去重后有效记录 {{ overview?.todayValidRecords ?? '—' }}</span>
        </div>
      </article>

      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <span class="text-[11px] text-[#677b8f]">自动分析耗时</span>
          <svg class="ic text-[18px] text-[#b17b2b]" aria-hidden="true"><use href="#i-clock-circle-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="overview-analysis-duration">{{ durationText }}</div>
        <div class="mt-1 flex flex-wrap gap-2 text-[10px] text-[#8c9ba9]">
          <span data-testid="overview-model-version">模型版本 {{ overview?.modelVersion ?? '—' }}</span>
          <span data-testid="overview-queue-priority">队列优先级 {{ overview?.queuePriority ?? '—' }}</span>
        </div>
      </article>
    </div>

    <p v-if="errorMessage" class="mt-3 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="overview-error">{{ errorMessage }}</p>

    <div class="mt-4 grid grid-cols-12 gap-4">
      <article class="col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8">
        <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
          <div class="flex items-center gap-2.5">
            <div class="grid h-8 w-8 place-items-center rounded bg-[#eaf4fc]">
              <svg class="ic text-[18px] text-[#1d6498]" aria-hidden="true"><use href="#i-cloud-upload-bold-duotone" /></svg>
            </div>
            <div>
              <div class="flex items-center gap-2">
                <h3 class="text-[13px] font-semibold text-[#17344f]">招聘数据导入任务</h3>
                <span v-if="taskCode" class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[8px] text-[#3e6c8c]">{{ taskCode }}</span>
              </div>
              <p class="mt-0.5 text-[9px] text-[#8a99a7]">当前阶段：{{ steps[currentStep - 1] ?? steps[0] }}</p>
            </div>
          </div>
        </div>

        <div class="border-b border-[#edf2f7] bg-[#fbfcfd] px-5 py-4">
          <ol class="grid grid-cols-5">
            <li
              v-for="(step, index) in steps"
              :key="step"
              class="relative flex items-center gap-2"
              :class="{ active: currentStep === index + 1, done: currentStep > index + 1 }"
              :data-testid="`flow-step-${index + 1}`"
            >
              <span
                class="grid h-6 w-6 shrink-0 place-items-center rounded-full text-[10px] font-semibold"
                :class="currentStep > index + 1
                  ? 'bg-[#218467] text-white'
                  : currentStep === index + 1
                    ? 'border-2 border-[#1d6295] bg-white text-[#1d6295]'
                    : 'border border-[#c9d7e3] bg-[#f6f9fb] font-medium text-[#8091a1]'"
              >
                {{ currentStep > index + 1 ? '✓' : index + 1 }}
              </span>
              <div class="min-w-0">
                <div class="text-[9.5px]" :class="currentStep === index + 1 ? 'font-semibold text-[#1c5a87]' : currentStep > index + 1 ? 'font-medium text-[#2e5d4c]' : 'text-[#687c8e]'">{{ step }}</div>
                <div class="mt-0.5 text-[8px]" :class="currentStep > index + 1 ? 'text-[#91a0ad]' : currentStep === index + 1 ? 'text-[#b07b2a]' : 'text-[#9aa7b4]'">
                  {{ currentStep > index + 1 ? '已完成' : currentStep === index + 1 ? '进行中' : '待开始' }}
                </div>
              </div>
              <div v-if="index < steps.length - 1" class="absolute left-7 right-0 top-3 h-px bg-[#d7e3ed]"></div>
            </li>
          </ol>
        </div>

        <div class="p-4">
          <slot name="wizard" />
        </div>
      </article>

      <aside class="col-span-12 space-y-4 xl:col-span-4">
        <article v-if="spec" class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="spec-section">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">导入规范</h3>
          </div>
          <div class="mt-3 space-y-2.5">
            <div class="flex items-start gap-2">
              <span class="mt-0.5 grid h-5 w-5 shrink-0 place-items-center rounded bg-[#eef5fb] text-[8px] font-semibold text-[#316b92]">01</span>
              <div><div class="text-[9.5px] font-medium text-[#37536a]">文件格式与编码</div><p class="mt-0.5 text-[8.5px] leading-4 text-[#7c8e9e]">{{ spec.supportedFormats.join('、') }}；{{ spec.formatNote }}</p></div>
            </div>
            <div class="flex items-start gap-2">
              <span class="mt-0.5 grid h-5 w-5 shrink-0 place-items-center rounded bg-[#eef5fb] text-[8px] font-semibold text-[#316b92]">02</span>
              <div><div class="text-[9.5px] font-medium text-[#37536a]">必填字段</div><p class="mt-0.5 text-[8.5px] leading-4 text-[#7c8e9e]">{{ spec.requiredFields.join('、') }}</p></div>
            </div>
            <div class="flex items-start gap-2">
              <span class="mt-0.5 grid h-5 w-5 shrink-0 place-items-center rounded bg-[#eef5fb] text-[8px] font-semibold text-[#316b92]">03</span>
              <div><div class="text-[9.5px] font-medium text-[#37536a]">行业分类</div><p class="mt-0.5 text-[8.5px] leading-4 text-[#7c8e9e]">{{ spec.industryRule }}</p></div>
            </div>
            <div class="flex items-start gap-2">
              <span class="mt-0.5 grid h-5 w-5 shrink-0 place-items-center rounded bg-[#eef5fb] text-[8px] font-semibold text-[#316b92]">04</span>
              <div><div class="text-[9.5px] font-medium text-[#37536a]">技能字段建议</div><p class="mt-0.5 text-[8.5px] leading-4 text-[#7c8e9e]">{{ spec.skillRule }}</p></div>
            </div>
            <div class="flex items-start gap-2">
              <span class="mt-0.5 grid h-5 w-5 shrink-0 place-items-center rounded bg-[#eef5fb] text-[8px] font-semibold text-[#316b92]">05</span>
              <div><div class="text-[9.5px] font-medium text-[#37536a]">数据合规</div><p class="mt-0.5 text-[8.5px] leading-4 text-[#7c8e9e]">{{ spec.compliance }}</p></div>
            </div>
          </div>
          <button class="mt-3 flex h-7 w-full items-center justify-center gap-1.5 rounded border border-[#cfdeea] bg-[#f9fbfd] text-[9px] text-[#346684] hover:bg-[#f2f8fc]" type="button" data-testid="show-field-recognition" @click="onShowRecognition">
            查看字段映射说明
          </button>
          <p v-if="specError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="spec-error">{{ specError }}</p>
        </article>

        <slot name="side" />

        <article v-if="recognition" class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="recognition-section">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">字段识别说明</h3>
          </div>
          <div class="mt-3 rounded-sm bg-[#f7fafc] p-3">
            <div v-for="item in recognitionRates" :key="item.testId" :data-testid="item.testId">
              <div class="flex items-center justify-between text-[9px]">
                <span class="text-[#647a8c]">{{ item.label }}</span>
                <span class="num font-medium text-[#1c7b5c]">{{ item.value }}%</span>
              </div>
              <div class="mt-1 h-1 overflow-hidden rounded-full bg-[#e5edf3]">
                <div class="h-full rounded-full bg-[#2b8d6e]" :style="{ width: `${Math.min(100, item.value)}%` }"></div>
              </div>
            </div>
          </div>
          <ul class="mt-2 list-disc space-y-1 pl-4 text-[9px] leading-4 text-[#96661e]">
            <li v-for="(item, index) in recognition.highRiskFields" :key="item.fieldName" :data-testid="`high-risk-${index}`">
              {{ item.fieldName }}（{{ item.recognitionRate }}%）：{{ item.advice }}
            </li>
          </ul>
        </article>
      </aside>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  fetchFieldRecognition,
  fetchImportOverview,
  fetchImportSpec,
  type FieldRecognition,
  type ImportOverview,
  type ImportSpec
} from '../../api/imports'

/**
 * 导入页骨架：KPI 概览 + 左侧导入任务卡（五步流程 + 向导插槽）+ 右侧规范/任务/识别说明栏。
 * 视觉对齐 prototype.html `data-page="import"`。
 * Implements: spec.md#REQ-55/70/71、AC-81、AC-82、AC-83；plan.md#3.2 /imports/overview。
 */

withDefaults(
  defineProps<{ currentStep?: number; taskCode?: string | null }>(),
  { currentStep: 1, taskCode: null }
)

const steps = ['上传文件', '字段映射', '数据校验', '自动分析', '完成']

const overview = ref<ImportOverview | null>(null)
const spec = ref<ImportSpec | null>(null)
const recognition = ref<FieldRecognition | null>(null)
const errorMessage = ref('')
const specError = ref('')

const weekTotal = computed(() =>
  (overview.value?.weekCompletedCount ?? 0)
  + (overview.value?.weekAnalyzingCount ?? 0)
  + (overview.value?.weekPendingCount ?? 0)
)

const durationText = computed(() => {
  const duration = overview.value?.analysisDurationMs
  return duration === null || duration === undefined ? '—' : `${(duration / 1000).toFixed(1)} 秒`
})

const recognitionRates = computed(() => {
  const data = recognition.value
  if (!data) {
    return []
  }
  return [
    { testId: 'recognition-job-name', label: '岗位名称识别', value: data.jobNameRecognitionRate },
    { testId: 'recognition-skill', label: '技能实体抽取', value: data.skillExtractionRate },
    { testId: 'recognition-city', label: '城市标准化', value: data.cityStandardizationRate }
  ]
})

onMounted(load)

async function load(): Promise<void> {
  errorMessage.value = ''
  specError.value = ''
  try {
    const [overviewData, specData] = await Promise.all([fetchImportOverview(), fetchImportSpec()])
    overview.value = overviewData
    spec.value = specData
  } catch (error) {
    errorMessage.value = messageOf(error)
  }
}

async function onShowRecognition(): Promise<void> {
  if (recognition.value) {
    return
  }
  specError.value = ''
  try {
    recognition.value = await fetchFieldRecognition()
  } catch (error) {
    specError.value = messageOf(error)
  }
}

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '加载导入信息失败，请稍后重试'
}
</script>
