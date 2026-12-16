package com.localprojecthub.exception;

/**
 * 备份与恢复异常：备份文件损坏、校验失败、版本不兼容、恢复失败等。
 */
public class BackupException extends AppException {

    public BackupException(String message) {
        super(message);
    }

    public BackupException(String message, Throwable cause) {
        super(message, cause);
    }
}
