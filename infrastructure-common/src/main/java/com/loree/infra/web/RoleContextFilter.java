package com.loree.infra.web;

import com.loree.shared.security.Role;
import com.loree.shared.security.RoleContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 角色上下文 Filter —— 从 HTTP Header {@code X-Current-Role} 提取角色并写入
 * {@link RoleContextHolder}，供下游 AOP 切面与业务逻辑使用。
 *
 * <h3>关键行为</h3>
 * <ol>
 *   <li><b>只读 Header，不抛异常</b>：Header 缺失时 Filter 不做任何事，由 {@code RoleAuthorizationAspect}
 *       在 {@link com.loree.shared.security.RequireRole} 注解方法前决定是否需要鉴权。
 *       这样 Swagger / actuator / 公共接口不被强制要求携带角色头。</li>
 *   <li><b>枚举解析失败 → 直接响应 400</b>：Header 值不是 {@code MIND / BODY} 时，
 *       返回 40000 错误，避免污染后续逻辑。</li>
 *   <li><b>finally 必清</b>：防止 Tomcat 线程池复用导致跨请求的角色污染（安全敏感）。</li>
 *   <li><b>最高优先级</b>：{@code @Order(HIGHEST_PRECEDENCE)}，保证在任何业务 Filter 之前完成设置。</li>
 * </ol>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RoleContextFilter extends OncePerRequestFilter {

    public static final String ROLE_HEADER = "X-Current-Role";

    private static final Logger log = LoggerFactory.getLogger(RoleContextFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String raw = request.getHeader(ROLE_HEADER);
        if (raw != null && !raw.isBlank()) {
            try {
                Role role = Role.valueOf(raw.trim().toUpperCase());
                RoleContextHolder.setCurrentRole(role);
            } catch (IllegalArgumentException ex) {
                log.debug("无效的角色 Header 值: {}", raw);
                writeInvalidRoleResponse(response, raw);
                return;
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            RoleContextHolder.clear();
        }
    }

    private void writeInvalidRoleResponse(HttpServletResponse response, String raw) throws IOException {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        response.setContentType("application/json;charset=UTF-8");
        String body = """
                {"code":%d,"message":"无效的角色 Header 值 '%s'，仅允许 MIND 或 BODY","timestamp":"%s"}
                """.formatted(
                ErrorCode.VALIDATION_FAILED.code(),
                raw.replace("\"", "\\\""),
                java.time.Instant.now());
        response.getWriter().write(body);
    }
}
