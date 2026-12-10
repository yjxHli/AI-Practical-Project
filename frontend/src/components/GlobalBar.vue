<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  fetchNotifications,
  searchGlobal,
  type NotificationVO,
  type SearchHitVO
} from '../api/global'
import { ApiError } from '../types/api'

/**
 * 顶部全局栏：岗位/技能/企业检索与数据更新通知。
 * 视觉对齐 prototype.html 顶栏搜索框与通知按钮；检索读取 GET /global/search，通知读取 /global/notifications。
 * Implements: spec.md#REQ-40；plan.md#3.77.0 /api/v1/global/**。
 */

const router = useRouter()
const rootRef = ref<HTMLElement | null>(null)
const searchInput = ref<HTMLInputElement | null>(null)

const query = ref('')
const searchOpen = ref(false)
const searchLoading = ref(false)
const searchError = ref('')
const results = ref<SearchHitVO[]>([])
const searched = ref(false)

const notifications = ref<NotificationVO[]>([])
const notifyOpen = ref(false)
const notifyLoading = ref(false)
const notifyError = ref('')
const notifyLoaded = ref(false)

onMounted(() => {
  document.addEventListener('click', handleDocumentClick)
  document.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', handleDocumentClick)
  document.removeEventListener('keydown', handleKeydown)
})

function handleDocumentClick(event: MouseEvent): void {
  if (rootRef.value && event.target instanceof Node && !rootRef.value.contains(event.target)) {
    searchOpen.value = false
    notifyOpen.value = false
  }
}

function handleKeydown(event: KeyboardEvent): void {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    searchInput.value?.focus()
  }
  if (event.key === 'Escape') {
    searchOpen.value = false
    notifyOpen.value = false
  }
}

function onSearchInput(): void {
  searchOpen.value = false
  searched.value = false
}

function onSearchFocus(): void {
  if (searched.value && (results.value.length > 0 || searchError.value !== '')) {
    searchOpen.value = true
  }
}

async function submitSearch(): Promise<void> {
  const keyword = query.value.trim()
  if (!keyword) {
    searchOpen.value = false
    results.value = []
    searched.value = false
    return
  }
  searchOpen.value = true
  searchLoading.value = true
  searchError.value = ''
  try {
    results.value = await searchGlobal(keyword)
  } catch (cause) {
    results.value = []
    searchError.value = cause instanceof ApiError ? cause.message : '搜索失败，请稍后重试'
  } finally {
    searched.value = true
    searchLoading.value = false
  }
}

function go(hit: SearchHitVO): void {
  const target = hit.type === 'COMPANY' ? '/dashboard' : '/analysis'
  searchOpen.value = false
  query.value = ''
  results.value = []
  searched.value = false
  void router.push(target)
}

function typeLabel(type: string): string {
  if (type === 'JOB') {
    return '岗位'
  }
  if (type === 'SKILL') {
    return '技能'
  }
  if (type === 'COMPANY') {
    return '企业'
  }
  return type
}

async function toggleNotifications(): Promise<void> {
  notifyOpen.value = !notifyOpen.value
  if (notifyOpen.value && !notifyLoaded.value && !notifyLoading.value) {
    await loadNotifications()
  }
}

async function loadNotifications(): Promise<void> {
  notifyLoading.value = true
  notifyError.value = ''
  try {
    notifications.value = await fetchNotifications()
    notifyLoaded.value = true
  } catch (cause) {
    notifications.value = []
    notifyError.value = cause instanceof ApiError ? cause.message : '通知加载失败，请稍后重试'
  } finally {
    notifyLoading.value = false
  }
}

function formatTime(value: string): string {
  return value ? value.replace('T', ' ').slice(0, 19) : ''
}
</script>

