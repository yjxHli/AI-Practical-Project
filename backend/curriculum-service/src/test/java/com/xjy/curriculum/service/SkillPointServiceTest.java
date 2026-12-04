package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.SkillPointMapper;
import com.xjy.curriculum.model.CourseEntity;
import com.xjy.curriculum.model.SkillPointCommand;
import com.xjy.curriculum.model.SkillPointEntity;
import com.xjy.curriculum.model.SkillPointVO;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T192：知识技能点维护 Service 测试（AC-23）。
 * 编码/名称必填、布鲁姆层级、关联多标签、知识图谱写入。
 * Implements: spec.md#REQ-18、AC-23；plan.md#3.2 SkillPointCmd。
 */
@DisplayName("SkillPointService 知识技能点维护（AC-23）")
class SkillPointServiceTest {

    private SkillPointMapper skillPointMapper;
    private CourseMapper courseMapper;
    private SkillPointService service;

    @BeforeEach
    void setUp() {
        skillPointMapper = mock(SkillPointMapper.class);
        courseMapper = mock(CourseMapper.class);
        service = new SkillPointService(skillPointMapper, courseMapper);
        CourseEntity course = new CourseEntity();
        course.setId(1L);
        when(courseMapper.findById(1L)).thenReturn(course);
    }

    @Test
    @DisplayName("AC-23 新建技能点：关联多标签即刻写入知识图谱链接")
    void ac23_createLinksTagsIntoKnowledgeGraph() {
        SkillPointCommand command = command("SP01", "模块一", "掌握 JVM 内存模型",
                "APPLY", List.of(10L, 11L));
        when(skillPointMapper.findIdByCode(1L, "SP01")).thenReturn(null);
        when(skillPointMapper.countTagSyncByIds(List.of(10L, 11L))).thenReturn(2L);
        when(skillPointMapper.insert(any(SkillPointEntity.class))).thenAnswer(invocation -> {
            SkillPointEntity entity = invocation.getArgument(0);
            entity.setId(21L);
            return 1;
        });
        SkillPointEntity saved = new SkillPointEntity();
        saved.setId(21L);
        saved.setCourseId(1L);
        saved.setSkillPointCode("SP01");
        saved.setModuleName("模块一");
        saved.setPointName("掌握 JVM 内存模型");
        saved.setAbilityGoal("能分析内存溢出");
        saved.setBloomLevel("APPLY");
        when(skillPointMapper.findById(21L)).thenReturn(saved);
        when(skillPointMapper.findTagSyncIds(21L)).thenReturn(List.of(10L, 11L));

        SkillPointVO created = service.create(1L, command);

        assertThat(created.id()).isEqualTo(21L);
        assertThat(created.bloomLevel()).isEqualTo("APPLY");
        assertThat(created.bloomLabel()).isEqualTo("应用");
        assertThat(created.tagSyncIds()).containsExactly(10L, 11L);
        verify(skillPointMapper, times(2)).insertTagLink(eq(21L), anyLong());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCommands")
    @DisplayName("AC-23 技能点编码/名称必填：缺失显式 400")
    void ac23_requiredFieldsAreValidated(String label, SkillPointCommand command) {
        assertThatThrownBy(() -> service.create(1L, command))
                .as(label)
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(skillPointMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-23 布鲁姆层级非法：显式 400")
    void ac23_invalidBloomLevelIsRejected() {
        assertThatThrownBy(() -> service.create(1L,
                command("SP01", null, "名称", "UNKNOWN", List.of())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }

    @Test
    @DisplayName("AC-23 关联未同步技能标签：显式 400，不建立链接")
    void ac23_unknownTagIsRejected() {
        when(skillPointMapper.findIdByCode(1L, "SP01")).thenReturn(null);
        when(skillPointMapper.countTagSyncByIds(List.of(10L, 99L))).thenReturn(1L);

        assertThatThrownBy(() -> service.create(1L,
                command("SP01", null, "名称", "APPLY", List.of(10L, 99L))))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(skillPointMapper, never()).insert(any());
        verify(skillPointMapper, never()).insertTagLink(anyLong(), anyLong());
    }

    @Test
    @DisplayName("AC-23 同课程技能点编码重复：显式 409")
    void ac23_duplicateCodeIsRejected() {
        when(skillPointMapper.findIdByCode(1L, "SP01")).thenReturn(5L);

        assertThatThrownBy(() -> service.create(1L,
                command("SP01", null, "名称", "APPLY", List.of())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("AC-23 维护技能点：重建标签关联，缺失技能点 404")
    void ac23_updateRebuildsTagLinksAndMissingIsNotFound() {
        SkillPointEntity existing = new SkillPointEntity();
        existing.setId(21L);
        existing.setCourseId(1L);
        existing.setSkillPointCode("SP01");
        when(skillPointMapper.findById(21L)).thenReturn(existing);
        when(skillPointMapper.findIdByCode(1L, "SP01")).thenReturn(21L);
        when(skillPointMapper.countTagSyncByIds(List.of(12L))).thenReturn(1L);
        when(skillPointMapper.findTagSyncIds(21L)).thenReturn(List.of(12L));
        when(skillPointMapper.update(any(SkillPointEntity.class))).thenAnswer(invocation -> {
            SkillPointEntity updated = invocation.getArgument(0);
            existing.setSkillPointCode(updated.getSkillPointCode());
            existing.setPointName(updated.getPointName());
            existing.setModuleName(updated.getModuleName());
            existing.setBloomLevel(updated.getBloomLevel());
            return 1;
        });

        SkillPointVO updated = service.update(21L,
                command("SP01", "模块二", "升级名称", "ANALYZE", List.of(12L)));

        assertThat(updated.bloomLabel()).isEqualTo("分析");
        verify(skillPointMapper).deleteTagLinks(21L);
        verify(skillPointMapper).insertTagLink(21L, 12L);

        when(skillPointMapper.findById(99L)).thenReturn(null);
        assertThatThrownBy(() -> service.update(99L,
                command("SP99", null, "名称", "APPLY", List.of())))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("AC-23 技能点列表：返回关联标签与层级标签")
    void ac23_listReturnsTags() {
        SkillPointEntity entity = new SkillPointEntity();
        entity.setId(21L);
        entity.setCourseId(1L);
        entity.setSkillPointCode("SP01");
        entity.setPointName("名称");
        entity.setBloomLevel("REMEMBER");
        when(skillPointMapper.listByCourse(1L)).thenReturn(List.of(entity));
        when(skillPointMapper.findTagSyncIds(21L)).thenReturn(List.of(10L));

        List<SkillPointVO> views = service.list(1L);

        assertThat(views).hasSize(1);
        assertThat(views.get(0).bloomLabel()).isEqualTo("识记");
        assertThat(views.get(0).tagSyncIds()).containsExactly(10L);
    }

    private static SkillPointCommand command(String code, String module, String name,
                                             String bloom, List<Long> tags) {
        return new SkillPointCommand(code, module, name, "能分析内存溢出", bloom, tags);
    }

    private static Stream<Arguments> invalidCommands() {
        return Stream.of(
                Arguments.of("技能点编码为空",
                        new SkillPointCommand(" ", null, "名称", null, null, List.of())),
                Arguments.of("技能点名称为空",
                        new SkillPointCommand("SP01", null, " ", null, null, List.of())));
    }
}
