import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  acceptPendingItem,
  createSkillTag,
  fetchPendingItems,
  fetchSkillTags,
  fetchTagOverview,
  fetchTagVersions,
  mergeSkillTags,
  updateSkillTag
} from '../../api/skillTags'
import { useAuthStore } from '../../stores/auth'
import TagAdminPanel from './TagAdminPanel.vue'

/**
 * T143：标签体系维护 UI 测试（系统管理页功能区）。
 * 依据：spec.md#REQ-07、AC-08、AC-67；plan.md#3.1 /admin 技能标签体系维护。
 */

vi.mock('../../api/skillTags', () => ({
  fetchSkillTags: vi.fn(),
  createSkillTag: vi.fn(),
  updateSkillTag: vi.fn(),
  mergeSkillTags: vi.fn(),
  fetchPendingItems: vi.fn(),
  acceptPendingItem: vi.fn(),
  fetchTagOverview: vi.fn(),
  fetchTagVersions: vi.fn()
}))

const fetchTagsMock = vi.mocked(fetchSkillTags)
const createMock = vi.mocked(createSkillTag)
const updateMock = vi.mocked(updateSkillTag)
const mergeMock = vi.mocked(mergeSkillTags)
const pendingMock = vi.mocked(fetchPendingItems)
const acceptMock = vi.mocked(acceptPendingItem)
const overviewMock = vi.mocked(fetchTagOverview)
const versionsMock = vi.mocked(fetchTagVersions)

const TAGS = [
  {
    id: 1,
    tagCode: 'TAG-LLM',
    tagName: '大模型',
    tagType: '工具',
    category: 'AI',
    relatedJobCount: 12,
    heatIndex: 88.5,
    yoy: 10.2,
    status: 'ACTIVE'
  },
  {
    id: 2,
    tagCode: 'TAG-AGENT',
    tagName: 'Agent',
    tagType: '工具',
    category: 'AI',
    relatedJobCount: 8,
    heatIndex: 80.0,
    yoy: 5.0,
    status: 'ACTIVE'
  },
  {
    id: 3,
    tagCode: 'TAG-JAVA',
    tagName: 'Java',
    tagType: '技能',
    category: '后端',
    relatedJobCount: 30,
    heatIndex: 95.0,
    yoy: -2.0,
    status: 'INACTIVE'
  }
]

const PENDING_ITEMS = [
  {
    id: 10,
    itemType: 'SYNONYM_MERGE',
    keepTagId: 1,
    mergedTagIds: [2],
    lowHeatTagIds: null,
    itemStatus: 'PENDING',
    keepTagName: '大模型',
    mergedTagNames: ['LLM'],
    lowHeatTagNames: null
  },
  {
    id: 11,
    itemType: 'LOW_HEAT_CLEAN',
    keepTagId: null,
    mergedTagIds: null,
    lowHeatTagIds: [20, 21],
    itemStatus: 'PENDING',
    keepTagName: null,
    mergedTagNames: null,
    lowHeatTagNames: ['低代码', '边缘计算']
  }
]

const OVERVIEW = {
  totalTags: 3,
  categories: [
    { category: 'AI', tagCount: 2, ratio: 66.7 },
    { category: '后端', tagCount: 1, ratio: 33.3 }
  ]
}

const VERSIONS = [
  {
    id: 100,
    changeType: '合并',
    mergedFromTagId: 2,
    mergedToTagId: 1,
    payload: {},
    operator: '42',
    createdAt: '2026-11-29 10:00:00'
  }
]

