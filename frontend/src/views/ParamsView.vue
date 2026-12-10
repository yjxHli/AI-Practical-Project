<template>
  <div class="app-page mx-auto w-full max-w-[1200px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">系统设置</span>
          <span>参数配置 · 变更留痕 · 双人复核</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">参数配置</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          系统内维护运行参数；修改需安全管理员复核后生效，变更记录写入审计日志。
        </p>
      </div>
    </section>

    <div class="mt-4">
      <ParamPanel />
    </div>
  </div>
</template>

<script setup lang="ts">
import ParamPanel from './admin/ParamPanel.vue'

/**
 * 参数配置独立页面（原型 data-page="params"）。
 * 参数读取、提交复核与 Nacos 发布逻辑仍由 ParamPanel 承载。
 * Implements: spec.md#REQ-63、REQ-74、AC-75、AC-92；plan.md#3.2 /api/v1/admin/params。
 */
</script>
