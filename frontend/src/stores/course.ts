import { computed, reactive, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  createCourse,
  createCourseSystem,
  createSkillPoint,
  createSuggestionFromPrompt,
  exportCourseSyllabus as exportCourseSyllabusApi,
  exportSystemSyllabus as exportSystemSyllabusApi,
  fetchCourseOverview,
  fetchCourseSystems,
  fetchCourses,
  fetchSkillPoints,
  fetchTagOptions,
  fetchUpdatePrompts,
  rebuildUpdatePrompts,
  syncIndustryTags,
  updateCourse,
  updateSkillPoint,
  type CourseCommand,
  type CourseOverviewVO,
  type CourseQuery,
  type CourseSystemCommand,
  type CourseSystemVO,
  type CourseVO,
  type SkillPointCommand,
  type SkillPointVO,
  type SyllabusExportFormat,
  type TagSyncOptionVO,
  type UpdatePromptVO
} from '../api/courses'
import { ApiError } from '../types/api'

/**
 * 课程体系维护 Store：体系/课程/技能点/概览/更新提示/标签候选的加载与维护编排。
 * 不写业务规则（必填校验、六状态文案由后端返回），统一错误文案与 traceId。
 * Implements: spec.md#REQ-16~18、REQ-52~54；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

export const useCourseStore = defineStore('course', () => {
  const systemQuery = reactive<{ academicYear: string; versionNo: string }>({
    academicYear: '',
    versionNo: ''
  })
  const courseQuery = reactive<{ keyword: string; catalog: CourseQuery['catalog'] }>({
    keyword: '',
    catalog: ''
  })
  const systems = ref<CourseSystemVO[]>([])
  const selectedSystemId = ref<number | null>(null)
  const overview = ref<CourseOverviewVO | null>(null)
  const courses = ref<CourseVO[]>([])
  const selectedCourseId = ref<number | null>(null)
  const skillPoints = ref<SkillPointVO[]>([])
  const prompts = ref<UpdatePromptVO[]>([])
  const tagOptions = ref<TagSyncOptionVO[]>([])
  const suggestionNos = ref<Record<string, string>>({})
  const loading = ref(false)
  const error = ref('')

  const selectedCourse = computed(
    () => courses.value.find((course) => course.id === selectedCourseId.value) ?? null
  )

  async function guard<T>(action: () => Promise<T>): Promise<T | null> {
    loading.value = true
    error.value = ''
    try {
      return await action()
    } catch (cause) {
      error.value =
        cause instanceof ApiError ? cause.message : '系统繁忙，请稍后重试'
      return null
    } finally {
      loading.value = false
    }
  }

  async function loadSystems(): Promise<void> {
    const page = await guard(() =>
      fetchCourseSystems({
        academicYear: systemQuery.academicYear || undefined,
        versionNo: systemQuery.versionNo || undefined,
        page: 1,
        pageSize: 50
      })
    )
    if (!page) {
      return
    }
    systems.value = page.records
    if (systems.value.length === 0) {
      selectedSystemId.value = null
      overview.value = null
      courses.value = []
      return
    }
    if (selectedSystemId.value === null) {
      await selectSystem(systems.value[0].id)
    }
  }

  async function selectSystem(systemId: number): Promise<void> {
    selectedSystemId.value = systemId
    selectedCourseId.value = null
    skillPoints.value = []
    await Promise.all([loadOverview(), loadCourses()])
  }

  async function loadOverview(): Promise<void> {
    if (selectedSystemId.value === null) {
      overview.value = null
      return
    }
    overview.value = await guard(() => fetchCourseOverview(selectedSystemId.value as number))
  }

  async function loadCourses(): Promise<void> {
    if (selectedSystemId.value === null) {
      courses.value = []
      return
    }
    const page = await guard(() =>
      fetchCourses(selectedSystemId.value as number, {
        keyword: courseQuery.keyword || undefined,
        catalog: courseQuery.catalog || undefined,
        page: 1,
        pageSize: 200
      })
    )
    if (page) {
      courses.value = page.records
      // 原型默认展示第一门课程详情：仅在未选中课程时自动选中首条（用户 2026-12-04 裁决）。
      if (selectedCourseId.value === null && courses.value.length > 0) {
        selectedCourseId.value = courses.value[0].id
        await loadSkillPoints()
      }
    }
  }

  async function createSystem(command: CourseSystemCommand): Promise<boolean> {
    const created = await guard(() => createCourseSystem(command))
    if (!created) {
      return false
    }
    await loadSystems()
    await selectSystem(created.id)
    return true
  }

  async function selectCourse(courseId: number): Promise<void> {
    selectedCourseId.value = courseId
    await loadSkillPoints()
  }

  async function loadSkillPoints(): Promise<void> {
    if (selectedCourseId.value === null) {
      skillPoints.value = []
      return
    }
    skillPoints.value =
      (await guard(() => fetchSkillPoints(selectedCourseId.value as number))) ?? []
  }

  async function saveCourse(command: CourseCommand, courseId?: number): Promise<boolean> {
    const savingId = courseId
    const saved = await guard(() =>
      savingId === undefined
        ? createCourse(selectedSystemId.value as number, command)
        : updateCourse(savingId, command)
    )
    if (!saved) {
      return false
    }
    await Promise.all([loadCourses(), loadOverview()])
    if (savingId === undefined) {
      // 新建课程后自动选中，便于立即在该课程下维护知识技能点。
      await selectCourse(saved.id)
    }
    return true
  }

  async function saveSkillPoint(
    command: SkillPointCommand,
    skillPointId?: number
  ): Promise<boolean> {
    const saved = await guard(() =>
      skillPointId === undefined
        ? createSkillPoint(selectedCourseId.value as number, command)
        : updateSkillPoint(skillPointId, command)
    )
    if (!saved) {
      return false
    }
    await Promise.all([loadSkillPoints(), loadOverview()])
    return true
  }

  /** 技能点关联标签候选：标准标签与产业标签合并，同名优先标准标签（覆盖口径以 STD 为准）。 */
  async function loadTagOptions(): Promise<void> {
    const options = await guard(() =>
      Promise.all([fetchTagOptions('STD'), fetchTagOptions('INDUSTRY')])
    )
    if (!options) {
      tagOptions.value = []
      return
    }
    const byName = new Map<string, TagSyncOptionVO>()
    for (const tag of options.flat()) {
      const key = tag.tagName.trim().toLowerCase()
      if (!byName.has(key)) {
        byName.set(key, tag)
      }
    }
    tagOptions.value = [...byName.values()]
  }

  async function loadPrompts(): Promise<void> {
    prompts.value = (await guard(() => fetchUpdatePrompts())) ?? []
  }

  async function syncTags(): Promise<number> {
    const result = await guard(() => syncIndustryTags())
    if (!result) {
      return 0
    }
    await Promise.all([loadTagOptions(), loadPrompts(), loadOverview()])
    return result.synced
  }

  /** 同步后重建更新提示：命中后端 rebuild 接口，成功后刷新提示与概览。 */
  async function rebuildPrompts(): Promise<boolean> {
    const done = await guard(() => rebuildUpdatePrompts())
    if (done === null) {
      return false
    }
    await Promise.all([loadPrompts(), loadOverview()])
    return true
  }

  async function initialize(): Promise<void> {
    await loadSystems()
    await Promise.all([loadTagOptions(), loadPrompts()])
  }

  /** 导出单课程大纲；未选课程时显式提示，失败返回 null。 */
  async function exportCourseSyllabus(format: SyllabusExportFormat): Promise<Blob | null> {
    if (selectedCourseId.value === null) {
      error.value = '请先选择课程'
      return null
    }
    return guard(() => exportCourseSyllabusApi(selectedCourseId.value as number, format))
  }

  /** 导出整个课程体系大纲；未选体系时显式提示，失败返回 null。 */
  async function exportSystemSyllabus(format: SyllabusExportFormat): Promise<Blob | null> {
    if (selectedSystemId.value === null) {
      error.value = '请先选择课程体系'
      return null
    }
    return guard(() => exportSystemSyllabusApi(selectedSystemId.value as number, format))
  }

  /** 按更新提示生成专业调整建议，成功后按标签记录建议编号。 */
  async function createSuggestion(stdTagRef: string): Promise<string | null> {
    const created = await guard(() => createSuggestionFromPrompt(stdTagRef))
    if (!created) {
      return null
    }
    suggestionNos.value = { ...suggestionNos.value, [stdTagRef]: created.adjNo }
    return created.adjNo
  }

  return {
    systemQuery,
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
    loading,
    error,
    initialize,
    loadSystems,
    selectSystem,
    loadOverview,
    loadCourses,
    createSystem,
    selectCourse,
    loadSkillPoints,
    saveCourse,
    saveSkillPoint,
    loadTagOptions,
    loadPrompts,
    syncTags,
    rebuildPrompts,
    exportCourseSyllabus,
    exportSystemSyllabus,
    createSuggestion
  }
})
