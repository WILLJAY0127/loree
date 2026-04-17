package com.loree.infra.web;

import com.loree.shared.domain.DomainException;

/**
 * 请求未携带 {@code X-Current-Role} Header，而目标方法需要角色鉴权。
 *
 * <p>由 {@code RoleAuthorizationAspect} 在 {@link com.loree.shared.security.RequireRole}
 * 方法前校验 {@code RoleContextHolder} 时抛出，全局异常处理器映射为 HTTP 403 + 错误码 40302。
 *
 * <p>此异常不放 shared-kernel / security 包，因其语义与 HTTP 传输层绑定（Header 缺失），
 * 属于 Web 适配器的概念；领域层不应感知到。
 */
public final class MissingRoleHeaderException extends DomainException {

    public MissingRoleHeaderException() {
        super("请求未携带角色 Header X-Current-Role，无法鉴权");
    }
}
