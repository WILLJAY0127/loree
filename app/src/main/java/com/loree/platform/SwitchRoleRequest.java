package com.loree.platform;

import com.loree.shared.security.Role;
import jakarta.validation.constraints.NotNull;

/**
 * POST /api/v1/role/switch 请求体（对齐 API §S5.1）。
 */
public record SwitchRoleRequest(
        @NotNull(message = "role 必填")
        Role role
) {
}
