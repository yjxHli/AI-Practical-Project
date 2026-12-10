import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import { defineComponent, h } from 'vue'
import ImportView from './ImportView.vue'

/**
 * 导入页五步流程编排测试（上传→字段映射→校验入库→分析→完成）。
 * 依据：spec.md#REQ-03/04/05/06、AC-04；plan.md#3.3 页面-接口联动。
 */

const TASK = {
  id: 7,
  taskCode: 'IMP-20261127-001',
  fileName: 'jobs.xlsx',
  fileSizeBytes: 25,
  totalRecords: 2,
  status: 'PENDING',
  companyIndustries: []
}

const ChunkUploaderStub = defineComponent({
  emits: ['completed'],
  setup(_, { emit }) {
    return () => h('button', {
      'data-testid': 'stub-uploader',
      onClick: () => emit('completed', TASK)
    }, '上传完成')
  }
})

const MappingPanelStub = defineComponent({
  props: { taskId: { type: Number, required: true } },
  emits: ['confirmed', 'abandoned'],
  setup(props, { emit }) {
    return () => h('div', [
      h('span', { 'data-testid': 'stub-mapping-task' }, String(props.taskId)),
      h('button', {
        'data-testid': 'stub-mapping-confirm',
        onClick: () => emit('confirmed', TASK)
      }, '确认映射'),
      h('button', {
        'data-testid': 'stub-mapping-abandon',
        onClick: () => emit('abandoned')
      }, '放弃匹配')
    ])
  }
})

const StepValidatePanelStub = defineComponent({
  props: { taskId: { type: Number, required: true } },
  emits: ['to-analysis'],
  setup(props, { emit }) {
    return () => h('div', { 'data-testid': 'step-validate' }, [
      h('span', { 'data-testid': 'stub-validate-task' }, String(props.taskId)),
      h('button', {
        'data-testid': 'to-analysis',
        onClick: () => emit('to-analysis')
      }, '进入自动分析')
    ])
  }
})

const StepAnalysisPanelStub = defineComponent({
  props: { taskId: { type: Number, required: true } },
  emits: ['to-result'],
  setup(props, { emit }) {
    return () => h('div', { 'data-testid': 'step-analysis' }, [
      h('span', { 'data-testid': 'stub-analysis-task' }, String(props.taskId)),
      h('button', {
        'data-testid': 'to-result',
        onClick: () => emit('to-result')
      }, '查看导入结果')
    ])
  }
})

const StepCompletePanelStub = defineComponent({
  props: { taskId: { type: Number, required: true } },
  emits: ['restart'],
  setup(props, { emit }) {
    return () => h('div', { 'data-testid': 'step-complete' }, [
      h('span', { 'data-testid': 'stub-result' }, `结果 ${props.taskId}`),
      h('button', {
        'data-testid': 'restart-import',
        onClick: () => emit('restart')
      }, '继续导入')
    ])
  }
})

const ImportOverviewStub = defineComponent({
  setup(_, { slots }) {
    return () => h('div', { 'data-testid': 'stub-overview' }, [
      slots.wizard?.(),
      slots.side?.()
    ])
  }
})

const TaskListStub = defineComponent({
  emits: ['view-result', 'resume-mapping'],
  setup(_, { emit }) {
    return () => h('div', [
      h('button', {
        'data-testid': 'stub-view-result',
        onClick: () => emit('view-result', 42, 'IMP-42')
      }, '查看结果'),
      h('button', {
        'data-testid': 'stub-view-result-analyzing',
        onClick: () => emit('view-result', 44, 'IMP-44')
      }, '查看分析进度'),
      h('button', {
        'data-testid': 'stub-resume-mapping',
        onClick: () => emit('resume-mapping', 43)
      }, '继续确认映射')
    ])
  }
})

function mountView() {
  return mount(ImportView, {
    global: {
      stubs: {
        ImportOverview: ImportOverviewStub,
        ChunkUploader: ChunkUploaderStub,
        MappingPanel: MappingPanelStub,
        TaskList: TaskListStub,
        StepValidatePanel: StepValidatePanelStub,
        StepAnalysisPanel: StepAnalysisPanelStub,
        StepCompletePanel: StepCompletePanelStub,
        QualityRules: true
      }
    }
  })
}

describe('ImportView 五步流程', () => {
  it('初始步骤为上传，上传完成进入字段映射并携带任务主键', async () => {
    const wrapper = mountView()

    expect(wrapper.find('[data-testid="step-upload"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="step-mapping"]').exists()).toBe(false)

    await wrapper.get('[data-testid="stub-uploader"]').trigger('click')

    expect(wrapper.find('[data-testid="step-upload"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="step-mapping"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="stub-mapping-task"]').text()).toBe('7')
  })

  it('确认映射进入校验入库，随后可进入分析并查看结果', async () => {
    const wrapper = mountView()

    await wrapper.get('[data-testid="stub-uploader"]').trigger('click')
    await wrapper.get('[data-testid="stub-mapping-confirm"]').trigger('click')

    expect(wrapper.find('[data-testid="step-validate"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="stub-validate-task"]').text()).toBe('7')

    await wrapper.get('[data-testid="to-analysis"]').trigger('click')
    expect(wrapper.find('[data-testid="step-analysis"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="stub-analysis-task"]').text()).toBe('7')

    await wrapper.get('[data-testid="to-result"]').trigger('click')
    expect(wrapper.find('[data-testid="step-complete"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="stub-result"]').text()).toBe('结果 7')
  })

  it('任务列表查看结果统一进入分析详情，切换任务会刷新对应任务', async () => {
    const wrapper = mountView()

    await wrapper.get('[data-testid="stub-view-result"]').trigger('click')
    expect(wrapper.find('[data-testid="step-analysis"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="stub-analysis-task"]').text()).toBe('42')

    await wrapper.get('[data-testid="stub-view-result-analyzing"]').trigger('click')
    expect(wrapper.find('[data-testid="step-analysis"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="stub-analysis-task"]').text()).toBe('44')

    await wrapper.get('[data-testid="stub-resume-mapping"]').trigger('click')
    expect(wrapper.find('[data-testid="step-mapping"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="stub-mapping-task"]').text()).toBe('43')
  })

  it('放弃匹配终止导入并回到上传步骤', async () => {
    const wrapper = mountView()

    await wrapper.get('[data-testid="stub-uploader"]').trigger('click')
    await wrapper.get('[data-testid="stub-mapping-abandon"]').trigger('click')

    expect(wrapper.find('[data-testid="step-upload"]').exists()).toBe(true)
  })
})
