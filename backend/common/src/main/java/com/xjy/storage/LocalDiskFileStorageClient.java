package com.xjy.storage;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * 本地磁盘文件存储实现：分片落盘 → 合并 → 生命周期清理。
 * Implements: plan.md#1.4 AD-07；spec.md#NFR-07、NFR-08。
 */
public class LocalDiskFileStorageClient implements FileStorageClient {

    private static final String CHUNK_PREFIX = "chunk-";
    private static final String CHUNK_SUFFIX = ".part";

    private final Path uploadsRoot;
    private final Path filesRoot;
    private final Duration uploadRetention;

    public LocalDiskFileStorageClient(Path rootDir, Duration uploadRetention) {
        if (rootDir == null) {
            throw new IllegalArgumentException("文件存储根目录未配置");
        }
        this.uploadsRoot = rootDir.resolve("uploads");
        this.filesRoot = rootDir.resolve("files");
        this.uploadRetention = uploadRetention;
        try {
            Files.createDirectories(uploadsRoot);
            Files.createDirectories(filesRoot);
        } catch (IOException ex) {
            throw new FileStorageException("文件存储目录初始化失败: " + rootDir, ex);
        }
    }

    @Override
    public void createUpload(String uploadId, String fileName) {
        requireSafeFileName(fileName);
        try {
            Files.createDirectories(uploadDir(uploadId));
        } catch (IOException ex) {
            throw new FileStorageException("创建上传目录失败: " + uploadId, ex);
        }
    }

    @Override
    public void saveChunk(String uploadId, int seq, byte[] content) {
        if (seq < 0) {
            throw new FileStorageException("分片序号非法: " + uploadId + "#" + seq);
        }
        try {
            Path dir = Files.createDirectories(uploadDir(uploadId));
            Files.write(dir.resolve(chunkName(seq)), content,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException ex) {
            throw new FileStorageException("分片写入失败: " + uploadId + "#" + seq, ex);
        }
    }

    @Override
    public List<Integer> uploadedChunks(String uploadId) {
        Path dir = uploadDir(uploadId);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(dir)) {
            return entries
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.startsWith(CHUNK_PREFIX) && name.endsWith(CHUNK_SUFFIX))
                    .map(name -> name.substring(CHUNK_PREFIX.length(),
                            name.length() - CHUNK_SUFFIX.length()))
                    .map(Integer::parseInt)
                    .sorted()
                    .toList();
        } catch (IOException ex) {
            throw new FileStorageException("读取分片列表失败: " + uploadId, ex);
        }
    }

    @Override
    public Path mergeChunks(String uploadId, String fileName) {
        requireSafeFileName(fileName);
        List<Integer> seqs = uploadedChunks(uploadId);
        if (seqs.isEmpty()) {
            throw new FileStorageException("无可合并分片: " + uploadId);
        }
        List<Integer> missing = new ArrayList<>();
        int maxSeq = seqs.get(seqs.size() - 1);
        for (int seq = 0; seq <= maxSeq; seq++) {
            if (!seqs.contains(seq)) {
                missing.add(seq);
            }
        }
        if (!missing.isEmpty()) {
            throw new FileStorageException("分片缺失: " + uploadId + ", 缺失序号=" + missing);
        }
        Path targetDir = filesRoot.resolve(uploadId);
        Path target = targetDir.resolve(fileName);
        try {
            Files.createDirectories(targetDir);
            try (OutputStream out = Files.newOutputStream(target,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                for (Integer seq : seqs) {
                    out.write(Files.readAllBytes(uploadDir(uploadId).resolve(chunkName(seq))));
                }
            }
        } catch (IOException ex) {
            throw new FileStorageException("分片合并失败: " + uploadId, ex);
        }
        return target;
    }

    @Override
    public void deleteUpload(String uploadId) {
        deleteRecursively(uploadDir(uploadId));
    }

    @Override
    public void deleteFile(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ex) {
            throw new FileStorageException("文件删除失败: " + file, ex);
        }
    }

    @Override
    public int cleanupExpiredUploads() {
        FileTime deadline = FileTime.fromMillis(System.currentTimeMillis() - uploadRetention.toMillis());
        int removed = 0;
        try (Stream<Path> uploads = Files.list(uploadsRoot)) {
            for (Path upload : uploads.toList()) {
                if (Files.isDirectory(upload)
                        && Files.getLastModifiedTime(upload).compareTo(deadline) < 0) {
                    deleteRecursively(upload);
                    removed++;
                }
            }
        } catch (IOException ex) {
            throw new FileStorageException("过期上传清理失败: " + uploadsRoot, ex);
        }
        return removed;
    }

    private Path uploadDir(String uploadId) {
        if (uploadId == null || uploadId.isBlank() || uploadId.contains("/") || uploadId.contains("\\")) {
            throw new FileStorageException("上传标识非法: " + uploadId);
        }
        return uploadsRoot.resolve(uploadId);
    }

    private static String chunkName(int seq) {
        return CHUNK_PREFIX + seq + CHUNK_SUFFIX;
    }

    private static void requireSafeFileName(String fileName) {
        if (fileName == null || fileName.isBlank() || fileName.contains("/") || fileName.contains("\\")) {
            throw new FileStorageException("文件名非法: " + fileName);
        }
    }

    private static void deleteRecursively(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException ex) {
            throw new FileStorageException("目录删除失败: " + dir, ex);
        }
    }
}
