package com.xjy.curriculum.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CourseCatalog;
import com.xjy.curriculum.model.CourseEntity;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.curriculum.model.SyllabusUnit;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 课程大纲导出：单课程与整个课程体系，支持 PDF/Excel。
 * 大纲数据取自 course.syllabus_json（与预览同源），格式非法显式 400、目标不存在 404。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{cid}/syllabus/export`、
 * `/course-systems/{id}/syllabus/export`（v3.42.0）。
 */
@Service
public class SyllabusExportService {

    static final String FORMAT_PDF = "PDF";
    static final String FORMAT_EXCEL = "EXCEL";

    /** 整体系导出的课程加载上限（单体系课程量级远小于该值）。 */
    private static final int MAX_SYSTEM_COURSES = 10000;

    private static final List<String> EXCEL_HEADERS = List.of(
            "课程名称", "课程编码", "课程目录", "开课学期", "学分", "学时", "课程负责人",
            "教学单元", "教学内容", "单元学时");

    private final CourseMapper courseMapper;
    private final CourseSystemMapper courseSystemMapper;
    private final ObjectMapper objectMapper;
    private final SyllabusExportRenderer renderer;

    public SyllabusExportService(CourseMapper courseMapper, CourseSystemMapper courseSystemMapper,
                                 ObjectMapper objectMapper, SyllabusExportRenderer renderer) {
        this.courseMapper = courseMapper;
        this.courseSystemMapper = courseSystemMapper;
        this.objectMapper = objectMapper;
        this.renderer = renderer;
    }

    public ExportFile exportCourse(long courseId, String format) {
        String normalized = parseFormat(format);
        CourseEntity course = courseMapper.findById(courseId);
        if (course == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程不存在: " + courseId);
        }
        List<SyllabusUnit> units = parseSyllabus(course.getSyllabusJson());
        if (FORMAT_PDF.equals(normalized)) {
            return new ExportFile("course-syllabus-" + course.getCourseCode() + ".pdf",
                    SyllabusExportRenderer.PDF_CONTENT_TYPE,
                    renderer.pdf("课程大纲 - " + course.getCourseName(), coursePdfLines(course, units)));
        }
        return new ExportFile("course-syllabus-" + course.getCourseCode() + ".xlsx",
                SyllabusExportRenderer.EXCEL_CONTENT_TYPE,
                renderer.excel("课程大纲", EXCEL_HEADERS, courseExcelRows(course, units)));
    }

    public ExportFile exportSystem(long systemId, String format) {
        String normalized = parseFormat(format);
        CourseSystemVO system = courseSystemMapper.findById(systemId);
        if (system == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程体系不存在: " + systemId);
        }
        List<CourseEntity> courses = courseMapper.list(systemId, null, null, 0, MAX_SYSTEM_COURSES);
        String title = "课程大纲 - " + system.majorName() + " " + system.academicYear()
                + " " + system.versionNo();
        if (FORMAT_PDF.equals(normalized)) {
            return new ExportFile("course-system-" + systemId + "-syllabus.pdf",
                    SyllabusExportRenderer.PDF_CONTENT_TYPE,
                    renderer.pdf(title, systemPdfLines(system, courses)));
        }
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of(title, "", "", "", "", "", "", "", "", ""));
        for (CourseEntity course : courses) {
            rows.addAll(courseExcelRows(course, parseSyllabus(course.getSyllabusJson())));
        }
        return new ExportFile("course-system-" + systemId + "-syllabus.xlsx",
                SyllabusExportRenderer.EXCEL_CONTENT_TYPE,
                renderer.excel("课程大纲", EXCEL_HEADERS, rows));
    }

    private static String parseFormat(String format) {
        if (format == null || format.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导出格式不能为空，仅支持 PDF/EXCEL");
        }
        String normalized = format.trim().toUpperCase(Locale.ROOT);
        if (!FORMAT_PDF.equals(normalized) && !FORMAT_EXCEL.equals(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导出格式仅支持 PDF/EXCEL: " + format);
        }
        return normalized;
    }

    private List<SyllabusUnit> parseSyllabus(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<SyllabusUnit>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "课程大纲解析失败：" + ex.getOriginalMessage());
        }
    }

    private static List<String> coursePdfLines(CourseEntity course, List<SyllabusUnit> units) {
        List<String> lines = new ArrayList<>();
        lines.add("课程编码：" + text(course.getCourseCode()));
        lines.add("课程目录：" + text(label(course.getCatalog())));
        lines.add("开课学期：" + text(course.getSemester()));
        lines.add("学分/学时：" + text(course.getCredits()) + " / " + text(course.getHours()));
        lines.add("课程负责人：" + text(course.getOwner()));
        lines.add("课程定位与能力目标：" + text(course.getPositioningGoal()));
        lines.add(" ");
        lines.add("教学单元：");
        if (units.isEmpty()) {
            lines.add("（暂无教学单元）");
        }
        int index = 1;
        for (SyllabusUnit unit : units) {
            lines.add(index++ + ". " + text(unit.unitName())
                    + "（" + (unit.hours() == null ? "未设学时" : unit.hours() + " 学时") + "）"
                    + (unit.content() == null || unit.content().isBlank()
                    ? "" : "：" + unit.content()));
        }
        return lines;
    }

    private List<String> systemPdfLines(CourseSystemVO system, List<CourseEntity> courses) {
        List<String> lines = new ArrayList<>();
        lines.add("专业：" + text(system.majorName()));
        lines.add("学年/版本：" + text(system.academicYear()) + " / " + text(system.versionNo()));
        lines.add("课程总数：" + courses.size());
        if (courses.isEmpty()) {
            lines.add("（该体系暂无课程）");
            return lines;
        }
        for (CourseEntity course : courses) {
            lines.add(" ");
            lines.add("—— " + text(course.getCourseName()) + "（" + text(course.getCourseCode()) + "）——");
            List<SyllabusUnit> units = parseSyllabus(course.getSyllabusJson());
            if (units.isEmpty()) {
                lines.add("（暂无教学单元）");
            }
            int index = 1;
            for (SyllabusUnit unit : units) {
                lines.add(index++ + ". " + text(unit.unitName())
                        + "（" + (unit.hours() == null ? "未设学时" : unit.hours() + " 学时") + "）"
                        + (unit.content() == null || unit.content().isBlank()
                        ? "" : "：" + unit.content()));
            }
        }
        return lines;
    }

    private static List<List<String>> courseExcelRows(CourseEntity course, List<SyllabusUnit> units) {
        List<List<String>> rows = new ArrayList<>();
        String catalogLabel = text(label(course.getCatalog()));
        if (units.isEmpty()) {
            rows.add(List.of(text(course.getCourseName()), text(course.getCourseCode()), catalogLabel,
                    text(course.getSemester()), text(course.getCredits()), text(course.getHours()),
                    text(course.getOwner()), "", "", ""));
            return rows;
        }
        for (SyllabusUnit unit : units) {
            rows.add(List.of(text(course.getCourseName()), text(course.getCourseCode()), catalogLabel,
                    text(course.getSemester()), text(course.getCredits()), text(course.getHours()),
                    text(course.getOwner()), text(unit.unitName()), text(unit.content()),
                    unit.hours() == null ? "" : String.valueOf(unit.hours())));
        }
        return rows;
    }

    private static String label(String catalog) {
        try {
            return CourseCatalog.fromCode(catalog).getLabel();
        } catch (RuntimeException ex) {
            return catalog;
        }
    }

    private static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof java.math.BigDecimal decimal) {
            return decimal.toPlainString();
        }
        return String.valueOf(value);
    }

    /** 导出文件三元组（文件名、Content-Type、字节流）。 */
    public record ExportFile(String fileName, String contentType, byte[] content) {
    }
}
