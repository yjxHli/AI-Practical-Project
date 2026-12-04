import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  correctTagMapping,
  fetchSkillTags,
  fetchTagVersions,
  fetchUnmappedTags
} from '../../api/skillTags'
import { useAuthStore } from '../../stores/auth'
import TagMappingPanel from './TagMappingPanel.vue'

/**
 * T145：标签映射校正 UI 测试（未映射显式列表、校正交互、校正记录展示）。
 * 依据：spec.md#REQ-08、AC-10、INV-03；plan.md#3.2 /api/v1/skill-tags/unmapped、/mappings/correct。
 */

vi.mock('../../api/skillTags', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/skillTags')>()
  return {
    ...actual,
    fetchUnmappedTags: vi.fn(),
    correctTagMapping: vi.fn(),
    fetchSkillTags: vi.fn(),
    fetchTagVersions: vi.fn()
  }
})

const unmappedMock = vi.mocked(fetchUnmappedTags)
const correctMock = vi.mocked(correctTagMapping)
const tagsMock = vi.mocked(fetchSkillTags)
const versionsMock = vi.mocked(fetchTagVersions)

const UNMAPPED = [
  {
    jobTagId: 101,
    jobId: 9001,
    tagName: 'K8s',
    tagType: '工具',
    tagSource: 'EXTRACTED',
    mapStatus: 'UNMAPPED'
  },
  {
    jobTagId: 102,
    jobId: 9002,
    tagName: 'Spring Cloud',
    tagType: '技能',
    tagSource: 'IMPORTED',
    mapStatus: 'UNMAPPED'
  }
]

const STANDARD_TAGS = {
  records: [
    { id: 1, tagCode: 'TAG-K8S', tagName: 'Kubernetes', tagType: '工具', category: '云原生', relatedJobCount: 5, heatIndex: 60, yoy: 1, status: 'ACTIVE' },
    { id: 2, tagCode: 'TAG-JAVA', tagName: 'Java', tagType: '技能', category: '后端', relatedJobCount: 30, heatIndex: 90, yoy: 2, status: 'ACTIVE' }
  ],
  total: 2
}

const VERSIONS = [
  {
    id: 300,
    changeType: '修改',
    mergedFromTagId: null,
    mergedToTagId: null,
    payload: { jobTagId: 101, standardTagId: 1 },
    operator: '42',
    createdAt: '2026-11-29 11:00:00'
  }
]

async function mountPanel(permissions: string[] = ['标签维护']) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role: '数据分析员', permissions, dataScope: '全系统', city: '南京' }
  auth.token = 'jwt-token'
  unmappedMock.mockResolvedValue(UNMAPPED)
  tagsMock.mockResolvedValue(STANDARD_TAGS)
  const wrapper = mount(TagMappingPanel, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

describe('TagMappingPanel 标签映射校正', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-10 未映射标签显式列表：展示标签原文、类型、来源与“未映射”状态', async () => {
    const wrapper = await mountPanel()

    const row = wrapper.get('[data-testid="mapping-row-101"]')
    expect(row.text()).toContain('101')
    expect(row.text()).toContain('K8s')
    expect(row.text()).toContain('工具')
    expect(row.text()).toContain('EXTRACTED')
    expect(row.text()).toContain('未映射')
    expect(wrapper.get('[data-testid="mapping-row-102"]').text()).toContain('Spring Cloud')
  })

  it('AC-10 校正交互：选择标准标签后校正结果生效（结果为准）', async () => {
    correctMock.mockResolvedValue(undefined)
    versionsMock.mockResolvedValue(VERSIONS)
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="mapping-select-101"]').setValue('1')
    await wrapper.get('[data-testid="mapping-correct-101"]').trigger('click')
    await flushPromises()

    expect(correctMock).toHaveBeenCalledWith({ tagId: 101, standardTagId: 1 })
    expect(wrapper.get('[data-testid="mapping-message"]').text()).toContain('校正结果已生效')
    expect(unmappedMock).toHaveBeenCalledTimes(2)
  })

  it('AC-10 校正记录展示：校正成功后展示保留的校正记录', async () => {
    correctMock.mockResolvedValue(undefined)
    versionsMock.mockResolvedValue(VERSIONS)
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="mapping-select-101"]').setValue('1')
    await wrapper.get('[data-testid="mapping-correct-101"]').trigger('click')
    await flushPromises()

    expect(versionsMock).toHaveBeenCalledWith(1)
    const record = wrapper.get('[data-testid="mapping-record-300"]')
    expect(record.text()).toContain('修改')
    expect(record.text()).toContain('42')
    expect(record.text()).toContain('2026-11-29')
  })

  it('AC-10 未选择标准标签：显式提示且不发起校正请求', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="mapping-correct-101"]').trigger('click')
    await flushPromises()

    expect(correctMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="mapping-message"]').text()).toContain('请选择标准标签')
  })

  it('AC-10 校正失败：显式展示错误信息（不静默失败）', async () => {
    const { ApiError } = await import('../../types/api')
    correctMock.mockRejectedValue(new ApiError('NOT_FOUND', '标准技能标签不存在: 9', 404))
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="mapping-select-101"]').setValue('1')
    await wrapper.get('[data-testid="mapping-correct-101"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="mapping-message"]').text()).toContain('标准技能标签不存在')
  })

  it('REQ-08 无“标签维护”权限点：不展示映射校正功能区且不请求数据', async () => {
    const wrapper = await mountPanel([])

    expect(wrapper.find('[data-testid="mapping-panel"]').exists()).toBe(false)
    expect(unmappedMock).not.toHaveBeenCalled()
    expect(tagsMock).not.toHaveBeenCalled()
  })
})
