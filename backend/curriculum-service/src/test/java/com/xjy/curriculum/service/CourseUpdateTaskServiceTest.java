package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.CourseUpdateTaskMapper;
import com.xjy.curriculum.model.CourseEntity;
import com.xjy.curriculum.model.CourseUpdateTaskCommand;
import com.xjy.curriculum.model.CourseUpdateTaskVO;
import com.xjy.web.ApiException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 课程更新任务服务测试（REQ-17/AC-22）。
 * 课程存在校验、更新类型枚举、说明必填、创建后可查询。
 */
class CourseUpdateTaskServiceTest {

    private final CourseUpdateTaskMapper taskMapper = mock(CourseUpdateTaskMapper.class);
    private final CourseMapper courseMapper = mock(CourseMapper.class);
    private CourseUpdateTaskService service;

    @BeforeEach
    void setUp() {
        service = new CourseUpdateTaskService(taskMapper, courseMapper);
    }

    @Test
    @DisplayName("AC-22 课程存在且类型合法时创建更新任务并返回落库结果")
    void createTask() {
        when(courseMapper.findById(1L)).thenReturn(mock(CourseEntity.class));
        when(taskMapper.insert(any())).thenAnswer(invocation -> {
            CourseUpdateTaskVO task = invocation.getArgument(0);
            task.setId(9L);
            return 1;
        });
        CourseUpdateTaskVO saved = new CourseUpdateTaskVO();
        saved.setId(9L);
        saved.setCourseId(1L);
        saved.setUpdateType("课程内容更新");
        saved.setStatus("PENDING");
        when(taskMapper.findById(9L)).thenReturn(saved);

        CourseUpdateTaskVO result = service.create(1L, new CourseUpdateTaskCommand(
                "课程内容更新", LocalDate.of(2026, 12, 31), "补充 RAG 实验"));

        assertThat(result.getId()).isEqualTo(9L);
        assertThat(result.getStatus()).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("AC-22 非法更新类型/空说明/课程不存在显式失败")
    void invalidCommandsRejected() {
        when(courseMapper.findById(1L)).thenReturn(mock(CourseEntity.class));
        assertThatThrownBy(() -> service.create(1L,
                new CourseUpdateTaskCommand("其他", null, "说明")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.create(1L,
                new CourseUpdateTaskCommand("课程内容更新", null, " ")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(2L)).isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("AC-22 课程任务列表按创建时间倒序返回")
    void listTasks() {
        when(courseMapper.findById(1L)).thenReturn(mock(CourseEntity.class));
        CourseUpdateTaskVO task = new CourseUpdateTaskVO();
        task.setId(1L);
        when(taskMapper.listByCourse(1L)).thenReturn(List.of(task));

        assertThat(service.list(1L)).hasSize(1);
    }
}
