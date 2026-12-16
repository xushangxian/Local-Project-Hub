package com.localprojecthub.exception;

/**
 * 应用统一异常基类。
 * 所有业务异常均继承此类，便于在界面层统一捕获并转换为用户可理解的提示。
 */
public class AppException extends RuntimeException {

    public AppException(String message) {
        super(message);
    }

    public AppException(String message, Throwable cause) {
        super(message, cause);
    }
}
