import { flushPromises, mount } from '@vue/test-utils'
import { describe, expect, it, vi, beforeEach } from 'vitest'
import { fetchAccountOverview } from '../../api/accounts'
import { fetchPermissionMatrix } from '../../api/permission'
import PermissionMatrix from './PermissionMatrix.vue'

/**
 * T051：权限矩阵只读视图与账号概览测试。
 * 依据：spec.md#REQ-63、AC-75、REQ-64、AC-76；plan.md#3.2 /admin/permission-matrix、/admin/accounts/overview。
 */

vi.mock('../../api/permission', () => ({
  fetchPermissionMatrix: vi.fn()
}))

vi.mock('../../api/accounts', () => ({
  fetchAccountOverview: vi.fn()
}))

const matrixMock = vi.mocked(fetchPermissionMatrix)
const overviewMock = vi.mocked(fetchAccountOverview)

const ROLES = [
  { code: 'SYS_ADMIN', name: '系统管理员' },
  { code: 'SEC_ADMIN', name: '安全管理员' },
  { code: 'AUDITOR', name: '审计员' },
  { code: 'MAJOR_LEADER', name: '专业负责人' },
  { code: 'TEACHER', name: '教师' },
  { code: 'DATA_ANALYST', name: '数据分析员' }
]

const PERMISSIONS: Array<{ code: string; label: string; grants: boolean[] }> = [
  { code: 'ACCOUNT_MANAGE', label: '账号管理', grants: [true, false, false, false, false, false] },
  { code: 'PARAM_CONFIG', label: '参数配置', grants: [true, false, false, false, false, false] },
  { code: 'TASK_SCHEDULE', label: '任务调度', grants: [true, false, false, false, false, false] },
  { code: 'BACKUP_RESTORE', label: '备份恢复', grants: [true, false, false, false, false, false] },
  { code: 'MODEL_CONFIG', label: '模型配置', grants: [true, false, false, false, false, false] },
  { code: 'DATA_IMPORT', label: '数据导入', grants: [true, false, false, false, false, true] },
  { code: 'DATA_QUALITY', label: '数据质量管理', grants: [false, false, false, false, false, true] },
  { code: 'TAG_MAINTAIN', label: '标签维护', grants: [false, false, false, false, false, true] },
  { code: 'TAG_CORRECT', label: '标签校正', grants: [false, false, false, false, false, true] },
  { code: 'SUGGESTION_REVIEW', label: '建议审阅确认', grants: [false, false, false, true, false, false] },
  { code: 'RESOURCE_DOWNLOAD', label: '资源下载', grants: [false, false, false, false, true, false] },
  { code: 'REPORT_COMPILE', label: '报告编制', grants: [false, false, false, false, false, true] },
  { code: 'REPORT_REVIEW', label: '报告审阅', grants: [false, false, false, true, false, false] },
  { code: 'EXPERT_OPINION', label: '评审意见', grants: [false, false, false, true, false, false] },
  { code: 'AUDIT_VIEW', label: '审计查看', grants: [true, false, true, false, false, false] },
  { code: 'AUDIT_EXPORT', label: '审计导出', grants: [false, false, true, false, false, false] },
  { code: 'KEY_OPERATION_APPROVAL', label: '关键操作复核', grants: [true, true, false, false, false, false] }
]

const OVERVIEW = {
  totalAccounts: 42,
  onlineToday: 7,
  roleDistribution: [
    { roleCode: 'SYS_ADMIN', roleName: '系统管理员', count: 3 },
    { roleCode: 'SEC_ADMIN', roleName: '安全管理员', count: 2 },
    { roleCode: 'AUDITOR', roleName: '审计员', count: 4 },
    { roleCode: 'MAJOR_LEADER', roleName: '专业负责人', count: 5 },
    { roleCode: 'TEACHER', roleName: '教师', count: 18 },
    { roleCode: 'DATA_ANALYST', roleName: '数据分析员', count: 10 }
  ],
  recentLogins: [{ id: 1, name: '张三', accountName: 'zhangsan', lastLoginAt: '2026-11-26T09:00:00' }]
}

async function mountMatrix() {
  matrixMock.mockResolvedValue({ roles: ROLES, permissions: PERMISSIONS })
  overviewMock.mockResolvedValue(OVERVIEW)
  const wrapper = mount(PermissionMatrix)
  await flushPromises()
  return { wrapper }
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('PermissionMatrix', () => {
  it('AC-75 渲染 17 项权限点 × 六类角色，且为只读视图（无编辑控件）', async () => {
    const { wrapper } = await mountMatrix()

    expect(matrixMock).toHaveBeenCalledOnce()
    expect(overviewMock).toHaveBeenCalledOnce()
    expect(wrapper.findAll('[data-testid^="permission-row-"]')).toHaveLength(17)
    ROLES.forEach((role) => expect(wrapper.text()).toContain(role.name))
    expect(wrapper.get('[data-testid="permission-matrix"]').findAll('input, select, textarea, button')).toHaveLength(0)
  })

  it('AC-75 授权勾选与后端矩阵一致（含教师不可见账号管理、数据分析员可数据导入、审计员可审计查看）', async () => {
    const { wrapper } = await mountMatrix()

    expect(wrapper.get('[data-testid="grant-ACCOUNT_MANAGE-SYS_ADMIN"]').text()).toContain('✓')
    expect(wrapper.get('[data-testid="grant-ACCOUNT_MANAGE-TEACHER"]').text()).toContain('—')
    expect(wrapper.get('[data-testid="grant-DATA_IMPORT-DATA_ANALYST"]').text()).toContain('✓')
    expect(wrapper.get('[data-testid="grant-AUDIT_VIEW-AUDITOR"]').text()).toContain('✓')
    expect(wrapper.get('[data-testid="grant-AUDIT_VIEW-DATA_ANALYST"]').text()).toContain('—')
  })

  it('AC-75 任务调度、备份恢复为占位权限点：保留于矩阵且标注本期无功能入口', async () => {
    const { wrapper } = await mountMatrix()

    expect(wrapper.get('[data-testid="permission-row-TASK_SCHEDULE"]').text()).toContain('任务调度')
    expect(wrapper.get('[data-testid="permission-row-BACKUP_RESTORE"]').text()).toContain('备份恢复')
    expect(wrapper.get('[data-testid="placeholder-note"]').text()).toContain('无功能入口')
  })

  it('AC-76 账号概览卡展示账号总数、今日在线与角色分布（分布合计=总数）', async () => {
    const { wrapper } = await mountMatrix()

    expect(wrapper.get('[data-testid="overview-total"]').text()).toContain('42')
    expect(wrapper.get('[data-testid="overview-online"]').text()).toContain('7')
    const distribution = wrapper.get('[data-testid="role-distribution"]').text()
    expect(distribution).toContain('数据分析员')
    expect(distribution).toContain('18')
    const sum = OVERVIEW.roleDistribution.reduce((acc, item) => acc + item.count, 0)
    expect(sum).toBe(OVERVIEW.totalAccounts)
  })
})
