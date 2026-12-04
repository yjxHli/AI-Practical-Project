<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchAccountOverview, type AccountOverviewVO } from '../api/accounts'
import { fetchCollectTasks, type CollectTask } from '../api/collect'
import { usePermission, ROLES } from '../composables/usePermission'
import { useAdminStore } from '../stores/admin'
import { useLabelStore } from '../stores/label'
import { useAuthStore } from '../stores/auth'
import AccountPanel from './admin/AccountPanel.vue'
import ApprovalPanel from './admin/ApprovalPanel.vue'
import AuditPanel from './admin/AuditPanel.vue'
import DataSourcePanel from './admin/DataSourcePanel.vue'
import ModelConfigPanel from './admin/ModelConfigPanel.vue'
import ParamPanel from './admin/ParamPanel.vue'
import PermissionMatrix from './admin/PermissionMatrix.vue'
import TagAdminPanel from './admin/TagAdminPanel.vue'
import TagMappingPanel from './admin/TagMappingPanel.vue'

/**
 * 系统管理页：顶部概览卡 + 分区标签页（账号与角色/技能标签体系/数据源配置/AI 大模型配置/参数配置）。
 * 操作日志作为页头快捷入口；功能区按权限点显隐；AI 模型配置为系统管理员专属。
 * Implements: plan.md#3.1 /admin 功能区级可见性；spec.md#REQ-63、AC-75、REQ-67、AC-69、REQ-75。
 */

const { can } = usePermission()
const auth = useAuthStore()
const admin = useAdminStore()
const label = useLabelStore()
const isSystemAdmin = computed(() => auth.user?.role === ROLES.SYS_ADMIN)

const accountPanelRef = ref<InstanceType<typeof AccountPanel> | null>(null)
const overview = ref<AccountOverviewVO | null>(null)

/** 数据源概览：采集任务（文件拉取）清单；API/爬虫接入本期不实现。 */
const collectTasks = ref<CollectTask[]>([])
const collectError = ref('')

const tabs = computed(() =>
  [
    { key: 'accounts', label: '账号与角色', visible: can('账号管理') },
    {
      key: 'tags',
      label: '技能标签体系',
      visible: isSystemAdmin.value || can('标签维护')
    },
    {
      key: 'datasource',
      label: '数据源配置',
      visible: isSystemAdmin.value || can('数据导入')
    },
    { key: 'models', label: 'AI 大模型配置', visible: isSystemAdmin.value },
    { key: 'params', label: '参数配置', visible: can('参数配置') },
    { key: 'approvals', label: '关键操作复核', visible: can('关键操作复核') }
  ].filter((tab) => tab.visible)
)

const activeTab = ref('accounts')

const activeAccounts = computed(
  () => admin.accounts.filter((account) => account.status === 'ACTIVE').length
)
const disabledAccounts = computed(
  () => admin.accounts.filter((account) => account.status === 'DISABLED').length
)
const roleRows = computed(() => overview.value?.roleDistribution ?? [])
const maxRoleCount = computed(() =>
  Math.max(1, ...roleRows.value.map((role) => role.count))
)
const tagCategoryCount = computed(() => label.overview?.categories.length ?? 0)
const enabledDataSources = computed(
  () => collectTasks.value.filter((task) => task.enabled).length
)
const disabledDataSources = computed(
  () => collectTasks.value.filter((task) => !task.enabled).length
)

onMounted(async () => {
  if (can('账号管理')) {
    activeTab.value = 'accounts'
    void loadOverview()
  } else {
    activeTab.value = tabs.value[0]?.key ?? ''
  }
  if (can('标签维护')) {
    void label.loadOverview()
    void label.loadPending()
  }
  if (isSystemAdmin.value || can('数据导入')) {
    void loadDataSources()
  } else {
    collectError.value = '无数据源查看权限'
  }
})

async function loadOverview(): Promise<void> {
  try {
    overview.value = await fetchAccountOverview()
  } catch {
    overview.value = null
  }
}

async function loadDataSources(): Promise<void> {
  try {
    collectTasks.value = await fetchCollectTasks()
    collectError.value = ''
  } catch {
    collectTasks.value = []
    collectError.value = '数据源概览加载失败'
  }
}

function openCreateAccount(): void {
  activeTab.value = 'accounts'
  accountPanelRef.value?.openCreate()
}

function openAudit(): void {
  if (can('审计查看')) {
    activeTab.value = 'audit'
  }
}

function rolePercent(count: number): number {
  return Math.round((count * 100) / maxRoleCount.value)
}
</script>

