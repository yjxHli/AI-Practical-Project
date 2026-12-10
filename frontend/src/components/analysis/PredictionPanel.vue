<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import {
  fetchPrediction,
  type PredictionHorizon,
  type PredictionVO
} from '../../api/prediction'
import { ApiError } from '../../types/api'

/**
 * 需求预测 Tab（分析页第 4 Tab）：下一季度/下一年预测值、趋势方向、增长提示、
 * 回测 MAPE、模型版本与生成时间；区域/行业/岗位族筛选联动；数据不足/模型不可用显式提示。
 * 视觉对齐 prototype.html「需求预测与回测」卡；数据为真实接口，不使用演示固定值。
 * Implements: spec.md#REQ-72、AC-98；plan.md#3.1 /analysis、#3.2 /analysis/prediction。
 */

const props = withDefaults(
  defineProps<{
    region?: string
    industry?: string
    jobFamily?: string
    jobFamilyOptions?: Array<{ value: string; label: string }>
  }>(),
  {
    region: '',
    industry: '',
    jobFamily: '',
    jobFamilyOptions: () => [
      { value: '', label: '全部' },
      { value: 'SOFTWARE_RD', label: '软件研发' },
      { value: 'DATA_AI', label: '数据与 AI' },
      { value: 'TEST_OPS', label: '测试运维' },
      { value: 'PRODUCT_DESIGN', label: '产品设计' }
    ]
  }
)

const filters = reactive({
  region: props.region,
  industry: props.industry,
  jobFamily: props.jobFamily
})
const horizon = ref<PredictionHorizon>('QUARTER')
const result = ref<PredictionVO | null>(null)
const message = ref('')
const loading = ref(false)

/** 与分析页筛选共享：父级应用筛选后同步条件并重新查询（T309）。 */
watch(
  () => [props.region, props.industry, props.jobFamily] as const,
  ([region, industry, jobFamily]) => {
    filters.region = region
    filters.industry = industry
    filters.jobFamily = jobFamily
    void load()
  }
)

onMounted(() => {
  void load()
})

async function load(): Promise<void> {
  loading.value = true
  message.value = ''
  try {
    result.value = await fetchPrediction({
      horizon: horizon.value,
      region: filters.region.trim(),
      industry: filters.industry.trim(),
      jobFamily: filters.jobFamily || undefined
    })
  } catch (error) {
    result.value = null
    message.value = error instanceof ApiError ? error.message : '预测查询失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function switchHorizon(target: PredictionHorizon): void {
  if (horizon.value === target) {
    return
  }
  horizon.value = target
  void load()
}

function trendLabel(direction: string): string {
  if (direction === 'UP') {
    return '升'
  }
  if (direction === 'DOWN') {
    return '降'
  }
  return '平'
}
</script>

<template>
  <section data-testid="prediction-panel">
    <div class="flex flex-wrap items-center justify-between gap-2 rounded-md border border-[#dbe5ef] bg-white px-4 py-3">
      <div class="flex items-center gap-2">
        <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
        <div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">岗位需求预测与回测</h3>
          <p class="mt-0.5 text-[10px] text-[#8b9aa9]">外部大模型预测 + 统计时序回测 · 回测 MAPE 阈值 20%</p>
        </div>
      </div>
      <div class="flex items-center gap-2">
        <div class="flex rounded border border-[#dce5ee] bg-[#f7f9fb] p-0.5">
          <button
            class="rounded px-2 py-1 text-[10px]"
            :class="horizon === 'QUARTER' ? 'bg-white font-medium text-[#1d5c8f] shadow-sm' : 'text-[#7b8b9b]'"
            type="button"
            data-testid="prediction-horizon-quarter"
            @click="switchHorizon('QUARTER')"
          >
            下一季度
          </button>
          <button
            class="rounded px-2 py-1 text-[10px]"
            :class="horizon === 'YEAR' ? 'bg-white font-medium text-[#1d5c8f] shadow-sm' : 'text-[#7b8b9b]'"
            type="button"
            data-testid="prediction-horizon-year"
            @click="switchHorizon('YEAR')"
          >
            下一年
          </button>
        </div>
        <button
          class="h-7 rounded bg-[#0f5b96] px-3 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
          type="button"
          data-testid="prediction-query"
          :disabled="loading"
          @click="load"
        >
          运行预测
        </button>
      </div>
    </div>

    <form class="mt-3 flex flex-wrap items-end gap-2 rounded-md border border-[#dbe5ef] bg-white px-4 py-3" @submit.prevent="load">
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">区域</label>
        <input v-model="filters.region" class="h-7 w-[140px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" placeholder="空=全部" data-testid="prediction-region" />
      </div>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">行业</label>
        <input v-model="filters.industry" class="h-7 w-[140px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" placeholder="空=全部" data-testid="prediction-industry" />
      </div>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">岗位族</label>
        <select v-model="filters.jobFamily" class="h-7 w-[110px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none" data-testid="prediction-job-family">
          <option v-for="option in jobFamilyOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
      </div>
    </form>

    <p v-if="message" class="mt-3 rounded-md border border-[#f0dcb8] bg-[#fffaf1] px-3 py-2 text-[11px] text-[#9c6a22]" data-testid="prediction-message">
      {{ message }}
    </p>

    <div v-if="result" class="mt-4 grid grid-cols-2 gap-3.5 xl:grid-cols-4">
      <div class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">预测 MAPE</span>
          <svg class="ic text-[16px] text-[#b17b2b]" aria-hidden="true"><use href="#i-chart-square-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]" data-testid="prediction-mape">{{ result.mape }}%</div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">回测误差 · 阈值 20%</div>
      </div>
      <div class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">预测月均岗位需求</span>
          <svg class="ic text-[16px] text-[#2e76a7]" aria-hidden="true"><use href="#i-diagram-up-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]" data-testid="prediction-value">{{ result.predictedValue }}</div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">趋势方向 <span data-testid="prediction-trend">{{ trendLabel(result.trendDirection) }}</span></div>
      </div>
      <div class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">目标周期</span>
          <svg class="ic text-[16px] text-[#5f6fb5]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]" data-testid="prediction-target-period">{{ result.targetPeriod }}</div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">模型版本 <span data-testid="prediction-version">{{ result.modelVersion }}</span></div>
      </div>
      <div class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">回测结论</span>
          <svg class="ic text-[16px] text-[#278276]" aria-hidden="true"><use href="#i-shield-check-bold-duotone" /></svg>
        </div>
        <div class="mt-2 text-[12px] font-semibold" :class="result.mapeWithinThreshold ? 'text-[#167f5d]' : 'text-[#b91c1c]'" data-testid="prediction-note">
          {{ result.mapeNote }}
        </div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">生成时间 <span data-testid="prediction-generated-at">{{ result.generatedAt }}</span></div>
      </div>
    </div>

    <div v-if="result" class="mt-4 rounded-md border border-[#dbe5ef] bg-white px-4 py-3">
      <div class="flex items-center gap-2">
        <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
        <h3 class="text-[13px] font-semibold text-[#17344f]">增长提示</h3>
      </div>
      <p class="mt-2 text-[11px] leading-5 text-[#4e667b]" data-testid="prediction-hint">{{ result.growthHint }}</p>
    </div>
  </section>
</template>
