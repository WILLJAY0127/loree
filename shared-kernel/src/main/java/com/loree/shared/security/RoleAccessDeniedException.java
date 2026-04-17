package com.loree.shared.security;

import com.loree.shared.domain.DomainException;

/**
 * 角色鉴权失败：当前角色不在 {@link RequireRole} 允许的集合中。
 *
 * <p>基础设施层的全局异常处理器应将本异常映射为 HTTP 403。
 */
public final class RoleAccessDeniedException extends DomainException {

    private final Role currentRole;

    public RoleAccessDeniedException(Role currentRole, String operation) {
        super("角色 %s 无权执行操作 [%s]".formatted(currentRole, operation));
        this.currentRole = currentRole;
    }

    public Role currentRole() {
        return currentRole;
    }
}
