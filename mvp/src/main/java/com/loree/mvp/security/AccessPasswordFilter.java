package com.loree.mvp.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

/**
 * 全站访问口令：除白名单外，所有请求必须已通过口令校验。
 *
 * <p>API 请求返回 401 JSON，页面请求重定向到登录页。
 */
@Component
public class AccessPasswordFilter extends OncePerRequestFilter {

    public static final String SESSION_ATTRIBUTE = "loree.authenticated";

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/login",
            "/login.html",
            "/api/auth/login",
            "/api/auth/session",
            "/api/health",
            "/actuator/health",
            "/actuator/info",
            "/favicon.ico",
            "/error"
    );

    private final ObjectMapper objectMapper;

    public AccessPasswordFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (PUBLIC_PATHS.contains(path) || isAuthenticated(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        if (path.startsWith("/api/")) {
            writeUnauthorized(response);
            return;
        }
        response.sendRedirect("/login");
    }

    private boolean isAuthenticated(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session != null && Boolean.TRUE.equals(session.getAttribute(SESSION_ATTRIBUTE));
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(),
                Map.of("error", "UNAUTHORIZED", "message", "需要先输入访问口令"));
    }
}
