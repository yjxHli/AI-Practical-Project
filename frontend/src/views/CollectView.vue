<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">数据接入</span>
          <span>定时采集 → 导入链路 → 手工补录</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">数据采集与手工补录</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          维护定时采集任务并支持手工补录；补录必须填写来源渠道与来源链接（AC-95）。
        </p>
      </div>
    </section>

    <div class="mt-4">
      <CollectPanel />
    </div>
  </div>
</template>

<script setup lang="ts">
import CollectPanel from './import/CollectPanel.vue'

/**
 * 数据采集与手工补录独立页面（原型 data-page="collect"）。
 * 采集任务与手工补录逻辑仍由 CollectPanel 承载，本页只负责页面壳层。
 * Implements: spec.md#REQ-75、AC-93、AC-95；plan.md#3.2 /collect-tasks、/records/manual。
 */
</script>
