package com.example.backend.common;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import lombok.Getter;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * 全局统一响应信封。HTTP 状态码统一 200，业务结果只看 code：
 * code = "OK" 成功，其余取值见 {@link ErrorCode}。
 * SSE 流式接口不走此信封。
 */
@Getter
@JsonPropertyOrder({"code", "message", "data", "traceId", "timestamp"})
public class Result<T> {

    private final String code;
    private final String message;
    private final T data;
    private final String traceId;
    private final long timestamp;

    private Result(String code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
        // 预留链路追踪：有 MDC traceId 就用，没有则生成短随机串
        String mdcTraceId = MDC.get("traceId");
        this.traceId = mdcTraceId != null ? mdcTraceId
                : UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        this.timestamp = System.currentTimeMillis();
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(ErrorCode.OK.code(), ErrorCode.OK.defaultMessage(), data);
    }

    public static Result<Void> success() {
        return success(null);
    }

    public static <T> Result<T> error(ErrorCode errorCode) {
        return new Result<>(errorCode.code(), errorCode.defaultMessage(), null);
    }

    public static <T> Result<T> error(ErrorCode errorCode, String message) {
        return new Result<>(errorCode.code(), message, null);
    }
}
