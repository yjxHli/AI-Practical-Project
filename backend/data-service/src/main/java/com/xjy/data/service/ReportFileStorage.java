package com.xjy.data.service;

import com.xjy.storage.FileStorageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 报告文件本地磁盘存储（AD-07）：模板正文快照与上传附件归档。
 * Implements: plan.md#1.4 AD-07、#3.2 `/api/v1/reports`；spec.md#REQ-26、AC-32。
 */
@Component
public class ReportFileStorage {

    private final Path storageRoot;
    private final Path reportsRoot;

    public ReportFileStorage(@Value("${file.storage.root:./data/storage}") String rootDir) {
        this.storageRoot = Path.of(rootDir);
        this.reportsRoot = storageRoot.resolve("reports");
    }

    /**
     * 保存报告文件并返回相对 object_key（reports/{reportCode}/{fileName}）。
     */
    public String save(String reportCode, String fileName, byte[] content) {
        requireSafe(reportCode, "报告编号");
        requireSafe(fileName, "文件名");
        try {
            Path dir = Files.createDirectories(reportsRoot.resolve(reportCode));
            Files.write(dir.resolve(fileName), content,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException ex) {
            throw new FileStorageException("报告文件写入失败: " + reportCode, ex);
        }
        return "reports/" + reportCode + "/" + fileName;
    }

    public byte[] read(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new FileStorageException("报告文件不存在");
        }
        try {
            return Files.readAllBytes(storageRoot.resolve(objectKey));
        } catch (IOException ex) {
            throw new FileStorageException("报告文件读取失败: " + objectKey, ex);
        }
    }

    private static void requireSafe(String value, String label) {
        if (value == null || value.isBlank() || value.contains("/") || value.contains("\\")
                || value.contains("..")) {
            throw new FileStorageException(label + "非法: " + value);
        }
    }
}
