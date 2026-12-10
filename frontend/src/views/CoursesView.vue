<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import {
  createCourseUpdateTask,
  downloadCourseAttachment,
  fetchCourseAttachments,
  fetchCourseUpdateTasks,
  uploadCourseAttachment,
  type CourseAttachmentVO,
  type CourseCatalog,
  type CourseCommand,
  type CourseUpdateTaskVO,
  type SkillPointCommand,
  type SyllabusExportFormat,
  type SyllabusUnit,
  type UpdatePromptVO
} from '../api/courses'
import { useCourseStore } from '../stores/course'

/**
 * 课程体系维护页：体系切换、课程目录分组维护、大纲预览与导出、技能点与标签关联、
 * 概览指标、更新提示与生成专业调整建议。
 * Implements: spec.md#REQ-16~18、REQ-52~54、AC-21~23、AC-52~54；plan.md#3.1 /courses、#3.3 前后端联动（v3.42.0）。
 */

const store = useCourseStore()
const {
  courseQuery,
  systems,
  selectedSystemId,
  overview,
  courses,
  selectedCourseId,
  selectedCourse,
  skillPoints,
  prompts,
  tagOptions,
  suggestionNos,
  error
} = storeToRefs(store)

const CATALOGS: Array<{ code: CourseCatalog; label: string }> = [
  { code: 'CORE', label: '专业核心课' },
  { code: 'DIRECTION', label: '专业方向课' },
  { code: 'PRACTICE', label: '实践课程' }
]

const BLOOM_LEVELS = [
  { code: 'REMEMBER', label: '识记' },
  { code: 'UNDERSTAND', label: '理解' },
  { code: 'APPLY', label: '应用' },
  { code: 'ANALYZE', label: '分析' },
  { code: 'EVALUATE', label: '评价' },
  { code: 'CREATE', label: '创造' }
]

const groupedCourses = computed(() =>
  CATALOGS.map((catalog) => ({
    ...catalog,
    courses: courses.value.filter((course) => course.catalog === catalog.code)
  }))
)

const filteredGroups = computed(() => {
  const keyword = courseQuery.value.keyword.trim().toLowerCase()
  if (!keyword) {
    return groupedCourses.value
  }
  return groupedCourses.value.map((group) => ({
    ...group,
    courses: group.courses.filter((course) =>
      `${course.courseName}${course.courseCode}`.toLowerCase().includes(keyword))
  }))
})

/** 技能更新提示分页：一页 5 条。 */
const PROMPT_PAGE_SIZE = 5
const promptPage = ref(1)
const promptPageCount = computed(() => Math.max(1, Math.ceil(prompts.value.length / PROMPT_PAGE_SIZE)))
const pagedPrompts = computed(() => {
  const start = (promptPage.value - 1) * PROMPT_PAGE_SIZE
  return prompts.value.slice(start, start + PROMPT_PAGE_SIZE)
})

watch(
  () => prompts.value.length,
  () => {
    if (promptPage.value > promptPageCount.value) {
      promptPage.value = promptPageCount.value
    }
  }
)

const UNIT_COLORS = ['#175d94', '#2f7dab', '#4f9c94', '#7baec6', '#b7cfdf']
const unitRows = computed(() => {
  const units = selectedCourse.value?.syllabus ?? []
  const total = units.reduce((sum, unit) => sum + (unit.hours ?? 0), 0)
  return units.map((unit, index) => ({
    ...unit,
    percent: total > 0 ? ((unit.hours ?? 0) * 100) / total : 0,
    color: UNIT_COLORS[index % UNIT_COLORS.length]
  }))
})

const updateTasks = ref<CourseUpdateTaskVO[]>([])
const taskError = ref('')
const showUpdateModal = ref(false)
const showSyllabusPreview = ref(false)

const attachments = ref<CourseAttachmentVO[]>([])
const attachmentError = ref('')
const attachmentUploading = ref(false)
const attachmentInput = ref<HTMLInputElement | null>(null)

function fileSizeText(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

async function loadAttachments(): Promise<void> {
  attachmentError.value = ''
  if (selectedCourseId.value === null) {
    attachments.value = []
    return
  }
  try {
    attachments.value = await fetchCourseAttachments(selectedCourseId.value)
  } catch (cause) {
    attachmentError.value = cause instanceof Error ? cause.message : '课程附件加载失败'
  }
}

function triggerAttachmentPick(): void {
  attachmentInput.value?.click()
}

async function onAttachmentSelected(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file || selectedCourseId.value === null) {
    return
  }
  attachmentUploading.value = true
  attachmentError.value = ''
  try {
    await uploadCourseAttachment(selectedCourseId.value, file)
    await loadAttachments()
  } catch (cause) {
    attachmentError.value = cause instanceof Error ? cause.message : '课程附件上传失败'
  } finally {
    attachmentUploading.value = false
    input.value = ''
  }
}

async function onDownloadAttachment(item: CourseAttachmentVO): Promise<void> {
  attachmentError.value = ''
  try {
    const blob = await downloadCourseAttachment(item.courseId, item.id)
    saveBlob(blob, item.originalName)
  } catch (cause) {
    attachmentError.value = cause instanceof Error ? cause.message : '课程附件下载失败'
  }
}
const updateError = ref('')
const submittingUpdate = ref(false)
const updateForm = reactive({
  updateType: '课程内容更新',
  dueDate: '',
  description: ''
})

const catalogCount = (code: CourseCatalog): number =>
  overview.value?.coursesByCatalog.find((item) => item.catalog === code)?.count ?? 0


const systemForm = reactive({ majorName: '', academicYear: '', versionNo: '', remark: '' })
const systemError = ref('')
const showSystemForm = ref(false)

const courseForm = reactive({
  courseName: '',
  courseCode: '',
  catalog: 'CORE' as CourseCatalog,
  semester: '',
  credits: '',
  hours: '',
  owner: '',
  positioningGoal: ''
})
const syllabus = ref<SyllabusUnit[]>([])
const courseError = ref('')
const showCourseModal = ref(false)

const skillForm = reactive({
  skillPointCode: '',
  moduleName: '',
  pointName: '',
  abilityGoal: '',
  bloomLevel: '',
  tagSyncIds: [] as number[]
})
const skillError = ref('')
const showSkillModal = ref(false)

const knowledgePointCount = computed(() => skillPoints.value.length)

const linkedTagCount = computed(() => {
  const ids = new Set<number>()
  for (const point of skillPoints.value) {
    for (const id of point.tagSyncIds) {
      ids.add(id)
    }
  }
  return ids.size
})