<template>
  <div ref="rootRef" class="global-bar flex items-center gap-2.5">
    <div class="global-search relative">
      <div class="flex h-8 w-[190px] items-center gap-2 rounded-md border border-[#d8e2ed] bg-[#f8fafc] px-2.5">
        <svg class="ic text-[15px] text-[#8191a3]" aria-hidden="true">
          <use href="#i-magnifer-linear" />
        </svg>
        <input
          ref="searchInput"
          v-model="query"
          type="search"
          class="w-full bg-transparent text-[11px] text-[#33485d] outline-none placeholder:text-[#9eabb9]"
          placeholder="搜索岗位 / 技能 / 企业"
          aria-label="全局检索"
          data-testid="global-search-input"
          @input="onSearchInput"
          @focus="onSearchFocus"
          @keyup.enter="submitSearch"
        />
        <span class="rounded border border-[#dbe4ee] bg-white px-1 text-[9px] text-[#93a1b1]">⌘K</span>
      </div>

      <div
        v-if="searchOpen"
        class="absolute left-0 top-[calc(100%+6px)] z-30 w-[320px] rounded-lg border border-[#dce5ef] bg-white p-1.5 shadow-[0_8px_24px_rgba(15,40,70,0.12)]"
        data-testid="global-search-results"
      >
        <p v-if="searchLoading" class="px-2 py-1.5 text-[11px] text-[#7b8b9c]">搜索中…</p>
        <p v-else-if="searchError" class="px-2 py-1.5 text-[11px] text-[#b91c1c]" data-testid="global-search-error">
          {{ searchError }}
        </p>
        <template v-else>
          <button
            v-for="(hit, index) in results"
            :key="`${hit.type}-${hit.title}-${index}`"
            type="button"
            class="flex w-full flex-col gap-0.5 rounded-md px-2 py-1.5 text-left hover:bg-[#f3f6fb]"
            :data-testid="`global-result-${index}`"
            @click="go(hit)"
          >
            <span class="text-[11px] text-[#23384d]">
              {{ hit.title }}
              <em class="ml-1.5 rounded-sm bg-[#eef4fb] px-1 text-[9px] not-italic text-[#2563eb]">
                {{ typeLabel(hit.type) }}
              </em>
            </span>
            <small class="text-[10px] text-[#93a1b1]">{{ hit.subtitle || '—' }}</small>
          </button>
          <p v-if="results.length === 0" class="px-2 py-1.5 text-[11px] text-[#7b8b9c]">
            未找到匹配的岗位、技能或企业
          </p>
        </template>
      </div>
    </div>

    <slot name="middle" />

    <div class="global-notify relative">
      <button
        type="button"
        class="relative grid h-8 w-8 place-items-center rounded-md border border-[#dce4ee] bg-white text-[#526579] hover:bg-[#f5f8fb]"
        aria-label="通知"
        data-testid="global-notify-button"
        @click="toggleNotifications"
      >
        <svg class="ic text-[17px]" aria-hidden="true">
          <use href="#i-bell-line-duotone" />
        </svg>
        <span
          v-if="notifications.length"
          class="absolute -right-1.5 -top-1.5 grid h-4 min-w-4 place-items-center rounded-full border border-white bg-[#d84a4a] px-1 text-[8px] leading-none text-white"
          data-testid="global-notify-badge"
        >{{ notifications.length }}</span>
      </button>

      <div
        v-if="notifyOpen"
        class="absolute right-0 top-[calc(100%+6px)] z-30 w-[320px] rounded-lg border border-[#dce5ef] bg-white p-1.5 shadow-[0_8px_24px_rgba(15,40,70,0.12)]"
        data-testid="global-notify-list"
      >
        <p v-if="notifyLoading" class="px-2 py-1.5 text-[11px] text-[#7b8b9c]">加载中…</p>
        <p v-else-if="notifyError" class="px-2 py-1.5 text-[11px] text-[#b91c1c]" data-testid="global-notify-error">
          {{ notifyError }}
        </p>
        <p v-else-if="notifications.length === 0" class="px-2 py-1.5 text-[11px] text-[#7b8b9c]">
          暂无数据更新通知
        </p>
        <ul v-else class="m-0 list-none p-0">
          <li
            v-for="item in notifications"
            :key="`${item.taskCode}-${item.occurredAt}`"
            class="flex flex-col gap-0.5 border-b border-[#eef2f7] px-2 py-1.5 last:border-b-0"
          >
            <strong class="text-[11px] font-medium text-[#23384d]">{{ item.message }}</strong>
            <small class="text-[10px] text-[#93a1b1]">
              {{ item.taskCode }} · {{ formatTime(item.occurredAt) }} · {{ item.status }}
            </small>
          </li>
        </ul>
      </div>
    </div>
  </div>
</template>
