<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchAccountOverview, type AccountOverviewVO } from '../api/accounts'
import { fetchCollectTasks, type CollectTask } from '../api/collect'
import { usePermission, ROLES } from '../composables/usePermission'
import { useAdminStore } from '../stores/admin'
import { useLabelStore } from '../stores/label'
import { useAuthStore } from '../stores/auth'
import AccountPanel from './admin/AccountPanel.vue'
import AuditPanel from './admin/AuditPanel.vue'
import DataSourcePanel from './admin/DataSourcePanel.vue'
import ModelConfigPanel from './admin/ModelConfigPanel.vue'
import PermissionMatrix from './admin/PermissionMatrix.vue'
import TagAdminPanel from './admin/TagAdminPanel.vue'
import TagMappingPanel from './admin/TagMappingPanel.vue'

/**
 * 系统管理页：顶部概览卡 + 分区标签页（账号与角色/技能标签体系/数据源配置/AI 大模型配置）。
 * 操作日志作为页头快捷入口；待复核跳转独立页面 /review；功能区按权限点显隐。
 * 视觉对齐 prototype.html `data-page="admin"`。
 * Implements: plan.md#3.1 /admin 功能区级可见性；spec.md#REQ-63、AC-75、REQ-67、AC-69、REQ-75。
 */

const { can } = usePermission()
const auth = useAuthStore()
const admin = useAdminStore()
const label = useLabelStore()
const isSystemAdmin = computed(
  () => auth.user?.role === ROLES.SYS_ADMIN || auth.user?.role === ROLES.SUPER_ADMIN
)

const accountPanelRef = ref<InstanceType<typeof AccountPanel> | null>(null)
const overview = ref<AccountOverviewVO | null>(null)

/** 角色分布条形配色（对齐原型 6 档，按角色顺序取色）。 */
const ROLE_BAR_COLORS = ['#2b8d6e', '#b6564c', '#8b7cb4', '#1d679d', '#347fab', '#b17b2b', '#5b8b7a']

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
    { key: 'models', label: 'AI 大模型配置', visible: isSystemAdmin.value }
  ].filter((tab) => tab.visible)
)