function growthText(value: number | null): string {
  return value === null || value === undefined ? '无法计算' : `${value.toFixed(1)}%`
}

function onSystemChange(event: Event): void {
  const value = Number((event.target as HTMLSelectElement).value)
  if (!Number.isNaN(value) && value > 0) {
    void store.selectSystem(value)
  }
}

async function submitSystem(): Promise<void> {
  systemError.value = ''
  if (
    !systemForm.majorName.trim() ||
    !systemForm.academicYear.trim() ||
    !systemForm.versionNo.trim()
  ) {
    systemError.value = '专业名称、学年、版本号不能为空'
    return
  }
  const created = await store.createSystem({
    majorName: systemForm.majorName.trim(),
    academicYear: systemForm.academicYear.trim(),
    versionNo: systemForm.versionNo.trim(),
    remark: systemForm.remark.trim() || null
  })
  if (created) {
    showSystemForm.value = false
    systemForm.majorName = ''
    systemForm.academicYear = ''
    systemForm.versionNo = ''
    systemForm.remark = ''
  }
}

function addSyllabusUnit(): void {
  syllabus.value.push({ unitName: '', content: '', hours: null })
}

function removeSyllabusUnit(index: number): void {
  syllabus.value.splice(index, 1)
}

function resetCourseForm(): void {
  courseForm.courseName = ''
  courseForm.courseCode = ''
  courseForm.catalog = 'CORE'
  courseForm.semester = ''
  courseForm.credits = ''
  courseForm.hours = ''
  courseForm.owner = ''
  courseForm.positioningGoal = ''
  syllabus.value = []
}

async function submitCourse(): Promise<void> {
  courseError.value = ''
  if (!courseForm.courseName.trim() || !courseForm.courseCode.trim()) {
    courseError.value = '课程名称和课程编码不能为空'
    return
  }
  if (selectedSystemId.value === null) {
    courseError.value = '请先选择课程体系'
    return
  }
  const units = syllabus.value
    .filter((unit) => unit.unitName.trim().length > 0)
    .map((unit) => ({
      unitName: unit.unitName.trim(),
      content: unit.content?.trim() || null,
      hours: unit.hours === null || unit.hours === undefined ? null : Number(unit.hours)
    }))
  const command: CourseCommand = {
    courseName: courseForm.courseName.trim(),
    courseCode: courseForm.courseCode.trim(),
    catalog: courseForm.catalog,
    semester: courseForm.semester.trim() || null,
    credits: courseForm.credits === '' ? null : Number(courseForm.credits),
    hours: courseForm.hours === '' ? null : Number(courseForm.hours),
    owner: courseForm.owner.trim() || null,
    positioningGoal: courseForm.positioningGoal.trim() || null,
    syllabus: units
  }
  if (await store.saveCourse(command)) {
    resetCourseForm()
    showCourseModal.value = false
  }
}

function openCourseModal(): void {
  courseError.value = ''
  showCourseModal.value = true
}

function openSkillModal(): void {
  skillError.value = ''
  if (selectedCourseId.value === null) {
    skillError.value = '请先选择课程'
    return
  }
  showSkillModal.value = true
}

async function submitSkillPoint(): Promise<void> {
  skillError.value = ''
  if (!skillForm.skillPointCode.trim() || !skillForm.pointName.trim()) {
    skillError.value = '技能点编码和名称不能为空'
    return
  }
  if (selectedCourseId.value === null) {
    skillError.value = '请先选择课程'
    return
  }
  const command: SkillPointCommand = {
    skillPointCode: skillForm.skillPointCode.trim(),
    moduleName: skillForm.moduleName.trim() || null,
    pointName: skillForm.pointName.trim(),
    abilityGoal: skillForm.abilityGoal.trim() || null,
    bloomLevel: skillForm.bloomLevel || null,
    tagSyncIds: [...skillForm.tagSyncIds]
  }
  if (await store.saveSkillPoint(command)) {
    skillForm.skillPointCode = ''
    skillForm.moduleName = ''
    skillForm.pointName = ''
    skillForm.abilityGoal = ''
    skillForm.bloomLevel = ''
    skillForm.tagSyncIds = []
    showSkillModal.value = false
  }
}

async function loadUpdateTasks(): Promise<void> {
  taskError.value = ''
  if (selectedCourseId.value === null) {
    updateTasks.value = []
    return
  }
  try {
    updateTasks.value = await fetchCourseUpdateTasks(selectedCourseId.value)
  } catch (cause) {
    updateTasks.value = []
    taskError.value = cause instanceof Error ? cause.message : '更新任务加载失败'
  }
}

function openUpdateModal(): void {
  updateError.value = ''
  updateForm.updateType = '课程内容更新'
  updateForm.dueDate = ''
  updateForm.description = ''
  showUpdateModal.value = true
}

async function submitUpdateTask(): Promise<void> {
  updateError.value = ''
  if (selectedCourseId.value === null) {
    updateError.value = '请先选择课程'
    return
  }
  if (!updateForm.description.trim()) {
    updateError.value = '更新说明不能为空'
    return
  }
  submittingUpdate.value = true
  try {
    await createCourseUpdateTask(selectedCourseId.value, {
      updateType: updateForm.updateType,
      dueDate: updateForm.dueDate || null,
      description: updateForm.description.trim()
    })
    showUpdateModal.value = false
    await loadUpdateTasks()
  } catch (cause) {
    updateError.value = cause instanceof Error ? cause.message : '更新任务创建失败'
  } finally {
    submittingUpdate.value = false
  }
}

watch(selectedCourseId, () => {
  showUpdateModal.value = false
  void loadUpdateTasks()
  void loadAttachments()
})

onMounted(() => {
  void store.initialize()
})

function saveBlob(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}

async function onExportSystem(format: SyllabusExportFormat): Promise<void> {
  const blob = await store.exportSystemSyllabus(format)
  if (!blob) {
    return
  }
  saveBlob(blob, `course-system-${selectedSystemId.value ?? 'all'}-syllabus.${
    format === 'PDF' ? 'pdf' : 'xlsx'}`)
}

/** 导出当前课程大纲（REQ-17/AC-22）。 */
async function onExportCourse(format: SyllabusExportFormat): Promise<void> {
  const blob = await store.exportCourseSyllabus(format)
  if (!blob) {
    return
  }
  saveBlob(blob, `${selectedCourse.value?.courseCode ?? 'course'}-syllabus.${
    format === 'PDF' ? 'pdf' : 'xlsx'}`)
}

async function toSuggestion(prompt: UpdatePromptVO): Promise<void> {
  await store.createSuggestion(prompt.stdTagRef)
}
</script>

