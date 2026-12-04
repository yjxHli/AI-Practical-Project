package com.xjy.curriculum.service;

import com.alibaba.excel.EasyExcel;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 课程大纲导出渲染：PDF（OpenPDF，中文字体回退）与 Excel（EasyExcel）。
 * 生成失败抛 IllegalStateException，由全局异常处理显式暴露（INV-07）。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 课程大纲导出（v3.42.0）。
 */
@Component
public class SyllabusExportRenderer {

    public static final String PDF_CONTENT_TYPE = "application/pdf";
    public static final String EXCEL_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 优先内嵌系统中文字体；均不可用时回退 OpenPDF 内置 CJK 字体（不嵌入）。 */
    private static final List<String> FONT_CANDIDATES = List.of(
            "C:/Windows/Fonts/simhei.ttf",
            "C:/Windows/Fonts/simsun.ttc,0",
            "C:/Windows/Fonts/msyh.ttc,0",
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc,0",
            "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc,0",
            "/usr/share/fonts/truetype/arphic/uming.ttc,0");

    public byte[] pdf(String title, List<String> paragraphs) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4, 48, 48, 48, 48);
            PdfWriter.getInstance(document, out);
            document.open();
            BaseFont baseFont = chineseFont();
            document.add(new Paragraph(title, new Font(baseFont, 16, Font.BOLD)));
            document.add(new Paragraph(" "));
            for (String line : paragraphs) {
                document.add(new Paragraph(line, new Font(baseFont, 11)));
            }
            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("课程大纲 PDF 生成失败", ex);
        }
    }

    public byte[] excel(String sheetName, List<String> headers, List<List<String>> rows) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            List<List<String>> head = headers.stream().map(List::of).toList();
            EasyExcel.write(out).head(head).sheet(sheetName).doWrite(new ArrayList<Object>(rows));
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("课程大纲 Excel 生成失败", ex);
        }
    }

    private BaseFont chineseFont() throws Exception {
        for (String candidate : FONT_CANDIDATES) {
            String path = candidate.contains(",")
                    ? candidate.substring(0, candidate.indexOf(',')) : candidate;
            if (!Files.exists(Path.of(path))) {
                continue;
            }
            try {
                return BaseFont.createFont(candidate, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception ignored) {
                // 尝试下一个候选字体
            }
        }
        return BaseFont.createFont("STSong-Light", "UniGB-UCS2-H", BaseFont.NOT_EMBEDDED);
    }
}
