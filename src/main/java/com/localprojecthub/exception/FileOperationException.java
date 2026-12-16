package com.localprojecthub.exception;

/**
 * 文件或目录操作异常：路径失效、无访问权限、打开失败等。
 */
public class FileOperationException extends AppException {

    public FileOperationException(String message) {
        super(message);
    }

    public FileOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}