<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">课程治理</span>
          <span>课程 → 知识技能点 → 能力目标 → 产业技能标签</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">课程体系与知识技能点</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          维护软件工程专业课程、课程大纲与知识技能点，追踪产业技能变化对课程内容的更新提示。
        </p>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <button
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc]"
          type="button"
          data-testid="courses-create-system-toggle"
          @click="showSystemForm = !showSystemForm"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-folder-with-files-linear" /></svg>
          新建课程体系
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#bcd8ef] bg-[#f2f9ff] px-3 text-[11px] font-medium text-[#14598e] hover:bg-[#e7f3fd] disabled:opacity-60"
          type="button"
          data-testid="course-create-toggle"
          :disabled="selectedSystemId === null"
          @click="openCourseModal"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
          新增课程
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc] disabled:opacity-60"
          type="button"
          data-testid="system-syllabus-preview"
          :disabled="selectedSystemId === null || courses.length === 0"
          @click="showSyllabusPreview = true"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-book-bookmark-bold-duotone" /></svg>
          预览大纲
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc]"
          type="button"
          data-testid="system-syllabus-export-pdf"
          @click="onExportSystem('PDF')"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
          导出大纲 PDF
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc]"
          type="button"
          data-testid="system-syllabus-export-excel"
          @click="onExportSystem('EXCEL')"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
          导出大纲 Excel
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d]"
          type="button"
          data-testid="courses-sync-tags"
          @click="store.syncTags()"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-refresh-circle-linear" /></svg>
          同步产业技能标签
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc]"
          type="button"
          data-testid="courses-rebuild-prompts"
          @click="store.rebuildPrompts()"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-refresh-circle-linear" /></svg>
          重建更新提示
        </button>
      </div>
    </section>

    <section class="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-md border border-[#cfe0ef] bg-[#f6fafe] px-4 py-3">
      <div class="flex items-center gap-3">
        <div class="grid h-9 w-9 place-items-center rounded bg-[#e4f1fc]">
          <svg class="ic text-[20px] text-[#1b6498]" aria-hidden="true"><use href="#i-book-bookmark-bold-duotone" /></svg>
        </div>
        <div>
          <div class="text-[11px] font-semibold text-[#234762]">
            {{ overview ? `${overview.majorName} · ${overview.academicYear} 学年课程体系` : '课程体系' }}
          </div>
          <div class="mt-0.5 text-[10px] text-[#6f8496]">
            版本 {{ overview?.versionNo ?? '—' }} · 覆盖 {{ overview?.courseTotal ?? 0 }} 门课程 ·
            知识图谱覆盖率 {{ overview?.knowledgeGraphCoveragePercent === null || overview?.knowledgeGraphCoveragePercent === undefined ? '无法计算' : `${overview.knowledgeGraphCoveragePercent.toFixed(1)}%` }}
          </div>
        </div>
      </div>
      <div class="flex flex-wrap items-center gap-3 text-[10px] text-[#5c758a]">
        <label class="flex items-center gap-1.5" for="courses-system-select">
          <svg class="ic text-[13px] text-[#4b84aa]" aria-hidden="true"><use href="#i-filter-linear" /></svg>
          课程体系筛选
        </label>
        <select
          id="courses-system-select"
          :value="selectedSystemId ?? ''"
          class="h-7 rounded border border-[#c4d8e8] bg-white px-2 text-[10px] text-[#2f5674] outline-none focus:border-[#4b8fbf]"
          data-testid="courses-system-select"
          title="按学年与版本号筛选课程体系"
          @change="onSystemChange"
        >
          <option value="" disabled>请选择</option>
          <option v-for="system in systems" :key="system.id" :value="system.id">
            {{ system.majorName }} · {{ system.academicYear }} · {{ system.versionNo }}
          </option>
        </select>
        <span class="flex items-center gap-1.5">
          <svg class="ic text-[13px] text-[#4b84aa]" aria-hidden="true"><use href="#i-checklist-minimalistic-bold-duotone" /></svg>
          知识图谱覆盖率 {{ overview?.knowledgeGraphCoveragePercent === null || overview?.knowledgeGraphCoveragePercent === undefined ? '无法计算' : `${overview.knowledgeGraphCoveragePercent.toFixed(1)}%` }}
        </span>
        <span class="flex items-center gap-1.5">
          <svg class="ic text-[13px] text-[#4b84aa]" aria-hidden="true"><use href="#i-clock-circle-bold-duotone" /></svg>
          最近同步 <span class="num">—</span>
        </span>
      </div>
    </section>
    <p v-if="error" class="mt-2 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="courses-error">{{ error }}</p>

    <form v-if="showSystemForm" class="mt-3 grid grid-cols-2 gap-3 rounded-md border border-[#dbe5ef] bg-white p-4 xl:grid-cols-4" @submit.prevent="submitSystem">
      <label class="text-[10px] font-medium text-[#5b7286]">专业名称<input v-model="systemForm.majorName" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="system-major-name" /></label>
      <label class="text-[10px] font-medium text-[#5b7286]">学年<input v-model="systemForm.academicYear" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="system-academic-year" /></label>
      <label class="text-[10px] font-medium text-[#5b7286]">版本号<input v-model="systemForm.versionNo" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="system-version-no" /></label>
      <label class="text-[10px] font-medium text-[#5b7286]">备注<input v-model="systemForm.remark" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="system-remark" /></label>
      <p v-if="systemError" class="col-span-full text-[10px] text-[#b91c1c]" data-testid="system-form-error">{{ systemError }}</p>
      <button class="col-span-full h-8 justify-self-end rounded bg-[#0f5b95] px-4 text-[10px] font-medium text-white" type="submit" data-testid="system-submit">保存</button>
    </form>

    <section v-if="overview" class="mt-4 grid grid-cols-2 gap-3.5 xl:grid-cols-3" data-testid="courses-overview">
      <article class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">课程总数</span>
          <svg class="ic text-[16px] text-[#2e76a7]" aria-hidden="true"><use href="#i-book-2-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]">
          <span data-testid="overview-course-total">{{ overview.courseTotal }}</span>
          <span class="ml-1 text-[9px] font-normal text-[#8494a4]">门</span>
        </div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">
          核心 {{ catalogCount('CORE') }} · 方向 {{ catalogCount('DIRECTION') }} · 实践 {{ catalogCount('PRACTICE') }}
        </div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">知识技能点</span>
          <svg class="ic text-[16px] text-[#5b6db7]" aria-hidden="true"><use href="#i-checklist-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]">
          <span data-testid="overview-skill-points">{{ overview.skillPointTotal }}</span>
          <span class="ml-1 text-[9px] font-normal text-[#8494a4]">项</span>
        </div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">
          本版新增 {{ overview.newSkillPointsInVersion === null ? '无数据' : `${overview.newSkillPointsInVersion} 项` }}
        </div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">待更新技能点</span>
          <svg class="ic text-[16px] text-[#b17b2b]" aria-hidden="true"><use href="#i-danger-triangle-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#a86d23]">
          <span data-testid="overview-pending">{{ overview.pendingUpdateSkillPointCount }}</span>
          <span class="ml-1 text-[9px] font-normal text-[#8494a4]">项</span>
        </div>
        <div class="mt-1 flex flex-wrap gap-2 text-[9px] text-[#8d9ba9]">
          <span data-testid="overview-high">高优先级 {{ overview.highPriorityPendingCount }} 项</span>
          <span data-testid="overview-coverage">
            知识图谱覆盖率 {{ overview.knowledgeGraphCoveragePercent === null ? '无法计算' : `${overview.knowledgeGraphCoveragePercent.toFixed(1)}%` }}
          </span>
        </div>
      </article>
    </section>

    <section class="mt-4 grid grid-cols-12 gap-4">
      <aside class="col-span-12 rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-3">
        <div class="border-b border-[#edf2f7] p-4">
          <div class="flex items-center justify-between">
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">课程目录</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">{{ overview?.majorName ?? '软件工程专业' }} · {{ overview?.academicYear ?? '—' }}</p>
            </div>
            <button class="grid h-6 w-6 place-items-center rounded border border-[#dbe5ee] text-[#6d8294] hover:bg-[#f4f8fb]" type="button" title="新增课程" @click="openCourseModal">
              <svg class="ic text-[15px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
            </button>
          </div>
          <div class="mt-3 flex h-7 items-center gap-1.5 rounded border border-[#dce5ee] bg-[#f9fbfc] px-2">
            <svg class="ic text-[13px] text-[#8999a8]" aria-hidden="true"><use href="#i-magnifer-linear" /></svg>
            <input v-model="courseQuery.keyword" class="w-full bg-transparent text-[10px] outline-none placeholder:text-[#a0acb8]" data-testid="courses-search" placeholder="筛选课程名称 / 编码" />
          </div>
        </div>
        <div class="course-scroll max-h-[560px] overflow-y-auto px-2 py-2">
          <div v-for="group in filteredGroups" :key="group.code" :data-testid="`courses-group-${group.code}`">
            <div class="px-2 pb-1 pt-2 text-[9px] font-medium tracking-wide text-[#8898a7]">
              {{ group.label }} <span class="ml-1 text-[#a8b4bf]">{{ group.courses.length }}</span>
            </div>
            <p v-if="group.courses.length === 0" class="px-2 py-1 text-[9px] text-[#9aa8b4]">暂无课程</p>
            <ul class="space-y-0.5">
              <li v-for="course in group.courses" :key="course.id">
                <button
                  class="flex w-full items-center gap-2 rounded px-2 py-2 text-left hover:bg-[#f7fafc]"
                  :class="selectedCourseId === course.id ? 'bg-[#eaf4fc]' : ''"
                  :data-testid="`course-item-${course.id}`"
                  type="button"
                  @click="store.selectCourse(course.id)"
                >
                  <span class="h-1.5 w-1.5 rounded-full" :class="selectedCourseId === course.id ? 'bg-[#1768a1]' : 'bg-[#b8c8d4]'"></span>
                  <span class="min-w-0 flex-1">
                    <span class="block truncate text-[10.5px]" :class="selectedCourseId === course.id ? 'font-semibold text-[#15557f]' : 'text-[#42596d]'">{{ course.courseName }}</span>
                    <span class="mt-0.5 block text-[8px] text-[#93a1ae]">
                      {{ course.courseCode }} · {{ course.credits ?? '-' }} 学分 · {{ course.hours ?? '-' }} 学时
                    </span>
                  </span>
                </button>
              </li>
            </ul>
          </div>
        </div>
        <div class="border-t border-[#edf2f7] px-4 py-2.5 text-[9px] text-[#8f9daa]">共 {{ courses.length }} 门课程 · 支持课程与知识图谱双向定位</div>
      </aside>

      <article v-if="selectedCourse" class="col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-9" data-testid="course-detail">
        <div class="flex flex-wrap items-start justify-between gap-3 border-b border-[#edf2f7] px-5 py-4">
          <div>
            <div class="flex flex-wrap items-center gap-2">
              <span class="rounded-sm border border-[#c8dff0] bg-[#f2f8fe] px-1.5 py-0.5 text-[9px] font-medium text-[#1b6395]">{{ selectedCourse.catalogLabel }}</span>
              <span class="text-[9px] text-[#8c9aa8]">课程编码 {{ selectedCourse.courseCode }}</span>
              <span class="rounded-sm bg-[#eef9f3] px-1.5 py-0.5 text-[9px] text-[#1a7b59]">已发布</span>
            </div>
            <h3 class="mt-2 text-[18px] font-semibold text-[#173650]">{{ selectedCourse.courseName }}</h3>
            <p class="mt-1 text-[10px] text-[#8594a3]">
              课程负责人：{{ selectedCourse.owner || '—' }} · {{ selectedCourse.catalogLabel }}
            </p>
          </div>
          <div class="flex items-center gap-1.5">
            <button class="flex h-7 items-center gap-1 rounded border border-[#cfdbe8] bg-white px-2.5 text-[9px] font-medium text-[#34516d] hover:bg-[#f7fafc]" type="button" data-testid="course-syllabus-export-pdf" @click="onExportCourse('PDF')">
              导出 PDF
            </button>
            <button class="flex h-7 items-center gap-1 rounded border border-[#cfdbe8] bg-white px-2.5 text-[9px] font-medium text-[#34516d] hover:bg-[#f7fafc]" type="button" data-testid="course-syllabus-export-excel" @click="onExportCourse('EXCEL')">
              导出 Excel
            </button>
            <button class="flex h-7 items-center gap-1 rounded bg-[#0f5b95] px-2.5 text-[9px] font-medium text-white hover:bg-[#0b4b7c]" type="button" data-testid="course-update-open" @click="openUpdateModal">
              <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-pen-new-square-linear" /></svg>
              发起更新
            </button>
          </div>
        </div>

        <div class="px-5 py-4">
          <div class="rounded-sm border border-[#e1eaf2] bg-[#f8fbfd] px-3.5 py-3">
            <div class="flex items-start gap-2">
              <svg class="ic mt-0.5 text-[15px] text-[#2f76a4]" aria-hidden="true"><use href="#i-target-bold-duotone" /></svg>
              <div>
                <div class="text-[10px] font-semibold text-[#2a4c66]">课程定位与能力目标</div>
                <p class="mt-1 text-[9.5px] leading-5 text-[#667b8d]">{{ selectedCourse.positioningGoal ?? '未填写课程定位与能力目标' }}</p>
              </div>
            </div>
          </div>

          <div class="mt-3 grid grid-cols-2 gap-2.5 xl:grid-cols-4">
            <div class="rounded-sm border border-[#e5edf4] bg-white px-3 py-2.5"><div class="text-[9px] text-[#8998a6]">学分 / 学时</div><div class="num mt-1 text-[13px] font-semibold text-[#25445d]">{{ selectedCourse.credits ?? '-' }} / {{ selectedCourse.hours ?? '-' }}</div></div>
            <div class="rounded-sm border border-[#e5edf4] bg-white px-3 py-2.5"><div class="text-[9px] text-[#8998a6]">开课学期</div><div class="mt-1 text-[12px] font-semibold text-[#25445d]">{{ selectedCourse.semester ?? '-' }}</div></div>
            <div class="rounded-sm border border-[#e5edf4] bg-white px-3 py-2.5"><div class="text-[9px] text-[#8998a6]">知识技能点</div><div class="num mt-1 text-[13px] font-semibold text-[#25445d]"><span data-testid="course-skill-point-count">{{ knowledgePointCount }}</span> 项</div></div>
            <div class="rounded-sm border border-[#e5edf4] bg-white px-3 py-2.5"><div class="text-[9px] text-[#8998a6]">产业技能标签</div><div class="num mt-1 text-[13px] font-semibold text-[#25445d]"><span data-testid="course-tag-count">{{ linkedTagCount }}</span> 个</div></div>
          </div>

          <div class="mt-4 rounded-sm border border-[#e5edf4] bg-white" data-testid="course-attachments">
            <div class="flex items-center justify-between border-b border-[#edf2f7] px-3 py-2">
              <div class="flex items-center gap-2">
                <div class="h-3.5 w-1 rounded-full bg-[#1b659f]"></div>
                <h4 class="text-[11px] font-semibold text-[#17344f]">课程附件</h4>
              </div>
              <div class="flex items-center gap-2">
                <input ref="attachmentInput" class="hidden" type="file" data-testid="course-attachment-input" @change="onAttachmentSelected" />
                <button
                  class="rounded border border-[#cfdfea] px-2 py-1 text-[9px] text-[#2c6a91] hover:bg-[#f5fafd] disabled:opacity-60"
                  type="button"
                  :disabled="attachmentUploading"
                  data-testid="course-attachment-upload"
                  @click="triggerAttachmentPick"
                >
                  {{ attachmentUploading ? '上传中…' : '上传附件' }}
                </button>
              </div>
            </div>
            <p v-if="attachmentError" class="px-3 py-2 text-[9px] text-[#a8382f]" data-testid="course-attachment-error">{{ attachmentError }}</p>
            <p v-if="attachments.length === 0" class="px-3 py-3 text-[9px] text-[#93a1b1]" data-testid="course-attachment-empty">暂无课程附件（课程大纲/教学单元文档等）</p>
            <ul v-else class="divide-y divide-[#edf2f6]">
              <li
                v-for="item in attachments"
                :key="item.id"
                class="flex items-center justify-between px-3 py-2 text-[9.5px] text-[#455b6f]"
                :data-testid="`course-attachment-row-${item.id}`"
              >
                <div class="min-w-0">
                  <span class="truncate font-medium text-[#2a4c66]">{{ item.originalName }}</span>
                  <span class="ml-2 text-[8px] text-[#93a1b1]">{{ fileSizeText(item.fileSize) }}</span>
                </div>
                <button
                  class="ml-3 shrink-0 rounded border border-[#cfdfea] px-2 py-0.5 text-[8px] text-[#2c6a91] hover:bg-[#f5fafd]"
                  type="button"
                  :data-testid="`course-attachment-download-${item.id}`"
                  @click="onDownloadAttachment(item)"
                >
                  下载
                </button>
              </li>
            </ul>
          </div>

          <div class="mt-4 flex items-center justify-between">
            <div class="flex items-center gap-2">
              <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
              <h4 class="text-[12px] font-semibold text-[#17344f]">知识技能点</h4>
            </div>
            <button class="flex items-center gap-1 text-[9px] text-[#236a9b] hover:underline" type="button" data-testid="skill-point-create-toggle" @click="openSkillModal">
              <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
              新增技能点
            </button>
          </div>
          <div class="mt-2 overflow-x-auto rounded border border-[#e3ebf3]">
            <table class="w-full min-w-[860px] border-collapse text-left" data-testid="skill-point-list">
              <thead class="bg-[#f6f9fb] text-[9px] text-[#718396]">
                <tr><th class="px-3 py-2 font-medium">编码</th><th class="px-3 py-2 font-medium">知识技能点</th><th class="px-3 py-2 font-medium">所属模块</th><th class="px-3 py-2 font-medium">能力目标</th><th class="px-3 py-2 font-medium">关联技能标签</th></tr>
              </thead>
              <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
                <tr v-for="point in skillPoints" :key="point.id" class="hover:bg-[#fafcfe]">
                  <td class="px-3 py-2.5"><span class="rounded-sm bg-[#f1f5f8] px-1.5 py-0.5 font-mono text-[8.5px] text-[#4e6a80]">{{ point.skillPointCode }}</span></td>
                  <td class="px-3 py-2.5 font-medium text-[#2b475d]">{{ point.pointName }}</td>
                  <td class="px-3 py-2.5">{{ point.moduleName ?? '-' }}</td>
                  <td class="px-3 py-2.5 leading-4 text-[#677c8e]">{{ point.abilityGoal ?? '-' }}</td>
                  <td class="px-3 py-2.5">
                    <div class="flex flex-wrap gap-1">
                      <span
                        v-for="tag in point.tags"
                        :key="tag.id"
                        class="rounded-sm bg-[#eef5fb] px-1 py-0.5 text-[8px] text-[#34668a]"
                        :data-testid="`skill-point-tag-${point.id}-${tag.id}`"
                      >
                        {{ tag.tagName }}
                      </span>
                      <span v-if="point.tags.length === 0" class="text-[9px] text-[#93a1b1]">未关联</span>
                    </div>
                  </td>
                </tr>
                <tr v-if="skillPoints.length === 0">
                  <td colspan="5" class="px-3 py-4 text-center text-[9px] text-[#93a1b1]">暂无知识技能点，点击“新增技能点”开始维护</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </article>
      <article v-else class="col-span-12 flex min-h-[320px] items-center justify-center rounded-md border border-[#dbe5ef] bg-white text-[11px] text-[#7b8b9c] xl:col-span-9">
        请选择左侧课程查看详情
      </article>
    </section>

    <section v-if="selectedCourse" class="mt-4 grid grid-cols-12 gap-4">
      <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-7">
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">课程单元与课时结构</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]" data-testid="course-unit-subtitle">
                《{{ selectedCourse.courseName }}》{{ selectedCourse.hours ?? 0 }} 学时 · {{ unitRows.length }} 个教学单元
              </p>
            </div>
          </div>
          <span class="text-[9px] text-[#7e8f9f]">{{ (overview?.academicYear ?? '2026').slice(0, 4) }} 修订版</span>
        </div>

        <p v-if="unitRows.length === 0" class="mt-3 text-[9px] text-[#93a1b1]">暂无教学单元</p>
        <template v-else>
          <div class="mt-4 flex h-4 overflow-hidden rounded-sm">
            <div v-for="unit in unitRows" :key="unit.unitName" class="h-full" :style="{ width: `${unit.percent}%`, background: unit.color }"></div>
          </div>
          <div class="mt-3 space-y-2">
            <div v-for="unit in unitRows" :key="`row-${unit.unitName}`" class="flex items-center justify-between text-[10px]">
              <span class="flex items-center gap-2 text-[#445e73]"><span class="h-2 w-2 rounded-sm" :style="{ background: unit.color }"></span>{{ unit.unitName }}</span>
              <span class="num text-[#6b8092]">{{ unit.hours ?? 0 }} 学时 · {{ unit.percent.toFixed(1) }}%</span>
            </div>
          </div>
        </template>

        <div class="mt-3 border-t border-[#edf2f6] pt-3">
          <div class="flex items-center justify-between">
            <div class="text-[10px] font-semibold text-[#36566e]">课程更新任务</div>
            <span class="text-[8px] text-[#93a1ae]">最近记录</span>
          </div>
          <p v-if="taskError" class="mt-2 text-[9px] text-[#b91c1c]">{{ taskError }}</p>
          <div class="mt-2 space-y-1.5" data-testid="update-task-list">
            <p v-if="updateTasks.length === 0" class="text-[9px] text-[#93a1af]">暂无更新任务。</p>
            <div v-for="task in updateTasks" :key="task.id" class="rounded-sm border border-[#e5edf4] bg-[#f8fbfd] px-2.5 py-2" data-testid="update-task-item">
              <div class="flex items-center justify-between text-[9px]">
                <span class="font-medium text-[#345168]">{{ task.updateType }}</span>
                <span class="text-[#8d9aa7]">{{ task.status === 'PENDING' ? '待处理' : task.status }}</span>
              </div>
              <p class="mt-1 text-[9px] leading-4 text-[#6b8092]">{{ task.description }}</p>
              <span v-if="task.dueDate" class="text-[8px] text-[#93a1ae]">期望完成 {{ task.dueDate }}</span>
            </div>
          </div>
        </div>
      </article>

      <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-5">
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#b27b2d]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">技能变化对课程更新提示</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">基于最新技能热度自动生成</p>
            </div>
          </div>
          <span class="rounded-sm bg-[#fff7e8] px-2 py-1 text-[9px] text-[#9b6921]">{{ prompts.length }} 项</span>
        </div>
        <ul class="mt-3 divide-y divide-[#edf2f6]" data-testid="update-prompts">
          <li v-for="(prompt, index) in pagedPrompts" :key="prompt.stdTagRef" class="py-2.5" :data-testid="`prompt-item-${index}`">
            <div class="flex items-start justify-between gap-2">
              <div class="min-w-0">
                <div class="text-[10.5px] font-medium text-[#345168]">
                  {{ prompt.skillName }}
                  <span class="ml-1 text-[8px]" :class="prompt.growthRate === null ? 'text-[#8a733e]' : 'text-[#a35a3d]'" data-testid="prompt-growth">
                    {{ growthText(prompt.growthRate) }}
                  </span>
                </div>
                <p class="mt-1 text-[9px] leading-4 text-[#788c9d]">
                  <span data-testid="prompt-coverage">{{ prompt.courseCoverage }}</span> ·
                  <span data-testid="prompt-suggestion">{{ prompt.suggestionText }}</span>
                </p>
              </div>
              <div class="flex shrink-0 items-center gap-1">
                <em v-if="prompt.pendingUpdate" class="rounded-sm bg-[#fdeee8] px-1.5 py-0.5 text-[8px] not-italic text-[#a95a3b]" data-testid="prompt-pending">待更新</em>
                <em v-if="prompt.highPriority" class="rounded-sm bg-[#fdeee8] px-1.5 py-0.5 text-[8px] not-italic text-[#a95a3b]" data-testid="prompt-high">高优先级</em>
              </div>
            </div>
            <div class="mt-1.5 flex flex-wrap items-center justify-between gap-2">
              <small v-if="suggestionNos[prompt.stdTagRef]" class="text-[9px] text-[#1f6697]" :data-testid="`prompt-suggestion-no-${index}`">
                已生成建议 {{ suggestionNos[prompt.stdTagRef] }}
              </small>
              <button class="ml-auto rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] hover:bg-[#f5fafd]" type="button" :data-testid="`prompt-to-suggestion-${index}`" @click="toSuggestion(prompt)">
                生成更新任务
              </button>
            </div>
          </li>
          <li v-if="prompts.length === 0" class="py-4 text-[9px] text-[#93a1b1]">暂无更新提示</li>
        </ul>
        <div
          v-if="promptPageCount > 1"
          class="mt-2 flex items-center justify-between border-t border-[#edf2f6] pt-2 text-[9px] text-[#7b8b9a]"
          data-testid="prompt-pagination"
        >
          <span>第 {{ promptPage }} / {{ promptPageCount }} 页 · 共 {{ prompts.length }} 项</span>
          <div class="flex items-center gap-1.5">
            <button
              class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] disabled:cursor-not-allowed disabled:opacity-50"
              type="button"
              data-testid="prompt-prev"
              :disabled="promptPage <= 1"
              @click="promptPage -= 1"
            >
              上一页
            </button>
            <button
              class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] disabled:cursor-not-allowed disabled:opacity-50"
              type="button"
              data-testid="prompt-next"
              :disabled="promptPage >= promptPageCount"
              @click="promptPage += 1"
            >
              下一页
            </button>
          </div>
        </div>
      </article>
    </section>

    <div v-show="showCourseModal" class="fixed inset-0 z-50 flex items-start justify-center overflow-auto bg-[#0b2238]/40 p-8" data-testid="course-modal">
      <div class="w-full max-w-[720px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-start justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <div class="flex items-center gap-2"><h3 class="text-[14px] font-semibold text-[#17344f]">新增课程</h3><span class="rounded-sm border border-[#cfe1f3] bg-[#f4f9ff] px-1.5 py-0.5 text-[9px] text-[#1d67a7]">{{ overview ? `${overview.academicYear} · ${overview.versionNo}` : '当前课程体系' }}</span></div>
            <p class="mt-1 text-[10px] text-[#8a99a7]">新增课程默认进入「草稿」状态，保存后可在课程目录中继续维护知识技能点</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" data-testid="course-modal-close" @click="showCourseModal = false">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="grid max-h-[66vh] grid-cols-2 gap-3.5 overflow-y-auto px-5 py-4" data-testid="course-form" @submit.prevent="submitCourse">
          <label class="text-[10px] font-medium text-[#5b7286]">课程名称 *<input v-model="courseForm.courseName" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="course-name" /></label>
          <label class="text-[10px] font-medium text-[#5b7286]">课程编码 *<input v-model="courseForm.courseCode" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 font-mono text-[11px] outline-none" data-testid="course-code" /></label>
          <label class="text-[10px] font-medium text-[#5b7286]">课程目录<select v-model="courseForm.catalog" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2 text-[11px] outline-none" data-testid="course-catalog"><option v-for="catalog in CATALOGS" :key="catalog.code" :value="catalog.code">{{ catalog.label }}</option></select></label>
          <label class="text-[10px] font-medium text-[#5b7286]">开课学期<input v-model="courseForm.semester" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="course-semester" /></label>
          <label class="text-[10px] font-medium text-[#5b7286]">学分<input v-model="courseForm.credits" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="course-credits" /></label>
          <label class="text-[10px] font-medium text-[#5b7286]">学时<input v-model="courseForm.hours" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="course-hours" /></label>
          <label class="col-span-2 text-[10px] font-medium text-[#5b7286]">课程负责人<input v-model="courseForm.owner" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="course-owner" /></label>
          <label class="col-span-2 text-[10px] font-medium text-[#5b7286]">课程定位与能力目标<textarea v-model="courseForm.positioningGoal" class="mt-1.5 w-full rounded border border-[#d5e0ea] px-2.5 py-2 text-[11px] outline-none" rows="3" data-testid="course-goal"></textarea></label>
          <div class="col-span-2" data-testid="course-syllabus">
            <div class="flex items-center justify-between">
              <span class="text-[10px] font-medium text-[#5b7286]">课程大纲（教学单元）</span>
              <button class="text-[9px] text-[#236a9b] hover:underline" type="button" data-testid="syllabus-add-unit" @click="addSyllabusUnit">添加教学单元</button>
            </div>
            <div v-for="(unit, index) in syllabus" :key="index" class="mt-2 flex gap-2">
              <input v-model="unit.unitName" class="h-8 flex-1 rounded border border-[#d5e0ea] px-2 text-[10px] outline-none" :data-testid="`syllabus-unit-name-${index}`" placeholder="教学单元名称" />
              <input v-model="unit.content" class="h-8 flex-1 rounded border border-[#d5e0ea] px-2 text-[10px] outline-none" :data-testid="`syllabus-unit-content-${index}`" placeholder="教学内容" />
              <input v-model.number="unit.hours" class="h-8 w-[72px] rounded border border-[#d5e0ea] px-2 text-[10px] outline-none" :data-testid="`syllabus-unit-hours-${index}`" placeholder="学时" type="number" />
              <button class="text-[9px] text-[#b91c1c]" type="button" @click="removeSyllabusUnit(index)">删除</button>
            </div>
          </div>
          <p v-if="courseError" class="col-span-2 text-[10px] text-[#b91c1c]" data-testid="course-form-error">{{ courseError }}</p>
          <div class="col-span-2 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284]" type="button" @click="showCourseModal = false">取消</button>
            <button class="h-8 rounded bg-[#0f5b95] px-4 text-[10px] font-medium text-white" type="submit" data-testid="course-submit">保存并创建课程</button>
          </div>
        </form>
      </div>
    </div>

    <div v-show="showSkillModal" class="fixed inset-0 z-50 flex items-start justify-center overflow-auto bg-[#0b2238]/40 p-8" data-testid="skill-point-modal">
      <div class="w-full max-w-[680px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-start justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <div class="flex items-center gap-2"><h3 class="text-[14px] font-semibold text-[#17344f]">新增知识技能点</h3><span class="rounded-sm border border-[#cfe1f3] bg-[#f4f9ff] px-1.5 py-0.5 text-[9px] text-[#1d67a7]">{{ selectedCourse?.courseName ?? '当前课程' }}</span></div>
            <p class="mt-1 text-[10px] text-[#8a99a7]">技能点将挂载到当前课程，保存后自动参与知识图谱与产业技能标签对齐</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" data-testid="skill-point-modal-close" @click="showSkillModal = false">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="grid max-h-[66vh] grid-cols-2 gap-3.5 overflow-y-auto px-5 py-4" data-testid="skill-point-form" @submit.prevent="submitSkillPoint">
          <label class="text-[10px] font-medium text-[#5b7286]">技能点编码 *<input v-model="skillForm.skillPointCode" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 font-mono text-[11px] outline-none" data-testid="skill-point-code" /></label>
          <label class="text-[10px] font-medium text-[#5b7286]">所属模块<input v-model="skillForm.moduleName" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="skill-point-module" /></label>
          <label class="col-span-2 text-[10px] font-medium text-[#5b7286]">知识技能点名称 *<input v-model="skillForm.pointName" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2.5 text-[11px] outline-none" data-testid="skill-point-name" /></label>
          <label class="col-span-2 text-[10px] font-medium text-[#5b7286]">能力目标<textarea v-model="skillForm.abilityGoal" class="mt-1.5 w-full rounded border border-[#d5e0ea] px-2.5 py-2 text-[11px] outline-none" rows="2" data-testid="skill-point-goal"></textarea></label>
          <label class="text-[10px] font-medium text-[#5b7286]">布鲁姆层级<select v-model="skillForm.bloomLevel" class="mt-1.5 h-8 w-full rounded border border-[#d5e0ea] px-2 text-[11px] outline-none" data-testid="skill-point-bloom"><option value="">未设置</option><option v-for="level in BLOOM_LEVELS" :key="level.code" :value="level.code">{{ level.label }}</option></select></label>
          <fieldset class="col-span-2" data-testid="skill-point-tags">
            <legend class="text-[10px] font-medium text-[#5b7286]">关联技能标签（可多选）</legend>
            <div class="mt-1.5 flex flex-wrap gap-2">
              <label v-for="tag in tagOptions" :key="tag.id" class="flex items-center gap-1.5 rounded border border-[#d7e2ec] bg-[#f9fbfd] px-2 py-1 text-[9px] text-[#4c6579]">
                <input v-model="skillForm.tagSyncIds" class="accent-[#0f5b96]" type="checkbox" :value="tag.id" :data-testid="`tag-option-${tag.id}`" />
                {{ tag.tagName }}（{{ tag.tagType }}）
              </label>
              <p v-if="tagOptions.length === 0" class="text-[9px] text-[#93a1b1]">暂无已同步标签，请先同步产业技能标签</p>
            </div>
          </fieldset>
          <p v-if="skillError" class="col-span-2 text-[10px] text-[#b91c1c]" data-testid="skill-point-form-error">{{ skillError }}</p>
          <div class="col-span-2 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284]" type="button" @click="showSkillModal = false">取消</button>
            <button class="h-8 rounded bg-[#0f5b95] px-4 text-[10px] font-medium text-white" type="submit" data-testid="skill-point-submit">保存技能点</button>
          </div>
        </form>
      </div>
    </div>

    <div v-show="showUpdateModal" class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6" data-testid="update-task-modal">
      <div class="w-full max-w-[520px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div><h3 class="text-[14px] font-semibold text-[#17344f]">发起课程更新</h3><p class="mt-0.5 text-[10px] text-[#8a99a7]">提交后生成课程更新任务，并记录到当前课程</p></div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" @click="showUpdateModal = false">
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" @submit.prevent="submitUpdateTask">
          <div class="grid grid-cols-2 gap-3">
            <label class="col-span-2 text-[10px] font-medium text-[#536b7e]">课程<input :value="selectedCourse?.courseName ?? ''" readonly class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-[#f5f7f9] px-2.5 text-[10px] text-[#7b8b9a] outline-none" /></label>
            <label class="text-[10px] font-medium text-[#536b7e]">更新类型<select v-model="updateForm.updateType" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] outline-none" data-testid="update-task-type"><option>课程内容更新</option><option>技能点更新</option><option>实践项目更新</option></select></label>
            <label class="text-[10px] font-medium text-[#536b7e]">期望完成时间<input v-model="updateForm.dueDate" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] outline-none" type="date" data-testid="update-task-due" /></label>
            <label class="col-span-2 text-[10px] font-medium text-[#536b7e]">更新说明<textarea v-model="updateForm.description" class="mt-1.5 w-full rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[10px] outline-none" rows="3" placeholder="说明需要更新的内容、依据与预期成果" data-testid="update-task-desc"></textarea></label>
            <p v-if="updateError" class="col-span-2 text-[9px] text-[#b91c1c]" data-testid="update-task-error">{{ updateError }}</p>
          </div>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284]" type="button" @click="showUpdateModal = false">取消</button>
            <button class="h-8 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white disabled:opacity-60" type="submit" :disabled="submittingUpdate" data-testid="update-task-submit">提交更新任务</button>
          </div>
        </form>
      </div>
    </div>
    <div v-show="showSyllabusPreview" class="fixed inset-0 z-50 flex items-start justify-center overflow-auto bg-[#0b2238]/40 p-8" data-testid="syllabus-preview-modal">
      <div class="w-full max-w-[860px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">课程大纲预览</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">
              {{ overview?.majorName ?? '当前课程体系' }} {{ overview?.academicYear ?? '' }} {{ overview?.versionNo ?? '' }} · 只读预览，不修改课程数据
            </p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" data-testid="syllabus-preview-close" @click="showSyllabusPreview = false">
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <div class="max-h-[70vh] space-y-4 overflow-auto p-5">
          <section v-for="group in groupedCourses" :key="group.code">
            <div class="mb-2 flex items-center gap-2 text-[10px] font-semibold text-[#2a4c66]">
              <span class="rounded-sm bg-[#eaf3fc] px-2 py-0.5 text-[#195d91]">{{ group.label }}</span>
              <span class="text-[9px] font-normal text-[#8a99a7]">{{ group.courses.length }} 门</span>
            </div>
            <p v-if="group.courses.length === 0" class="text-[9.5px] text-[#93a1b1]">暂无课程</p>
            <article v-for="course in group.courses" :key="course.id" class="mb-2 rounded-sm border border-[#e5edf4] bg-white px-3 py-2.5">
              <div class="flex flex-wrap items-baseline justify-between gap-2">
                <div class="text-[11.5px] font-semibold text-[#173650]">
                  {{ course.courseName }}
                  <span class="ml-1 text-[9px] font-normal text-[#8c9aa8]">{{ course.courseCode }}</span>
                </div>
                <div class="text-[9px] text-[#5b7286]">{{ course.credits ?? '-' }} 学分 · {{ course.hours ?? '-' }} 学时 · {{ course.semester ?? '—' }}</div>
              </div>
              <p class="mt-1 text-[9px] leading-5 text-[#667b8d]">{{ course.positioningGoal || '未填写课程定位与能力目标' }}</p>
              <table v-if="course.syllabus.length > 0" class="mt-2 w-full border-collapse text-[9px]">
                <thead>
                  <tr class="bg-[#f5f9fc] text-[#5b7286]">
                    <th class="border border-[#e5edf4] px-2 py-1 text-left font-medium">教学单元</th>
                    <th class="border border-[#e5edf4] px-2 py-1 text-left font-medium">教学内容</th>
                    <th class="w-[60px] border border-[#e5edf4] px-2 py-1 text-right font-medium">学时</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="unit in course.syllabus" :key="`${course.id}-${unit.unitName}`">
                    <td class="border border-[#e5edf4] px-2 py-1 text-[#2a4c66]">{{ unit.unitName }}</td>
                    <td class="border border-[#e5edf4] px-2 py-1 text-[#667b8d]">{{ unit.content || '—' }}</td>
                    <td class="num border border-[#e5edf4] px-2 py-1 text-right text-[#2a4c66]">{{ unit.hours ?? '—' }}</td>
                  </tr>
                </tbody>
              </table>
              <p v-else class="mt-1.5 text-[9px] text-[#93a1b1]">暂无教学单元</p>
            </article>
          </section>
        </div>
        <div class="flex justify-end border-t border-[#e5edf4] px-5 py-3">
          <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284]" type="button" @click="showSyllabusPreview = false">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>


<style scoped>
.course-scroll {
  scrollbar-width: thin;
}
</style>
