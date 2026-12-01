package com.example.backend.exception;

import com.example.backend.common.ErrorCode;
import com.example.backend.common.Result;

import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理：所有异常统一转成 {@link Result} 错误响应，HTTP 状态码恒为 200，
 * 业务结果由 code 表达。Controller 层不再自行拼装错误响应。
 *
 * 注意：拦截器里直接写响应的拒绝逻辑不走这里（见各 Interceptor 的 reject 方法）。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Service 层主动抛出的业务异常*/
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusinessException(BusinessException e) {
        log.error("[Business] code={}, message={}", e.getErrorCode().code(), e.getMessage());
        return Result.error(e.getErrorCode(), e.getMessage());
    }

    /** @Valid / @Validated 参数校验失败，拼接所有字段错误 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("；"));
        log.error("[Business] validation failed: {}", message);
        return Result.error(ErrorCode.INVALID_ARGUMENT, message);
    }

    /** 缺少请求参数 / 参数类型不匹配 / 请求体 JSON 解析失败 */
    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class
    })
    public Result<Void> handleBadRequest(Exception e) {
        log.error("[Business] bad request: {}", e.getMessage());
        return Result.error(ErrorCode.INVALID_ARGUMENT, "请求参数错误：" + e.getMessage());
    }

    /** 请求路径不存在 */
    @ExceptionHandler(NoResourceFoundException.class)
    public Result<Void> handleNoResource(NoResourceFoundException e) {
        log.error("[Business] no resource: {} {}", e.getHttpMethod(), e.getResourcePath());
        return Result.error(ErrorCode.NOT_FOUND, "接口不存在");
    }

    /** 请求方法不支持（如用 GET 调 POST 接口） */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.error("[Business] method not supported: {}", e.getMessage());
        return Result.error(ErrorCode.METHOD_NOT_ALLOWED);
    }

    /** 数据库唯一约束冲突 */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicateKey(DuplicateKeyException e) {
        log.error("[Business] duplicate key: {}", e.getMessage());
        return Result.error(ErrorCode.CONFLICT, "数据已存在");
    }

    /** 兜底：未预期异常。error 级日志打完整堆栈，响应不透出内部细节 */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleUnknown(Exception e) {
        log.error("[System] 未预期异常", e);
        return Result.error(ErrorCode.INTERNAL_ERROR);
    }

    private String formatFieldError(FieldError error) {
        return error.getField() + " " + error.getDefaultMessage();
    }
}
