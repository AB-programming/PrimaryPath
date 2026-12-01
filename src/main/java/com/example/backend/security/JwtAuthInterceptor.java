package com.example.backend.security;

import com.example.backend.common.ErrorCode;
import com.example.backend.common.Result;

import io.jsonwebtoken.Claims;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import tools.jackson.databind.ObjectMapper;

/**
 * 校验 Authorization: Bearer 头，成功后把 userId/username 注入 request attribute。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthInterceptor implements HandlerInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            return reject(response);
        }
        var claimsOpt = jwtTokenProvider.parseToken(auth.substring(7));
        if (claimsOpt.isEmpty()) {
            return reject(response);
        }
        Claims claims = claimsOpt.get();
        request.setAttribute("userId", claims.get("uid", String.class));
        request.setAttribute("username", claims.getSubject());
        return true;
    }

    /** 与 ApiKeyAuthInterceptor 一致：统一 Result 响应，HTTP 200 + code */
    private boolean reject(HttpServletResponse response) throws Exception {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                Result.error(ErrorCode.UNAUTHORIZED, "未登录或凭证已过期")));
        return false;
    }
}
