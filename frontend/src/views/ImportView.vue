<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">数据运营</span>
          <span>文件接入 → 字段映射 → 自动分析 → 进入看板</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">数据导入与分析</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          上传招聘或产业数据文件，系统自动识别字段并完成岗位标准化、技能抽取、热度计算与趋势分析。
        </p>
      </div>
      <div class="flex items-center gap-2">
        <button
          class="flex h-8 items-center gap-1.5 rounded-md bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d]"
          type="button"
          data-testid="new-import"
          @click="reset"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-cloud-upload-linear" /></svg>
          新建导入
        </button>
      </div>
    </section>

    <ImportOverview :current-step="currentStep" :task-code="taskCode">
      <template #wizard>
        <section v-if="currentStep === 1" data-testid="step-upload">
          <ChunkUploader @completed="onUploaded" />
        </section>

        <section v-else-if="currentStep === 2 && taskId !== null" data-testid="step-mapping">
          <MappingPanel
            :key="taskId"
            :task-id="taskId"
            @confirmed="onMappingConfirmed"
            @abandoned="onAbandoned"
          />
        </section>

        <StepValidatePanel
          v-else-if="currentStep === 3 && taskId !== null"
          :key="taskId"
          :task-id="taskId"
          @to-analysis="currentStep = 4"
        />

        <StepAnalysisPanel
          v-else-if="currentStep === 4 && taskId !== null"
          :key="taskId"
          :task-id="taskId"
          @to-result="currentStep = 5"
        />

        <StepCompletePanel
          v-else-if="currentStep === 5 && taskId !== null"
          :key="taskId"
          :task-id="taskId"
          @restart="reset"
        />
      </template>

      <template #side>
        <TaskList @view-result="openResult" @resume-mapping="resumeMapping" />
      </template>
    </ImportOverview>

    <div class="mt-4">
      <QualityRules />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import type { ImportTaskResult } from '../api/imports'
import ChunkUploader from '../components/ChunkUploader.vue'
import ImportOverview from './import/ImportOverview.vue'
import MappingPanel from './import/MappingPanel.vue'
import QualityRules from './import/QualityRules.vue'
import StepAnalysisPanel from './import/StepAnalysisPanel.vue'
import StepCompletePanel from './import/StepCompletePanel.vue'
import StepValidatePanel from './import/StepValidatePanel.vue'
import TaskList from './import/TaskList.vue'

/**
 * 导入页五步流程编排：上传文件 → 字段映射 → 数据校验（手动触发）→ 自动分析 → 完成。
 * 视觉对齐原型 `data-page="import"`：max-w-1560 + 8/4 栅格 + 五步流程。
 * Implements: spec.md#REQ-03/04/05/06、AC-04、AC-05、AC-55、AC-56、AC-80；plan.md#3.3。
 */

const currentStep = ref(1)
const taskId = ref<number | null>(null)
const taskCode = ref<string | null>(null)

function onUploaded(task: ImportTaskResult): void {
  taskId.value = task.id
  taskCode.value = task.taskCode
  currentStep.value = 2
}

function onMappingConfirmed(task: ImportTaskResult): void {
  taskId.value = task.id
  taskCode.value = task.taskCode
  currentStep.value = 3
}

/** 查看任务：统一进入该任务的分析详情页，已完成任务也可在此查看分析与导入结果。 */
function openResult(id: number, code: string): void {
  taskId.value = id
  taskCode.value = code
  currentStep.value = 4
}

/** 继续确认待处理任务的字段映射。 */
function resumeMapping(id: number): void {
  taskId.value = id
  currentStep.value = 2
}

function onAbandoned(): void {
  taskId.value = null
  taskCode.value = null
  currentStep.value = 1
}

function reset(): void {
  taskId.value = null
  taskCode.value = null
  currentStep.value = 1
}
</script>
