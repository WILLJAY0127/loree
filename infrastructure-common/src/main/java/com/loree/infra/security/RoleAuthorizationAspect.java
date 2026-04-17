package com.loree.infra.security;

import com.loree.infra.web.MissingRoleHeaderException;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import com.loree.shared.security.RoleAccessDeniedException;
import com.loree.shared.security.RoleContextHolder;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * 角色鉴权 AOP 切面。
 *
 * <p>在被 {@link RequireRole} 注解的方法执行前完成两步校验：
 * <ol>
 *   <li>{@link RoleContextHolder} 是否已被 {@code RoleContextFilter} 填入角色
 *       —— 若未填入，抛 {@link MissingRoleHeaderException}（→ 40302 / 403）</li>
 *   <li>当前角色是否在 {@code @RequireRole.value()} 允许集合内
 *       —— 不在则抛 {@link RoleAccessDeniedException}（→ 40301 / 403）</li>
 * </ol>
 *
 * <p>两种失败场景都被 {@code GlobalExceptionHandler} 翻译为标准错误响应。
 *
 * <h3>关于切入点</h3>
 * <p>使用 {@code @annotation(requireRole)} 绑定，切面参数直接拿到注解实例，
 * 避免反射取 Method。只拦截方法级注解；类级别注解（若未来需要）需另加切入点。
 */
@Aspect
@Component
public class RoleAuthorizationAspect {

    @Around("@annotation(requireRole)")
    public Object check(ProceedingJoinPoint joinPoint, RequireRole requireRole) throws Throwable {
        Role[] allowed = requireRole.value();
        Role currentRole = RoleContextHolder.currentRole()
                .orElseThrow(MissingRoleHeaderException::new);

        if (!Arrays.asList(allowed).contains(currentRole)) {
            throw new RoleAccessDeniedException(currentRole, operationName(joinPoint));
        }
        return joinPoint.proceed();
    }

    private String operationName(ProceedingJoinPoint joinPoint) {
        MethodSignature sig = (MethodSignature) joinPoint.getSignature();
        return "%s.%s".formatted(sig.getDeclaringType().getSimpleName(), sig.getName());
    }
}
