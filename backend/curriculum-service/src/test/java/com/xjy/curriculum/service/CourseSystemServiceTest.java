package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CourseChangeLogCommand;
import com.xjy.curriculum.model.CourseSystemCommand;
import com.xjy.curriculum.model.CourseSystemEntity;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

import java.util.List;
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
 * T188：课程体系维护 Service 测试（AC-21）。
 * 新建必填校验、空目录、版本变更记录、按学年+版本筛选、维护留痕。
 * Implements: spec.md#REQ-16、AC-21；plan.md#3.2 `/api/v1/course-systems`。
 */
@DisplayName("CourseSystemService 课程体系维护（AC-21）")
class CourseSystemServiceTest {

    private CourseSystemMapper mapper;
    private CourseSystemService service;

    @BeforeEach
    void setUp() {
        mapper = mock(CourseSystemMapper.class);
        service = new CourseSystemService(mapper);
    }

    @Test
    @DisplayName("AC-21 新建课程体系：必填通过、空目录、生成版本变更记录")
    void ac21_createGeneratesEmptyCatalogAndVersionRecord() {
        CourseSystemCommand command =
                new CourseSystemCommand("软件工程", "2025-2026", "V1", "首版");
        when(mapper.findIdByUnique("软件工程", "2025-2026", "V1")).thenReturn(null);
        when(mapper.insert(any(CourseSystemEntity.class))).thenAnswer(invocation -> {
            CourseSystemEntity entity = invocation.getArgument(0);
            entity.setId(1L);
            return 1;
        });
        when(mapper.findById(1L)).thenReturn(
                new CourseSystemVO(1L, "软件工程", "2025-2026", "V1", "首版"));

        CourseSystemVO created = service.create(command, "9");

        assertThat(created).isEqualTo(
                new CourseSystemVO(1L, "软件工程", "2025-2026", "V1", "首版"));
        ArgumentCaptor<CourseChangeLogCommand> log =
                ArgumentCaptor.forClass(CourseChangeLogCommand.class);
        verify(mapper).insertChangeLog(log.capture());
        assertThat(log.getValue().refType()).isEqualTo("SYSTEM");
        assertThat(log.getValue().refId()).isEqualTo(1L);
        assertThat(log.getValue().changeType()).isEqualTo("CREATE");
        assertThat(log.getValue().changeSummary()).contains("软件工程", "2025-2026", "V1");
        assertThat(log.getValue().operator()).isEqualTo("9");
        verify(mapper, never()).update(any());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    @DisplayName("AC-21 专业名称/学年/版本号必填：缺失显式 400")
    void ac21_requiredFieldsAreValidated(String label, CourseSystemCommand command) {
        assertThatThrownBy(() -> service.create(command, "9"))
                .as(label)
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(mapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-21 同一专业+学年+版本重复：显式 409")
    void ac21_duplicateVersionIsRejected() {
        when(mapper.findIdByUnique("软件工程", "2025-2026", "V1")).thenReturn(8L);

        assertThatThrownBy(() -> service.create(
                new CourseSystemCommand("软件工程", "2025-2026", "V1", null), "9"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("AC-21 按学年+版本筛选切换查看")
    void ac21_listFiltersByYearAndVersion() {
        when(mapper.count("2025-2026", "V2")).thenReturn(1L);
        when(mapper.list("2025-2026", "V2", 0, 20)).thenReturn(
                List.of(new CourseSystemVO(2L, "软件工程", "2025-2026", "V2", null)));

        PageVO<CourseSystemVO> result = service.list("2025-2026", "V2", 1, 20);

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.records()).hasSize(1);
        assertThat(result.records().get(0).versionNo()).isEqualTo("V2");
        verify(mapper).list(eq("2025-2026"), eq("V2"), eq(0), eq(20));
    }

    @Test
    @DisplayName("AC-21 维护体系信息：更新并生成变更记录；不存在显式 404")
    void ac21_updateRecordsChangeAndMissingIsNotFound() {
        when(mapper.findById(3L)).thenReturn(
                new CourseSystemVO(3L, "软件工程", "2025-2026", "V1", null));
        when(mapper.findIdByUnique("软件工程", "2025-2026", "V1")).thenReturn(3L);

        service.update(3L, new CourseSystemCommand("软件工程", "2025-2026", "V1", "备注"),
                "9");

        ArgumentCaptor<CourseChangeLogCommand> log =
                ArgumentCaptor.forClass(CourseChangeLogCommand.class);
        verify(mapper).insertChangeLog(log.capture());
        assertThat(log.getValue().changeType()).isEqualTo("UPDATE");

        when(mapper.findById(99L)).thenReturn(null);
        assertThatThrownBy(() -> service.update(99L,
                new CourseSystemCommand("软件工程", "2025-2026", "V1", null), "9"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private static Stream<Arguments> invalidCommands() {
        return Stream.of(
                Arguments.of("专业名称为空",
                        new CourseSystemCommand(" ", "2025-2026", "V1", null)),
                Arguments.of("学年为空",
                        new CourseSystemCommand("软件工程", null, "V1", null)),
                Arguments.of("版本号为空",
                        new CourseSystemCommand("软件工程", "2025-2026", "", null)));
    }
}
