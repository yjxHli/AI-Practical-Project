<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { fetchSyncStatus, type SyncStatusVO } from '../api/global'
import { usePermission } from '../composables/usePermission'
import GlobalBar from '../components/GlobalBar.vue'
import { chromeOf } from '../router/chrome'
import { groupNavItems } from '../router/navigation'
import { useAuthStore } from '../stores/auth'

/**
 * 后台主布局：232px 深蓝侧栏（品牌/学校信息/分组导航/数据状态）+ 64px 顶栏 + 主内容区。
 * 视觉对齐 prototype.html 全局壳层；菜单显隐仍由 usePermission 控制。
 * Implements: spec.md#REQ-01、AC-02；plan.md#3.1 路由表。
 */

const ROUTE_ICONS: Record<string, string> = {
  '/dashboard': 'i-widget-5-bold-duotone',
  '/analysis': 'i-chart-2-bold-duotone',
  '/suggestions': 'i-diagram-up-bold-duotone',
  '/courses': 'i-book-2-bold-duotone',
  '/import': 'i-cloud-upload-bold-duotone',
  '/data-quality': 'i-filter-bold-duotone',
  '/collect': 'i-folder-with-files-bold-duotone',
  '/reports': 'i-document-text-bold-duotone',
  '/params': 'i-filter-bold-duotone',
  '/review': 'i-checklist-bold-duotone',
  '/admin': 'i-settings-bold-duotone'
}

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const { visibleNav } = usePermission()

const navGroups = computed(() => groupNavItems(visibleNav.value))
const currentTitle = computed(() => (route.meta.title as string | undefined) ?? '产业数据看板')
const roleLabel = computed(() => authStore.user?.role ?? '未登录')
const roleInitial = computed(() => roleLabel.value.charAt(0) || '智')
const syncStatus = ref<SyncStatusVO | null>(null)
const syncFailed = ref(false)
const syncTimeText = computed(() => {
  const value = syncStatus.value?.lastUpdatedAt
  if (!value) {
    return syncFailed.value ? '同步状态获取失败' : '—'
  }
  return value.replace('T', ' ').slice(0, 16)
})
const chrome = computed(() => chromeOf(route.path))
const headerMiddle = computed(() => chrome.value.middle.replace('{syncTime}', syncTimeText.value))
const footerLine = computed(() => chrome.value.footerLine.replace('{syncTime}', syncTimeText.value))
const headerStatus = computed(() => (syncFailed.value ? '同步异常' : chrome.value.status))
const headerBadge = computed(() => (syncFailed.value ? '获取失败' : chrome.value.badge))
const headerBadgeTone = computed(() => (syncFailed.value ? 'warn' : chrome.value.badgeTone))

onMounted(async () => {
  try {
    syncStatus.value = await fetchSyncStatus()
  } catch {
    syncFailed.value = true
  }
})

function iconOf(path: string): string {
  return ROUTE_ICONS[path] ?? 'i-document-text-bold-duotone'
}

async function handleLogout(): Promise<void> {
  try {
    await authStore.logout()
  } finally {
    await router.push('/login')
  }
}
</script>

