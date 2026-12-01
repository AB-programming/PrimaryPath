package com.example.backend.common;

import lombok.RequiredArgsConstructor;

import tools.jackson.databind.ObjectMapper;

import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;

/**
 * 全局响应自动包裹：把 controller 的返回值统一包成 {@link Result}，
 * controller 层不需要手写 Result.xxx()。
 *
 * 排除规则：
 * - 已经是 Result 的（如 {@code @ExceptionHandler} 返回的错误响应）原样放行；
 * - SSE / 流式响应（ResponseBodyEmitter、SseEmitter）不包裹，避免破坏协议；
 * - 只作用于本项目包下的 controller，不影响 Spring 内建端点。
 */
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalResponseAdvice implements ResponseBodyAdvice<Object> {

    private final ObjectMapper objectMapper;

    @Override
    public boolean supports(MethodParameter returnType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        if (!returnType.getContainingClass().getPackageName().startsWith("com.example.backend")) {
            return false;
        }
        Class<?> type = returnType.getParameterType();
        return !Result.class.isAssignableFrom(type)
                && !ResponseBodyEmitter.class.isAssignableFrom(type);
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType,
                                  MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof Result) {
            return body;
        }
        if (body instanceof ResponseBodyEmitter) {
            return body;
        }
        if (body instanceof String) {
            // StringHttpMessageConverter 只能写 String，这里手动序列化成 JSON
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            return objectMapper.writeValueAsString(Result.success(body));
        }
        return Result.success(body);
    }
}
