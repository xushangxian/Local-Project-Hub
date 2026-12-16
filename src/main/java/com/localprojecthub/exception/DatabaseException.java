package com.localprojecthub.exception;

/**
 * 数据库操作异常：连接、查询、事务、迁移、备份恢复等失败时抛出。
 */
public class DatabaseException extends AppException {

    public DatabaseException(String message) {
        super(message);
    }

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
