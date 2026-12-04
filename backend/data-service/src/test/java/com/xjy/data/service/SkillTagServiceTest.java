package com.xjy.data.service;

import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.SkillTagCommand;
import com.xjy.data.model.SkillTagEntity;
import com.xjy.data.model.SkillTagVO;
import com.xjy.data.mq.TagChangedPublisher;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T125：标准技能标签维护测试（列表搜索筛选、新增/修改即刻生效无审核、类型×分类两维度、启用/停用、热度同口径）。
 * Implements: spec.md#REQ-07、AC-08、ASM-10；plan.md#3.2 /api/v1/skill-tags；db-design.md#TABLE-20。
 */
class SkillTagServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 27);
    private static final LocalDate CURRENT_START = TODAY.minusYears(1);
    private static final LocalDate PREVIOUS_START = TODAY.minusYears(2);

    private final SkillTagMapper mapper = mock(SkillTagMapper.class);
    private final TagChangedPublisher tagChangedPublisher = mock(TagChangedPublisher.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private SkillTagService service;

    @BeforeEach
    void setUp() {
        service = new SkillTagService(mapper, new SkillHeatCalculator(0.4, 0.3, 0.3),
                tagChangedPublisher, clock);
    }

    @Test
    @DisplayName("AC-08 新增“工具”类标准技能标签：保存即刻生效、可被检索，无审核/待审状态")
    void ac08_createToolTag_takesEffectImmediately() {
        when(mapper.findIdByCode("TOOL-LLM")).thenReturn(null);
        doAnswer(invocation -> {
            SkillTagEntity entity = invocation.getArgument(0);
            entity.setId(9L);
            return 1;
        }).when(mapper).insert(any(SkillTagEntity.class));

        SkillTagVO created = service.create(
                new SkillTagCommand("TOOL-LLM", "大模型", "工具", "AI平台", null));

        assertThat(created.id()).isEqualTo(9L);
        assertThat(created.tagCode()).isEqualTo("TOOL-LLM");
        assertThat(created.tagName()).isEqualTo("大模型");
        assertThat(created.tagType()).isEqualTo("工具");
        assertThat(created.category()).isEqualTo("AI平台");
        assertThat(created.status()).isEqualTo("ACTIVE");
        verify(mapper).insert(any(SkillTagEntity.class));

        SkillTagEntity stored = new SkillTagEntity();
        stored.setId(9L);
        stored.setTagCode("TOOL-LLM");
        stored.setTagName("大模型");
        stored.setTagType("工具");
        stored.setCategory("AI平台");
        stored.setStatus("ACTIVE");
        when(mapper.count("大模型", null, null, null)).thenReturn(1L);
        when(mapper.page("大模型", null, null, null, 10, 0)).thenReturn(List.of(stored));
        when(mapper.findHeatStats(List.of(9L), CURRENT_START, PREVIOUS_START)).thenReturn(List.of());
        when(mapper.findBaseline(CURRENT_START))
                .thenReturn(new SkillTagMapper.SkillHeatBaseline(0, null, 0));

        PageVO<SkillTagVO> page = service.list("大模型", null, null, null, 1, 10);

        assertThat(page.total()).isEqualTo(1L);
        assertThat(page.records()).singleElement()
                .satisfies(tag -> assertThat(tag.tagName()).isEqualTo("大模型"));
    }

    @Test
    @DisplayName("AC-08 修改标签：修改后统计口径随之反映，保存即刻生效")
    void ac08_updateTag_takesEffectImmediately() {
        SkillTagEntity existing = tag(3L, "SK-001", "Java", "技能", "后端", "ACTIVE");
        when(mapper.findById(3L)).thenReturn(existing);
        when(mapper.findIdByCode("SK-001")).thenReturn(3L);

        SkillTagVO updated = service.update(3L,
                new SkillTagCommand("SK-001", "Java 开发", "技能", "服务端开发", "DISABLED"));

        assertThat(updated.tagName()).isEqualTo("Java 开发");
        assertThat(updated.category()).isEqualTo("服务端开发");
        assertThat(updated.status()).isEqualTo("DISABLED");
        verify(mapper).update(any(SkillTagEntity.class));
        verify(tagChangedPublisher).publishModified(3L);
    }

    @Test
    @DisplayName("AC-08 两维度并存：同一独立分类可存在于不同类型（技能/工具/工程能力），互不覆盖")
    void ac08_tagTypeAndCategoryAreIndependentDimensions() {
        when(mapper.findIdByCode(anyString())).thenReturn(null);
        doAnswer(invocation -> {
            ((SkillTagEntity) invocation.getArgument(0)).setId(1L);
            return 1;
        }).when(mapper).insert(any(SkillTagEntity.class));

        service.create(new SkillTagCommand("SK-AI", "模型训练", "技能", "AI", null));
        service.create(new SkillTagCommand("EN-AI", "MLOps", "工程能力", "AI", null));

        verify(mapper, org.mockito.Mockito.times(2)).insert(any(SkillTagEntity.class));
    }

    @Test
    @DisplayName("AC-08 启用/停用：状态保存即生效，仅允许 ACTIVE/DISABLED")
    void ac08_toggleStatus_effectiveImmediately() {
        SkillTagEntity existing = tag(4L, "SK-002", "Spring", "技能", "后端", "ACTIVE");
        when(mapper.findById(4L)).thenReturn(existing);
        when(mapper.findIdByCode("SK-002")).thenReturn(4L);

        SkillTagVO disabled = service.update(4L,
                new SkillTagCommand("SK-002", "Spring", "技能", "后端", "DISABLED"));

        assertThat(disabled.status()).isEqualTo("DISABLED");
        verify(mapper).update(existing);
        assertThat(existing.getStatus()).isEqualTo("DISABLED");
        verify(tagChangedPublisher).publishModified(4L);
    }

    @Test
    @DisplayName("AC-08 标签列表：按名称/编码搜索、按分类/状态/类型筛选并分页")
    void ac08_list_searchAndFilter() {
        SkillTagEntity java = tag(1L, "SK-001", "Java", "技能", "后端", "ACTIVE");
        when(mapper.count("Java", "后端", "ACTIVE", "技能")).thenReturn(1L);
        when(mapper.page("Java", "后端", "ACTIVE", "技能", 5, 5)).thenReturn(List.of(java));
        when(mapper.findHeatStats(List.of(1L), CURRENT_START, PREVIOUS_START)).thenReturn(List.of());
        when(mapper.findBaseline(CURRENT_START))
                .thenReturn(new SkillTagMapper.SkillHeatBaseline(0, null, 0));

        PageVO<SkillTagVO> page = service.list("Java", "后端", "ACTIVE", "技能", 2, 5);

        assertThat(page.total()).isEqualTo(1L);
        assertThat(page.records()).singleElement().satisfies(tag -> {
            assertThat(tag.tagCode()).isEqualTo("SK-001");
            assertThat(tag.tagName()).isEqualTo("Java");
            assertThat(tag.category()).isEqualTo("后端");
            assertThat(tag.status()).isEqualTo("ACTIVE");
        });
        verify(mapper).count("Java", "后端", "ACTIVE", "技能");
        verify(mapper).page("Java", "后端", "ACTIVE", "技能", 5, 5);
    }

    @Test
    @DisplayName("ASM-10 列表热度指数/同比与看板技能热度同口径（频次+薪资溢价+增速加权，0-100）")
    void asm10_listHeatIndex_sameCaliberAsDashboard() {
        SkillTagEntity java = tag(1L, "SK-001", "Java", "技能", "后端", "ACTIVE");
        SkillTagEntity git = tag(2L, "TOOL-001", "Git", "工具", "协作", "ACTIVE");
        when(mapper.count(null, null, null, null)).thenReturn(2L);
        when(mapper.page(null, null, null, null, 10, 0)).thenReturn(List.of(java, git));
        when(mapper.findHeatStats(List.of(1L, 2L), CURRENT_START, PREVIOUS_START)).thenReturn(List.of(
                new SkillTagMapper.TagHeatStat(1L, 12L, 10L, 5L, 20000.0),
                new SkillTagMapper.TagHeatStat(2L, 3L, 0L, 2L, null)));
        when(mapper.findBaseline(CURRENT_START))
                .thenReturn(new SkillTagMapper.SkillHeatBaseline(10L, 10000.0, 10L));

        PageVO<SkillTagVO> page = service.list(null, null, null, null, 1, 10);

        assertThat(page.records()).hasSize(2);
        assertThat(page.records().get(0).relatedJobCount()).isEqualTo(12L);
        assertThat(page.records().get(0).yoy()).isEqualTo(100.0);
        assertThat(page.records().get(0).heatIndex()).isEqualTo(100.0);
        assertThat(page.records().get(1).yoy()).isEqualTo(-100.0);
        assertThat(page.records().get(1).heatIndex()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("AC-08 当期窗口无岗位数据：同比显式无法计算，不显示 -100%")
    void ac08_noCurrentData_yoyNotComputable() {
        SkillTagEntity java = tag(1L, "SK-001", "Java", "技能", "后端", "ACTIVE");
        when(mapper.count(null, null, null, null)).thenReturn(1L);
        when(mapper.page(null, null, null, null, 10, 0)).thenReturn(List.of(java));
        when(mapper.findHeatStats(List.of(1L), CURRENT_START, PREVIOUS_START)).thenReturn(List.of(
                new SkillTagMapper.TagHeatStat(1L, 12L, 0L, 6L, null)));
        when(mapper.findBaseline(CURRENT_START))
                .thenReturn(new SkillTagMapper.SkillHeatBaseline(0, null, 0));

        PageVO<SkillTagVO> page = service.list(null, null, null, null, 1, 10);

        assertThat(page.records()).singleElement()
                .satisfies(tag -> assertThat(tag.yoy()).isNull());
    }

    @Test
    @DisplayName("AC-08 列表查询参数空串归一为不过滤，避免生成无效条件")
    void ac08_list_blankFiltersNormalized() {
        when(mapper.count(null, null, null, null)).thenReturn(0L);

        PageVO<SkillTagVO> page = service.list("  ", " ", "", " ", 1, 10);

        assertThat(page.records()).isEmpty();
        verify(mapper).count(null, null, null, null);
        verify(mapper, never()).page(any(), any(), any(), any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("AC-08 非法标签类型/状态/必填缺失：显式 400，不落库")
    void ac08_invalidCommand_rejected() {
        assertThatThrownBy(() -> service.create(new SkillTagCommand("SK-X", "X", "未知类型", "分类", null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.create(new SkillTagCommand("SK-X", "X", "技能", "分类", "PENDING")))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.create(new SkillTagCommand(" ", "X", "技能", "分类", null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.create(new SkillTagCommand("SK-X", " ", "技能", "分类", null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.create(new SkillTagCommand("SK-X", "X", "技能", " ", null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(mapper, never()).insert(any(SkillTagEntity.class));
    }

    @Test
    @DisplayName("AC-08 标签编码唯一：新增重复编码显式 409")
    void ac08_duplicateTagCode_rejected() {
        when(mapper.findIdByCode("SK-001")).thenReturn(7L);

        assertThatThrownBy(() -> service.create(new SkillTagCommand("SK-001", "Java", "技能", "后端", null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(mapper, never()).insert(any(SkillTagEntity.class));
    }

    @Test
    @DisplayName("AC-08 修改不存在的标签：显式 404")
    void ac08_updateMissingTag_notFound() {
        when(mapper.findById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.update(99L,
                new SkillTagCommand("SK-099", "缺失", "技能", "后端", null)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(mapper, never()).update(any(SkillTagEntity.class));
    }

    @Test
    @DisplayName("AC-08 修改为已被其他标签占用的编码：显式 409")
    void ac08_updateToDuplicateCode_rejected() {
        SkillTagEntity existing = tag(5L, "SK-005", "Redis", "技能", "后端", "ACTIVE");
        when(mapper.findById(5L)).thenReturn(existing);
        when(mapper.findIdByCode("SK-001")).thenReturn(1L);

        assertThatThrownBy(() -> service.update(5L,
                new SkillTagCommand("SK-001", "Redis", "技能", "后端", "ACTIVE")))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(mapper, never()).update(any(SkillTagEntity.class));
    }

    @Test
    @DisplayName("AC-08 分页参数非法：显式 400，不静默返回空页")
    void ac08_invalidPaging_rejected() {
        assertThatThrownBy(() -> service.list(null, null, null, null, 0, 10))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.list(null, null, null, null, 1, 0))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    private static SkillTagEntity tag(Long id, String code, String name, String type,
                                      String category, String status) {
        SkillTagEntity entity = new SkillTagEntity();
        entity.setId(id);
        entity.setTagCode(code);
        entity.setTagName(name);
        entity.setTagType(type);
        entity.setCategory(category);
        entity.setStatus(status);
        return entity;
    }
}
