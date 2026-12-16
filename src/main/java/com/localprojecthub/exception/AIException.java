package com.localprojecthub.exception;

/**
 * AI 服务异常：网络不可用、API Key 错误、限流、超时、响应解析失败等。
 */
public class AIException extends AppException {

    public AIException(String message) {
        super(message);
    }

    public AIException(String message, Throwable cause) {
        super(message, cause);
    }
}
