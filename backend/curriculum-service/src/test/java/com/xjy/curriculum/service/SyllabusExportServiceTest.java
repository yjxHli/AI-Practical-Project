package com.xjy.curriculum.service;

import com.alibaba.excel.EasyExcel;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CourseEntity;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T315：课程大纲预览与导出测试（AC-22）。
 * 预览复用 CourseVO.syllabus（课程接口已返回）；导出覆盖单课程/整体系 × PDF/Excel 四组合，
 * 非法格式 400、课程/体系不存在 404，Excel 回读校验课程信息与教学单元。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{cid}/syllabus/export`、`/course-systems/{id}/syllabus/export`（v3.42.0）。
 */
@DisplayName("SyllabusExportService 课程大纲导出（AC-22）")
class SyllabusExportServiceTest {

    private final CourseMapper courseMapper = mock(CourseMapper.class);
    private final CourseSystemMapper courseSystemMapper = mock(CourseSystemMapper.class);
    private SyllabusExportService service;

    @BeforeEach
    void setUp() {
        service = new SyllabusExportService(courseMapper, courseSystemMapper,
                new ObjectMapper(), new SyllabusExportRenderer());
    }

    private static CourseEntity course(long id, long systemId, String name, String code) {
        CourseEntity entity = new CourseEntity();
        entity.setId(id);
        entity.setCourseSystemId(systemId);
        entity.setCourseName(name);
        entity.setCourseCode(code);
        entity.setCatalog("CORE");
        entity.setSemester("2026-2027-1");
        entity.setCredits(new BigDecimal("3.5"));
        entity.setHours(48);
        entity.setOwner("张老师");
        entity.setPositioningGoal("掌握数据结构基础");
        entity.setSyllabusJson("[{\"unitName\":\"线性表\",\"content\":\"顺序表与链表\",\"hours\":8},"
                + "{\"unitName\":\"树\",\"content\":\"二叉树\",\"hours\":10}]");
        return entity;
    }

    private static CourseSystemVO system(long id) {
        return new CourseSystemVO(id, "软件工程", "2026-2027", "V1", null);
    }

    @Test
    @DisplayName("AC-22 单课程导出 PDF：返回 PDF 文件流与正确文件名")
    void ac22_exportCoursePdf() {
        when(courseMapper.findById(1L)).thenReturn(course(1L, 2L, "E2E 数据结构", "CS01"));

        SyllabusExportService.ExportFile file = service.exportCourse(1L, "pdf");

        assertThat(file.fileName()).isEqualTo("course-syllabus-CS01.pdf");
        assertThat(file.contentType()).isEqualTo("application/pdf");
        assertThat(new String(file.content(), 0, 4)).isEqualTo("%PDF");
    }

    @Test
    @DisplayName("AC-22 单课程导出 Excel：回读校验课程信息与教学单元")
    void ac22_exportCourseExcelContainsCourseAndUnits() {
        when(courseMapper.findById(1L)).thenReturn(course(1L, 2L, "E2E 数据结构", "CS01"));

        SyllabusExportService.ExportFile file = service.exportCourse(1L, "EXCEL");

        assertThat(file.fileName()).isEqualTo("course-syllabus-CS01.xlsx");
        String text = readExcel(file.content());
        assertThat(text).contains("E2E 数据结构", "CS01", "线性表", "顺序表与链表", "树");
    }

    @Test
    @DisplayName("AC-22 整体系导出 Excel：包含体系下全部课程与教学单元")
    void ac22_exportSystemExcelIncludesAllCourses() {
        when(courseSystemMapper.findById(2L)).thenReturn(system(2L));
        when(courseMapper.list(2L, null, null, 0, 10000)).thenReturn(List.of(
                course(1L, 2L, "E2E 数据结构", "CS01"),
                course(2L, 2L, "E2E 操作系统", "CS02")));

        SyllabusExportService.ExportFile file = service.exportSystem(2L, "EXCEL");

        assertThat(file.fileName()).isEqualTo("course-system-2-syllabus.xlsx");
        String text = readExcel(file.content());
        assertThat(text).contains("软件工程", "E2E 数据结构", "E2E 操作系统", "线性表");
    }

    @Test
    @DisplayName("AC-22 整体系导出 PDF：返回 PDF 文件流")
    void ac22_exportSystemPdf() {
        when(courseSystemMapper.findById(2L)).thenReturn(system(2L));
        when(courseMapper.list(2L, null, null, 0, 10000)).thenReturn(List.of(
                course(1L, 2L, "E2E 数据结构", "CS01")));

        SyllabusExportService.ExportFile file = service.exportSystem(2L, "PDF");

        assertThat(file.fileName()).isEqualTo("course-system-2-syllabus.pdf");
        assertThat(new String(file.content(), 0, 4)).isEqualTo("%PDF");
    }

    @Test
    @DisplayName("AC-22 导出格式仅支持 PDF/EXCEL，其他显式 400")
    void ac22_invalidFormatRejected() {
        assertThatThrownBy(() -> service.exportCourse(1L, "WORD"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.exportSystem(2L, null))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }

    @Test
    @DisplayName("AC-22 课程/体系不存在显式 404")
    void ac22_missingCourseOrSystem() {
        when(courseMapper.findById(9L)).thenReturn(null);
        when(courseSystemMapper.findById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.exportCourse(9L, "PDF"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        assertThatThrownBy(() -> service.exportSystem(9L, "PDF"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private static String readExcel(byte[] content) {
        List<Object> rows = EasyExcel.read(new ByteArrayInputStream(content)).sheet().doReadSync();
        return rows.stream()
                .map(row -> ((Map<?, ?>) row).values().stream()
                        .map(String::valueOf)
                        .collect(Collectors.joining("|")))
                .collect(Collectors.joining("\n"));
    }
}
