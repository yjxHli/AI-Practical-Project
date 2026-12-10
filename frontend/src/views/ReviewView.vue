<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">三员分立</span>
          <span>提交 → 待复核 → 复核通过 / 驳回</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">关键操作复核</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          账号停用、密码重置、角色权限、模型 Key 与参数配置需复核后生效；本人不可复核本人事项（AC-92）。
        </p>
      </div>
    </section>

    <div class="mt-4">
      <ApprovalPanel />
    </div>
  </div>
</template>

<script setup lang="ts">
import ApprovalPanel from './admin/ApprovalPanel.vue'

/**
 * 关键操作复核独立页面（原型 data-page="review"）。
 * 待复核列表、通过/驳回与驳回原因校验逻辑仍由 ApprovalPanel 承载。
 * Implements: spec.md#REQ-74、AC-92；plan.md#3.2 /api/v1/admin/approvals。
 */
</script>
