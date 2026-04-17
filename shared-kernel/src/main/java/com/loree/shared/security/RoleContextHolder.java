package com.loree.shared.security;

import java.util.Optional;

/**
 * 角色上下文持有者（基于 ThreadLocal）。
 *
 * <p>在 Servlet Filter（{@code RoleContextFilter}，位于 infrastructure-common）中
 * 从 HTTP Header {@code X-Current-Role} 提取角色并写入；在 AOP 切面中读取并校验。
 * 请求结束后必须 {@link #clear()} 防止线程复用导致的上下文污染。
 *
 * <p><b>注意</b>：本类不感知 Spring，也不依赖 Servlet，属于基础设施中立的工具类，
 * 因此放在 shared-kernel。
 */
public final class RoleContextHolder {

    private static final ThreadLocal<Role> CURRENT_ROLE = new ThreadLocal<>();

    private RoleContextHolder() {}

    /**
     * 获取当前线程绑定的角色，若未设置返回 empty。
     */
    public static Optional<Role> currentRole() {
        return Optional.ofNullable(CURRENT_ROLE.get());
    }

    /**
     * 获取当前角色，未设置抛异常。AOP 鉴权切面使用。
     */
    public static Role requireCurrentRole() {
        Role role = CURRENT_ROLE.get();
        if (role == null) {
            throw new IllegalStateException("未设置角色上下文，请检查请求是否带有 X-Current-Role Header");
        }
        return role;
    }

    public static void setCurrentRole(Role role) {
        CURRENT_ROLE.set(role);
    }

    public static void clear() {
        CURRENT_ROLE.remove();
    }
}
