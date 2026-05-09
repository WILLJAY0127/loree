package com.loree.platform;

/**
 * POST /api/v1/role/switch 响应 data（对齐 API §S5.1）。
 */
public record RoleSwitchView(
        String currentRole
) {
}
