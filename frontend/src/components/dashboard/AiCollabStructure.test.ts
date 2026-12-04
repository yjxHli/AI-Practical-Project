import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import type { AiCollabCard } from '../../api/dashboard'
import AiCollabStructure from './AiCollabStructure.vue'

/**
 * 看板 AI 协同岗位结构环形图测试（REQ-30、AC-72）。
 * 展示总占比、子类内部结构、同比 PP；总占比不可计算时不绘制扇区并显式提示。
 */
const DATA: AiCollabCard = {
  totalRatioPercent: 34.7,
  subtypes: [
    { aiCollabType: 'AI_APP_DEV', label: 'AI 应用开发', ratioPercent: 20.0 },
    { aiCollabType: 'AI_TEST_OPS', label: 'AI 测试运维', ratioPercent: 14.7 }
  ],
  yoyPp: { computable: true, pp: 6.2 },
  dataScopeLabel: '去重职位数'
}

describe('AiCollabStructure', () => {
  it('加载态与空态显式占位', () => {
    const loading = mount(AiCollabStructure, { props: { loading: true } })
    expect(loading.get('[data-testid="ai-collab-loading"]').exists()).toBe(true)

    const empty = mount(AiCollabStructure, { props: { data: null, empty: true } })
    expect(empty.get('[data-testid="ai-collab-empty"]').text()).toContain('暂无数据')
  })

  it('展示总占比、内部细分扇区、子类占比与同比 PP', () => {
    const wrapper = mount(AiCollabStructure, { props: { data: DATA } })

    expect(wrapper.get('[data-testid="ai-collab-structure-total"]').text()).toBe('34.7%')
    expect(wrapper.get('[data-testid="ai-collab-structure-yoy"]').text()).toContain('+6.2 PP')
    expect(wrapper.findAll('[data-testid="ai-collab-segment"]')).toHaveLength(2)
    const ratios = wrapper.findAll('[data-testid="ai-collab-subtype-ratio"]').map((item) => item.text())
    expect(ratios).toEqual(['20.0%', '14.7%'])
    expect(wrapper.text()).toContain('AI 应用开发')
    expect(wrapper.text()).toContain('去重职位数')
  })

  it('总占比不可计算时不绘制扇区，显式展示无法计算', () => {
    const wrapper = mount(AiCollabStructure, {
      props: {
        data: {
          totalRatioPercent: null,
          subtypes: [{ aiCollabType: 'AI_APP_DEV', label: 'AI 应用开发', ratioPercent: null }],
          yoyPp: { computable: false, pp: null },
          dataScopeLabel: '去重职位数'
        }
      }
    })

    expect(wrapper.get('[data-testid="ai-collab-structure-total"]').text()).toBe('无法计算')
    expect(wrapper.get('[data-testid="ai-collab-structure-yoy"]').text()).toContain('无法计算')
    expect(wrapper.findAll('[data-testid="ai-collab-segment"]')).toHaveLength(0)
  })
})
