package com.example.backend.common;

/**
 * 业务错误码。字符串取值与 PLAN.md 错误码表保持一致，
 * 对外 /v1 接口与管理端接口共用同一套 code。
 */
public enum ErrorCode {

    OK("OK", "success"),
    INVALID_ARGUMENT("INVALID_ARGUMENT", "参数错误"),
    UNAUTHORIZED("UNAUTHORIZED", "未登录或凭证无效"),
    FORBIDDEN("FORBIDDEN", "没有访问权限"),
    NOT_FOUND("NOT_FOUND", "资源不存在"),
    CONFLICT("CONFLICT", "数据冲突"),
    METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED", "请求方法不支持"),
    INTERNAL_ERROR("INTERNAL_ERROR", "服务器内部错误，请稍后重试");

    private final String code;
    private final String defaultMessage;

    ErrorCode(String code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }

    public String code() {
        return code;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