<template>
  <div class="layout flex h-screen w-full bg-[#f4f7fb] text-[#1f2a3d]">
    <aside class="layout__sidebar flex w-[232px] shrink-0 flex-col bg-[#0b355f] text-white">
      <div class="flex h-16 shrink-0 items-center gap-3 border-b border-white/10 px-5">
        <div class="grid h-9 w-9 place-items-center rounded-md border border-white/15 bg-white/10">
          <svg class="ic text-[22px] text-[#81c7ff]" aria-hidden="true">
            <use href="#i-buildings-3-bold-duotone" />
          </svg>
        </div>
        <div class="min-w-0">
          <div class="truncate text-[14px] font-semibold tracking-wide">产业人才智库</div>
          <div class="mt-0.5 text-[9px] tracking-[0.16em] text-[#8fb4d4]">DATA · TALENT · FORECAST</div>
        </div>
      </div>

      <div class="mx-4 mt-4 rounded-md border border-white/10 bg-white/[0.06] px-3 py-2.5">
        <div class="flex items-center gap-2 text-[11px] font-medium text-[#dbeeff]">
          <svg class="ic text-[15px] text-[#77c0ff]" aria-hidden="true">
            <use href="#i-shield-check-bold-duotone" />
          </svg>
          南京工业职业技术大学
        </div>
        <div class="mt-1 pl-[23px] text-[10px] leading-4 text-[#91b5d3]">计算机与软件学院 · 人工智能学院</div>
      </div>

      <nav class="layout__nav side-scroll mt-4 flex-1 overflow-y-auto px-3 pb-3">
        <div v-for="group in navGroups" :key="group.title" class="nav-group">
          <div class="nav-group__title px-3 pb-2 pt-5 text-[10px] font-medium tracking-[0.14em] text-[#7fa6c7]">
            {{ group.title }}
          </div>
          <RouterLink
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item flex h-10 items-center gap-3 rounded-md px-3 text-[12px] text-[#cfe2f3] hover:bg-white/10"
            :data-path="item.path"
            active-class="bg-[#18558a] font-medium text-white shadow-[inset_3px_0_0_#64bdff]"
          >
            <svg class="ic text-[17px] text-[#94bfe2]" aria-hidden="true">
              <use :href="`#${iconOf(item.path)}`" />
            </svg>
            {{ item.title }}
          </RouterLink>
        </div>
      </nav>

      <div class="m-3 shrink-0 rounded-md border border-white/10 bg-white/[0.05] p-3">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#9bbbd6]">{{ chrome.footerTitle }}</span>
          <span
            v-if="chrome.footerTag"
            class="rounded-sm bg-[#1e5d93] px-1.5 py-0.5 text-[9px] text-[#d9efff]"
          >{{ chrome.footerTag }}</span>
          <span v-else class="flex items-center gap-1 text-[10px] text-[#7ee2b8]">
            <span class="h-1.5 w-1.5 rounded-full bg-[#58d6a5]"></span>{{ chrome.footerStatus }}
          </span>
        </div>
        <div class="mt-2 text-[10px] leading-4 text-[#8eafc9]">
          {{ footerLine }}<br />当前角色：<span class="text-[#c7e5ff]" data-testid="current-role">{{ roleLabel }}</span>
        </div>
      </div>
    </aside>

    <div class="flex min-w-0 flex-1 flex-col">
      <header
        class="layout__topbar flex h-16 shrink-0 items-center justify-between gap-4 border-b border-[#dce5ef] bg-white px-6"
      >
        <div class="min-w-0">
          <div class="flex items-center gap-2 text-[10px] text-[#8796a8]">
            <span>长三角产业数据库</span>
            <svg class="ic text-[11px]" aria-hidden="true">
              <use href="#i-alt-arrow-right-linear" />
            </svg>
            <span class="text-[#3d5d7c]">{{ currentTitle }}</span>
          </div>
          <div class="mt-0.5 flex items-center gap-2 text-[11px] text-[#54677b]">
            <span class="flex items-center gap-1.5">
              <span
                class="h-1.5 w-1.5 rounded-full"
                :class="syncFailed ? 'bg-[#c9862f]' : 'bg-[#2a9d72]'"
              ></span>
              <span data-testid="sync-status-text">{{ headerStatus }}</span>
            </span>
            <span class="text-[#c1cad5]">|</span>
            <span class="num" data-testid="sync-updated-at">{{ headerMiddle }}</span>
            <span
              class="rounded-sm border px-1.5 text-[10px]"
              :class="
                headerBadgeTone === 'warn'
                  ? 'border-[#f0dcb8] bg-[#fffaf1] text-[#9c6a22]'
                  : 'border-[#cfe1f3] bg-[#f4f9ff] text-[#1d67a7]'
              "
              data-testid="sync-badge"
            >
              {{ headerBadge }}
            </span>
          </div>
        </div>

        <div class="flex shrink-0 items-center gap-2.5">
          <GlobalBar>
            <template #middle>
              <span
                class="flex h-8 items-center gap-1.5 rounded-md border border-[#d8e2ed] bg-white px-2.5 text-[11px] text-[#344b61]"
                data-testid="top-role-badge"
              >
                <svg class="ic text-[14px] text-[#5b7c9b]" aria-hidden="true"><use href="#i-shield-user-bold-duotone" /></svg>
                {{ roleLabel }}
              </span>
            </template>
          </GlobalBar>
          <div class="flex items-center gap-2 rounded-md border border-[#e2e9f1] bg-[#f8fafc] py-1 pl-1 pr-2.5">
            <div class="grid h-6 w-6 place-items-center rounded bg-[#dbeafe] text-[10px] font-semibold text-[#15548e]">
              {{ roleInitial }}
            </div>
            <div class="leading-tight">
              <div class="text-[10px] font-medium text-[#2d4358]">当前用户</div>
              <div class="text-[9px] text-[#93a1b1]">{{ roleLabel }}</div>
            </div>
          </div>
          <button
            class="layout__logout h-8 rounded-md border border-[#dce4ee] bg-white px-2.5 text-[11px] text-[#526579] hover:bg-[#f5f8fb]"
            type="button"
            data-testid="logout-button"
            @click="handleLogout"
          >
            退出
          </button>
        </div>
      </header>

      <main class="layout__main content-scroll flex-1 overflow-y-auto overflow-x-hidden">
        <RouterView />
      </main>
    </div>
  </div>
</template>
