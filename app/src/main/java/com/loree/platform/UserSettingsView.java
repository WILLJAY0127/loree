package com.loree.platform;

/**
 * GET /api/v1/settings 响应 data（对齐 API §S5.2）。
 */
public record UserSettingsView(
        boolean retroEnabled,
        boolean statsEnabled,
        String inspectionDay
) {
    public static UserSettingsView defaults() {
        return new UserSettingsView(false, false, "SUNDAY");
    }
}
