package com.lrk.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 兼容两种非 OAuth2 的鉴权方式：
 * 1. token-1 自定义 Header
 * 2. X-API-Key
 * OAuth2 Bearer Token 交给 Spring Security 资源服务器处理。
 */
@Slf4j
@Component
public class McpAuthFilter extends OncePerRequestFilter {

    public static final String CUSTOM_HEADER_NAME = "token-1";
    public static final String CUSTOM_HEADER_VALUE = "yingzi-1";
    public static final String API_KEY_HEADER = "X-API-Key";
    public static final String API_KEY_VALUE = "mycustomapikey";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        // 只记录是否携带鉴权头，不打印具体值，避免泄露凭证
        log.info("收到请求：{} {}，token-1 存在：{}，X-API-Key 存在：{}，Authorization 存在：{}",
                request.getMethod(), request.getRequestURI(),
                request.getHeader(CUSTOM_HEADER_NAME) != null,
                request.getHeader(API_KEY_HEADER) != null,
                request.getHeader("Authorization") != null);
        // 分支一：token-1 自定义 Header 鉴权
        if (CUSTOM_HEADER_VALUE.equals(request.getHeader(CUSTOM_HEADER_NAME))) {
            log.info("命中自定义 Header 鉴权分支");
            // 业务侧用户上下文：写入 ThreadLocal，供后续 @Tool 方法读取当前用户
            UserInfoHolder.setUserInfo("Fake_UserInfo");
            // 安全侧认证：把认证信息放入 SecurityContext，Spring Security 才会放行后续请求
            authenticate(request, "自定义Header用户");
            try {
                chain.doFilter(request, response);
            }
            finally {
                // 必须清理 ThreadLocal，避免 Tomcat 线程池复用时把本次用户信息串到下一次请求
                UserInfoHolder.clear();
            }
            return;
        }

        // 分支二：X-API-Key 鉴权
        if (API_KEY_VALUE.equals(request.getHeader(API_KEY_HEADER))) {
            log.info("命中 API Key 鉴权分支");
            authenticate(request, "API Key 用户");
            chain.doFilter(request, response);
            return;
        }

        // 分支三：没有自定义 Header 和 API Key 时直接放行，后面交给 OAuth2 资源服务器校验 Bearer Token
        log.info("未命中自定义 Header / API Key 鉴权分支，继续由 OAuth2 资源服务器鉴权");
        chain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, String principal) {
        // 构造已认证的 Authentication 对象，并赋予 MCP 角色
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of(new SimpleGrantedAuthority("ROLE_MCP")));
        authentication.setDetails(request.getRequestURI());
        // 写入当前请求的 SecurityContext，使后续过滤器链认为用户已登录
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        log.info("MCP 鉴权通过，用户：{}", principal);
    }
}
