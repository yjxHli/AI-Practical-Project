package com.xjy.storage;

/**
 * 文件存储失败：显式暴露（INV-07），携带操作上下文。
 * Implements: spec.md#INV-07。
 */
public class FileStorageException extends RuntimeException {

    public FileStorageException(String message) {
        super(message);
    }

    public FileStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