<template>
  <section class="admin-view">
    <header class="page-head">
      <div>
        <p class="crumbs">系统设置 / 账号权限 / 技能标签 / 数据源接入</p>
        <h1>系统管理</h1>
        <p class="page-sub">维护系统账号与角色权限，管理产业技能标签体系，配置招聘与产业数据源。</p>
      </div>
      <div class="page-actions">
        <button v-if="can('审计查看')" class="ghost-btn" data-testid="open-audit" @click="openAudit">
          操作日志
        </button>
        <button
          v-if="can('账号管理')"
          class="primary-btn"
          data-testid="create-account"
          @click="openCreateAccount"
        >
          新增账号
        </button>
      </div>
    </header>

    <div class="kpi-grid">
      <article class="kpi-card">
        <div class="kpi-head"><span>系统账号</span><span>👤</span></div>
        <div class="kpi-value" data-testid="kpi-accounts">
          {{ overview ? overview.totalAccounts : '—' }}
        </div>
        <div class="kpi-foot">
          <span>今日在线 {{ overview ? overview.onlineToday : '—' }}</span>
          <span>停用 {{ disabledAccounts }}</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-head"><span>角色类型</span><span>🛡️</span></div>
        <div class="kpi-value">{{ roleRows.length || 6 }} 类</div>
        <div class="kpi-foot"><span>17 项权限点 · 最小授权</span></div>
      </article>

      <article class="kpi-card">
        <div class="kpi-head"><span>技能标签</span><span>🏷️</span></div>
        <div class="kpi-value" data-testid="kpi-tags">
          {{ label.overview ? label.overview.totalTags : '—' }}
        </div>
        <div class="kpi-foot">
          <span>分类 {{ tagCategoryCount }} 类</span>
          <span>待处理 {{ label.pendingItems.length }} 项</span>
        </div>
      </article>

      <article class="kpi-card">
        <div class="kpi-head"><span>数据源</span><span>🗄️</span></div>
        <div class="kpi-value" data-testid="kpi-datasources">
          {{ collectError ? '—' : collectTasks.length }}
        </div>
        <div class="kpi-foot">
          <template v-if="collectError">
            <span>{{ collectError }}</span>
          </template>
          <template v-else>
            <span>启用 {{ enabledDataSources }}</span>
            <span>停用 {{ disabledDataSources }}</span>
          </template>
        </div>
      </article>
    </div>

    <nav class="tab-bar">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        class="tab-btn"
        :class="{ 'tab-btn--active': activeTab === tab.key }"
        :data-testid="`admin-tab-${tab.key}`"
        @click="activeTab = tab.key"
      >
        {{ tab.label }}
      </button>
    </nav>

    <div v-if="tabs.length === 0" class="page-placeholder">当前角色无可用系统管理功能区</div>

    <div v-else-if="activeTab === 'accounts'" class="accounts-layout">
      <div class="panel">
        <AccountPanel ref="accountPanelRef" />
      </div>
      <aside class="side-stack">
        <article class="panel">
          <h3>角色分布</h3>
          <p v-if="roleRows.length === 0" class="muted">暂无账号数据</p>
          <div v-for="role in roleRows" :key="role.roleCode" class="role-row">
            <span class="role-name">{{ role.roleName }}</span>
            <span class="role-bar"><i :style="{ width: `${rolePercent(role.count)}%` }" /></span>
            <span class="role-count">{{ role.count }} 人</span>
          </div>
        </article>
        <div class="panel">
          <PermissionMatrix :show-overview="false" />
        </div>
      </aside>
    </div>

    <div v-else-if="activeTab === 'params'" class="panel">
      <ParamPanel />
    </div>

    <div v-else-if="activeTab === 'tags'" class="side-stack">
      <div class="panel"><TagAdminPanel /></div>
      <div class="panel"><TagMappingPanel /></div>
    </div>

    <div v-else-if="activeTab === 'datasource'">
      <DataSourcePanel />
    </div>

    <div v-else-if="activeTab === 'models'">
      <ModelConfigPanel />
    </div>

    <div v-else-if="activeTab === 'audit'" class="panel">
      <AuditPanel />
    </div>

    <div v-else-if="activeTab === 'approvals'" class="panel">
      <ApprovalPanel />
    </div>
  </section>
</template>

<style scoped>
.admin-view {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 4px 4px 24px;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.crumbs {
  margin: 0 0 6px;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.page-head h1 {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 600;
  color: var(--color-text, #1f2a3d);
}

.page-sub {
  margin: 0;
  color: var(--color-text-muted, #7b8798);
  font-size: 13px;
}

.page-actions {
  display: flex;
  gap: 8px;
}

.primary-btn {
  padding: 9px 18px;
  border: none;
  border-radius: 6px;
  background: var(--color-accent, #2f6bff);
  color: #ffffff;
  font-size: 13px;
}

.ghost-btn {
  padding: 8px 14px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 6px;
  background: var(--color-surface, #ffffff);
  color: var(--color-text, #1f2a3d);
  font-size: 13px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.kpi-card {
  padding: 16px 18px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 10px;
  background: var(--color-surface, #ffffff);
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
}

.kpi-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--color-text-muted, #7b8798);
  font-size: 13px;
}

.kpi-value {
  margin: 10px 0 8px;
  font-size: 26px;
  font-weight: 600;
  color: var(--color-text, #1f2a3d);
}

.kpi-foot {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.tab-bar {
  display: flex;
  gap: 4px;
  border-bottom: 1px solid var(--color-border, #e6eaf2);
}

.tab-btn {
  padding: 10px 16px;
  border: none;
  border-bottom: 2px solid transparent;
  background: transparent;
  color: var(--color-text-muted, #7b8798);
  font-size: 13px;
}

.tab-btn--active {
  border-bottom-color: var(--color-accent, #2f6bff);
  color: var(--color-accent, #2f6bff);
  font-weight: 600;
}

.accounts-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  align-items: start;
}

.panel {
  padding: 18px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 10px;
  background: var(--color-surface, #ffffff);
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
}

.panel h3 {
  margin: 0 0 12px;
  font-size: 15px;
  color: var(--color-text, #1f2a3d);
}

.side-stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.role-row {
  display: grid;
  grid-template-columns: 92px minmax(0, 1fr) 48px;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 12px;
  color: var(--color-text-muted, #7b8798);
}

.role-name {
  color: var(--color-text, #1f2a3d);
}

.role-bar {
  display: block;
  height: 8px;
  border-radius: 999px;
  background: #eef2f8;
  overflow: hidden;
}

.role-bar i {
  display: block;
  height: 100%;
  border-radius: 999px;
  background: var(--color-accent, #2f6bff);
}

.role-count {
  text-align: right;
}

.muted {
  margin: 0;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

@media (max-width: 1200px) {
  .accounts-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