const activeTab = ref('accounts')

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
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">系统设置</span>
          <span>账号权限 · 技能标签 · 数据源接入</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">系统管理</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          维护系统账号与角色权限，治理产业技能标签体系，配置招聘与产业数据源。
        </p>
      </div>
      <div class="flex items-center gap-2">
        <RouterLink
          v-if="can('关键操作复核')"
          to="/review"
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#e6cfae] bg-[#fffbf3] px-3 text-[11px] font-medium text-[#906326] hover:bg-[#fff6e6]"
          data-testid="admin-review-link"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-shield-check-linear" /></svg>
          待复核
        </RouterLink>
        <button
          v-if="can('审计查看')"
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc]"
          type="button"
          data-testid="open-audit"
          @click="openAudit"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-document-text-linear" /></svg>
          操作日志
        </button>
        <button
          v-if="can('账号管理')"
          class="flex h-8 items-center gap-1.5 rounded-md bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d]"
          type="button"
          data-testid="create-account"
          @click="openCreateAccount"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-user-plus-linear" /></svg>
          新增账号
        </button>
      </div>
    </section>

    <section class="mt-4 grid grid-cols-2 gap-3.5 xl:grid-cols-4">
      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <span class="text-[11px] text-[#677b8f]">系统账号</span>
          <svg class="ic text-[18px] text-[#2d78aa]" aria-hidden="true"><use href="#i-users-group-rounded-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
          <span data-testid="kpi-accounts">{{ overview ? overview.totalAccounts : '—' }}</span>
          <span class="ml-1 text-[10px] font-normal text-[#8191a2]">个</span>
        </div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">
          今日在线 {{ overview ? overview.onlineToday : '—' }} · 停用 {{ disabledAccounts }}
        </div>
      </article>

      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <span class="text-[11px] text-[#677b8f]">角色类型</span>
          <svg class="ic text-[18px] text-[#5b6db7]" aria-hidden="true"><use href="#i-shield-user-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
          {{ roleRows.length || 7 }}
          <span class="ml-1 text-[10px] font-normal text-[#8191a2]">类</span>
        </div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">17 项权限点 · 最小授权</div>
      </article>

      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <span class="text-[11px] text-[#677b8f]">技能标签</span>
          <svg class="ic text-[18px] text-[#218376]" aria-hidden="true"><use href="#i-tag-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
          <span data-testid="kpi-tags">{{ label.overview ? label.overview.totalTags : '—' }}</span>
          <span class="ml-1 text-[10px] font-normal text-[#8191a2]">项</span>
        </div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">
          分类 {{ tagCategoryCount }} 类 · 待处理 {{ label.pendingItems.length }} 项
        </div>
      </article>

      <article class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <span class="text-[11px] text-[#677b8f]">数据源</span>
          <svg class="ic text-[18px] text-[#b17b2b]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
          <span data-testid="kpi-datasources">{{ collectError ? '—' : collectTasks.length }}</span>
          <span class="ml-1 text-[10px] font-normal text-[#8191a2]">个</span>
        </div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">
          <template v-if="collectError">{{ collectError }}</template>
          <template v-else>启用 {{ enabledDataSources }} · 停用 {{ disabledDataSources }}</template>
        </div>
      </article>
    </section>

    <div class="mt-4 border-b border-[#d8e2ec]">
      <div class="flex items-center gap-0">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          class="h-10 border-b-2 px-4 text-[11px]"
          :class="activeTab === tab.key
            ? 'border-[#0d5b96] font-semibold text-[#0d5b96]'
            : 'border-transparent text-[#6c7d8e] hover:text-[#234f70]'"
          :data-testid="`admin-tab-${tab.key}`"
          type="button"
          @click="activeTab = tab.key"
        >
          {{ tab.label }}
        </button>
      </div>
    </div>

    <div v-if="tabs.length === 0 && activeTab !== 'audit'" class="mt-4 rounded-md border border-[#dbe5ef] bg-white p-6 text-center text-[11px] text-[#7b8b9c]">
      当前角色无可用系统管理功能区
    </div>

    <div v-if="activeTab === 'accounts' && tabs.some((tab) => tab.key === 'accounts')" class="mt-4 grid grid-cols-12 gap-4">
      <article class="col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8">
        <AccountPanel ref="accountPanelRef" />
      </article>

      <aside class="col-span-12 space-y-4 xl:col-span-4">
        <article class="rounded-md border border-[#dbe5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <div class="flex items-center gap-2">
              <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">角色分布</h3>
            </div>
            <span class="text-[8px] text-[#8b9aa9]">{{ overview?.totalAccounts ?? '—' }} 个账号</span>
          </div>
          <p v-if="roleRows.length === 0" class="mt-3 text-[10px] text-[#8b9aa9]">暂无账号数据</p>
          <div v-else class="mt-3 space-y-2.5">
            <div v-for="(role, index) in roleRows" :key="role.roleCode">
              <div class="flex items-center justify-between text-[9px]">
                <span class="text-[#506a7e]">{{ role.roleName }}</span>
                <span class="num text-[#637f93]">{{ role.count }} 人</span>
              </div>
              <div class="mt-1 h-1.5 overflow-hidden rounded-full bg-[#edf2f6]">
                <div
                  class="h-full rounded-full"
                  :style="{ width: `${rolePercent(role.count)}%`, backgroundColor: ROLE_BAR_COLORS[index % ROLE_BAR_COLORS.length] }"
                ></div>
              </div>
            </div>
          </div>
          <div class="mt-3 rounded-sm bg-[#f7fafc] px-2.5 py-2 text-[8px] leading-4 text-[#8192a1]">
            采用 RBAC 角色模型，账号默认继承角色权限，特殊数据范围可单独授权。
          </div>
        </article>

        <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="permission-matrix-card">
          <PermissionMatrix :show-overview="false" />
        </article>
      </aside>
    </div>

    <div v-else-if="activeTab === 'tags'" class="mt-4 grid grid-cols-12 gap-4">
      <div class="col-span-12 xl:col-span-8"><TagAdminPanel /></div>
      <div class="col-span-12 xl:col-span-4"><TagMappingPanel /></div>
    </div>

    <div v-else-if="activeTab === 'datasource'" class="mt-4">
      <DataSourcePanel />
    </div>

    <div v-else-if="activeTab === 'models'" class="mt-4">
      <ModelConfigPanel />
    </div>

    <div v-else-if="activeTab === 'audit'" class="mt-4">
      <article class="overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
        <div class="flex items-center justify-between border-b border-[#edf2f7] px-4 py-3">
          <div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">操作日志</h3>
            <p class="mt-0.5 text-[10px] text-[#8b9aa9]">记录账号、权限、数据与配置变更，日志不可编辑与删除</p>
          </div>
          <button
            class="flex h-7 items-center rounded border border-[#d6e2ec] px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc]"
            type="button"
            @click="activeTab = 'accounts'"
          >
            关闭
          </button>
        </div>
        <AuditPanel />
      </article>
    </div>
  </div>
</template>
