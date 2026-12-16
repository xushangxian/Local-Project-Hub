package com.localprojecthub.service;

import com.localprojecthub.database.DatabaseManager;
import com.localprojecthub.exception.AppException;
import org.slf4j.Logger;

/**
 * 业务服务层基类：持有数据库访问入口与日志器。
 *
 * <p>Service 层负责业务规则校验与事务编排，DAO 只做数据读写（架构文档 3.3 / 6.2）。</p>
 */
public abstract class BaseService {

    protected final DatabaseManager db;

    protected BaseService(DatabaseManager db) {
        this.db = db;
    }

    /** 基础校验：字符串非空。 */
    protected void requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new AppException(fieldName + " 不能为空");
        }
    }

    /** 基础校验：进度值在 0–100 之间。 */
    protected void requireProgressInRange(double value, String fieldName) {
        if (value < 0 || value > 100) {
            throw new AppException(fieldName + " 必须在 0–100 之间，当前为 " + value);
        }
    }
}