async function mountPanel(permissions: string[] = ['标签维护']) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role: '数据分析员', permissions, dataScope: '全系统', city: '南京' }
  auth.token = 'jwt-token'
  fetchTagsMock.mockResolvedValue({ records: TAGS, total: TAGS.length })
  pendingMock.mockResolvedValue(PENDING_ITEMS)
  overviewMock.mockResolvedValue(OVERVIEW)
  versionsMock.mockResolvedValue(VERSIONS)
  const wrapper = mount(TagAdminPanel, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

describe('TagAdminPanel 标签体系维护', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-08 标签列表：按名称/编码搜索并按分类/状态筛选，展示统计列', async () => {
    const wrapper = await mountPanel()

    const row = wrapper.get('[data-testid="tag-row-1"]')
    expect(row.text()).toContain('TAG-LLM')
    expect(row.text()).toContain('大模型')
    expect(row.text()).toContain('工具')
    expect(row.text()).toContain('AI')
    expect(row.text()).toContain('12')
    expect(row.text()).toContain('88.5')
    expect(row.text()).toContain('10.2')
    expect(row.text()).toContain('启用')

    await wrapper.get('[data-testid="tag-search-keyword"]').setValue('大模型')
    await wrapper.get('[data-testid="tag-filter-category"]').setValue('AI')
    await wrapper.get('[data-testid="tag-filter-status"]').setValue('ACTIVE')
    await wrapper.get('[data-testid="tag-search"]').trigger('click')
    await flushPromises()

    expect(fetchTagsMock).toHaveBeenLastCalledWith({
      keyword: '大模型',
      category: 'AI',
      status: 'ACTIVE',
      page: 1,
      pageSize: 10
    })
  })

  it('AC-08 新增“工具”类标签：保存即生效并可被检索（无审核流程）', async () => {
    createMock.mockResolvedValue({ ...TAGS[0], id: 4, tagCode: 'TAG-NEW', tagName: 'Docker' })
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="tag-create"]').trigger('click')
    await wrapper.get('[data-testid="tag-form-code"]').setValue('TAG-NEW')
    await wrapper.get('[data-testid="tag-form-name"]').setValue('Docker')
    await wrapper.get('[data-testid="tag-form-type"]').setValue('工具')
    await wrapper.get('[data-testid="tag-form-category"]').setValue('DevOps')
    await wrapper.get('[data-testid="tag-form-status"]').setValue('ACTIVE')
    await wrapper.get('[data-testid="tag-save"]').trigger('click')
    await flushPromises()

    expect(createMock).toHaveBeenCalledWith({
      tagCode: 'TAG-NEW',
      tagName: 'Docker',
      tagType: '工具',
      category: 'DevOps',
      status: 'ACTIVE'
    })
    const message = wrapper.get('[data-testid="tag-message"]').text()
    expect(message).toContain('已保存')
    expect(message).toContain('即刻生效')
    expect(fetchTagsMock).toHaveBeenCalledTimes(2)
  })

  it('AC-08 修改标签：名称与启用/停用状态保存即生效', async () => {
    updateMock.mockResolvedValue({ ...TAGS[0], tagName: '大语言模型', status: 'INACTIVE' })
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="tag-edit-1"]').trigger('click')
    await wrapper.get('[data-testid="tag-form-name"]').setValue('大语言模型')
    await wrapper.get('[data-testid="tag-form-status"]').setValue('INACTIVE')
    await wrapper.get('[data-testid="tag-save"]').trigger('click')
    await flushPromises()

    expect(updateMock).toHaveBeenCalledWith(1, {
      tagCode: 'TAG-LLM',
      tagName: '大语言模型',
      tagType: '工具',
      category: 'AI',
      status: 'INACTIVE'
    })
    expect(wrapper.get('[data-testid="tag-message"]').text()).toContain('已保存')
  })

  it('AC-67 合并标签必须显式指定保留标签：未指定时不发起合并', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="tag-select-1"]').setValue(true)
    await wrapper.get('[data-testid="tag-select-2"]').setValue(true)
    await wrapper.get('[data-testid="tag-merge-confirm"]').trigger('click')
    await flushPromises()

    expect(mergeMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="tag-message"]').text()).toContain('请指定保留标签')
  })

  it('AC-67 合并标签：指定保留标签后执行合并并记录版本', async () => {
    mergeMock.mockResolvedValue({ keepTagId: 1, mergedTagIds: [2], affectedMappingCount: 3 })
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="tag-select-1"]').setValue(true)
    await wrapper.get('[data-testid="tag-select-2"]').setValue(true)
    await wrapper.get('[data-testid="tag-merge-keep"]').setValue('1')
    await wrapper.get('[data-testid="tag-merge-confirm"]').trigger('click')
    await flushPromises()

    expect(mergeMock).toHaveBeenCalledWith({ keepTagId: 1, mergedTagIds: [2] })
    const message = wrapper.get('[data-testid="tag-message"]').text()
    expect(message).toContain('合并成功')
    expect(message).toContain('3')

    await wrapper.get('[data-testid="tag-versions-1"]').trigger('click')
    await flushPromises()

    expect(versionsMock).toHaveBeenCalledWith(1)
    const versionRow = wrapper.get('[data-testid="tag-version-100"]')
    expect(versionRow.text()).toContain('合并')
    expect(versionRow.text()).toContain('42')
    expect(versionRow.text()).toContain('2026-11-29')
  })

  it('AC-67 待处理事项：同义词合并建议可采纳、低热度清理提醒可见', async () => {
    acceptMock.mockResolvedValue({ keepTagId: 1, mergedTagIds: [2], affectedMappingCount: 3 })
    const wrapper = await mountPanel()

    expect(wrapper.get('[data-testid="tag-pending-10"]').text()).toContain('同义词合并建议')
    expect(wrapper.get('[data-testid="tag-pending-10"]').text()).toContain('大模型')
    const lowHeat = wrapper.get('[data-testid="tag-pending-11"]')
    expect(lowHeat.text()).toContain('低热度清理提醒')
    expect(lowHeat.text()).toContain('低代码')
    expect(lowHeat.text()).toContain('边缘计算')

    await wrapper.get('[data-testid="tag-pending-accept-10"]').trigger('click')
    await flushPromises()

    expect(acceptMock).toHaveBeenCalledWith(10, 1)
    expect(pendingMock).toHaveBeenCalledTimes(2)
  })

  it('REQ-07 标签体系概览：展示标签总数与各分类项数占比', async () => {
    const wrapper = await mountPanel()

    const overview = wrapper.get('[data-testid="tag-overview"]')
    expect(overview.text()).toContain('3')
    expect(overview.text()).toContain('AI')
    expect(overview.text()).toContain('2')
    expect(overview.text()).toContain('66.7')
  })

  it('REQ-07 无“标签维护”权限点：不展示功能区且不请求数据', async () => {
    const wrapper = await mountPanel([])

    expect(wrapper.find('[data-testid="tag-admin-panel"]').exists()).toBe(false)
    expect(fetchTagsMock).not.toHaveBeenCalled()
    expect(pendingMock).not.toHaveBeenCalled()
    expect(overviewMock).not.toHaveBeenCalled()
  })
})
