package com.xjy.curriculum.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CourseChangeLogCommand;
import com.xjy.curriculum.model.CourseCommand;
import com.xjy.curriculum.model.CourseEntity;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.curriculum.model.CourseVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.curriculum.model.SyllabusUnit;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T190：课程维护 Service 测试（AC-22）。
 * 直接生效、必填校验、课程变更记录、目录/搜索与按单元大纲。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 CourseCmd/CourseVO。
 */
@DisplayName("CourseService 课程维护（AC-22）")
class CourseServiceTest {

    private CourseMapper courseMapper;
    private CourseSystemMapper courseSystemMapper;
    private CourseService service;

    @BeforeEach
    void setUp() {
        courseMapper = mock(CourseMapper.class);
        courseSystemMapper = mock(CourseSystemMapper.class);
        service = new CourseService(courseMapper, courseSystemMapper, new ObjectMapper());
        when(courseSystemMapper.findById(1L)).thenReturn(
                new CourseSystemVO(1L, "软件工程", "2025-2026", "V1", null));
    }

    @Test
    @DisplayName("AC-22 新建课程直接生效并生成课程变更记录（含按单元大纲）")
    void ac22_createIsEffectiveAndRecordsChange() {
        CourseCommand command = command("Java程序设计", "CS101", "CORE");
        when(courseMapper.findIdByCode(1L, "CS101")).thenReturn(null);
        AtomicReference<CourseEntity> saved = new AtomicReference<>();
        when(courseMapper.insert(any())).thenAnswer(invocation -> {
            CourseEntity entity = invocation.getArgument(0);
            entity.setId(11L);
            saved.set(entity);
            return 1;
        });
        when(courseMapper.findById(11L)).thenAnswer(invocation -> saved.get());

        CourseVO created = service.create(1L, command, "9");

        assertThat(created.id()).isEqualTo(11L);
        assertThat(created.catalog()).isEqualTo("CORE");
        assertThat(created.catalogLabel()).isEqualTo("专业核心课");
        assertThat(created.credits()).isEqualByComparingTo("3.5");
        assertThat(created.hours()).isEqualTo(48);
        assertThat(created.syllabus()).containsExactly(
                new SyllabusUnit("单元一", "Java 基础", 16));
        ArgumentCaptor<CourseChangeLogCommand> log =
                ArgumentCaptor.forClass(CourseChangeLogCommand.class);
        verify(courseSystemMapper).insertChangeLog(log.capture());
        assertThat(log.getValue().refType()).isEqualTo("COURSE");
        assertThat(log.getValue().refId()).isEqualTo(11L);
        assertThat(log.getValue().changeType()).isEqualTo("CREATE");
        assertThat(log.getValue().changeSummary()).contains("Java程序设计", "CS101");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    @DisplayName("AC-22 课程名称/编码/目录必填：缺失显式 400")
    void ac22_requiredFieldsAreValidated(String label, CourseCommand command) {
        assertThatThrownBy(() -> service.create(1L, command, "9"))
                .as(label)
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(courseMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-22 同一体系下课程编码重复：显式 409")
    void ac22_duplicateCodeIsRejected() {
        when(courseMapper.findIdByCode(1L, "CS101")).thenReturn(5L);

        assertThatThrownBy(() -> service.create(1L, command("Java程序设计", "CS101", "CORE"), "9"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("AC-22 维护课程：更新并生成变更记录；课程不存在 404")
    void ac22_updateRecordsChangeAndMissingIsNotFound() {
        CourseEntity existing = new CourseEntity();
        existing.setId(11L);
        existing.setCourseSystemId(1L);
        existing.setCatalog("CORE");
        when(courseMapper.findById(11L)).thenReturn(existing);
        when(courseMapper.findIdByCode(1L, "CS101")).thenReturn(11L);

        service.update(11L, command("Java程序设计", "CS101", "DIRECTION"), "9");

        verify(courseMapper).update(any());
        ArgumentCaptor<CourseChangeLogCommand> log =
                ArgumentCaptor.forClass(CourseChangeLogCommand.class);
        verify(courseSystemMapper).insertChangeLog(log.capture());
        assertThat(log.getValue().changeType()).isEqualTo("UPDATE");

        when(courseMapper.findById(99L)).thenReturn(null);
        assertThatThrownBy(() -> service.update(99L, command("X", "X1", "CORE"), "9"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("AC-22 按目录分组/名称编码搜索：筛选与分页参数下传")
    void ac22_listFiltersByCatalogAndKeyword() {
        CourseEntity row = new CourseEntity();
        row.setId(11L);
        row.setCourseSystemId(1L);
        row.setCourseName("Java程序设计");
        row.setCourseCode("CS101");
        row.setCatalog("CORE");
        row.setSyllabusJson("[]");
        when(courseMapper.count(1L, "CORE", "Java")).thenReturn(1L);
        when(courseMapper.list(1L, "CORE", "Java", 0, 20)).thenReturn(List.of(row));

        PageVO<CourseVO> page = service.list(1L, "CORE", "Java", 1, 20);

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.records()).hasSize(1);
        assertThat(page.records().get(0).catalogLabel()).isEqualTo("专业核心课");
        verify(courseMapper).list(eq(1L), eq("CORE"), eq("Java"), eq(0), eq(20));
    }

    @Test
    @DisplayName("AC-22 非法课程目录：显式 400")
    void ac22_invalidCatalogIsRejected() {
        assertThatThrownBy(() -> service.create(1L,
                new CourseCommand("Java", "CS101", "UNKNOWN", null, null, null, null, null, null),
                "9"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }

    private static CourseCommand command(String name, String code, String catalog) {
        return new CourseCommand(name, code, catalog, "2025-2026-1", new BigDecimal("3.5"),
                48, "张老师", "掌握 Java 开发能力",
                List.of(new SyllabusUnit("单元一", "Java 基础", 16)));
    }

    private static Stream<Arguments> invalidCommands() {
        return Stream.of(
                Arguments.of("课程名称为空",
                        new CourseCommand(" ", "CS101", "CORE", null, null, null, null, null, null)),
                Arguments.of("课程编码为空",
                        new CourseCommand("Java", null, "CORE", null, null, null, null, null, null)),
                Arguments.of("课程目录为空",
                        new CourseCommand("Java", "CS101", "", null, null, null, null, null, null)));
    }
}
