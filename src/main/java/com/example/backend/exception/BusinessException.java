package com.example.backend.exception;

import com.example.backend.common.ErrorCode;

import lombok.Getter;

/**
 * 业务异常。Service 层在业务规则不满足时抛出，
 * 由 {@link GlobalExceptionHandler} 统一转换为 {@code Result} 响应。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.defaultMessage());
    }

    public static BusinessException badRequest(String message) {
        return new BusinessException(ErrorCode.INVALID_ARGUMENT, message);
    }

    public static BusinessException notFound(String message) {
        return new BusinessException(ErrorCode.NOT_FOUND, message);
    }

    public static BusinessException conflict(String message) {
        return new BusinessException(ErrorCode.CONFLICT, message);
    }

    public static BusinessException unauthorized(String message) {
        return new BusinessException(ErrorCode.UNAUTHORIZED, message);
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(ErrorCode.FORBIDDEN, message);
    }
}
