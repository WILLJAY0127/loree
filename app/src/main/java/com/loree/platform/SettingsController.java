package com.loree.platform;

import com.loree.infra.web.ApiResponse;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings")
@Tag(name = "Settings（用户设置）", description = "跨模块用户偏好 — §S5.2")
public class SettingsController {

    private final UserSettingService userSettingService;

    public SettingsController(UserSettingService userSettingService) {
        this.userSettingService = userSettingService;
    }

    @GetMapping
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "获取用户设置")
    public ApiResponse<UserSettingsView> get() {
        return ApiResponse.ok(userSettingService.get());
    }

    @PutMapping
    @RequireRole(Role.MIND)
    @Operation(summary = "更新用户设置", description = "仅精神模式；请求体字段缺省表示保留原值")
    public ApiResponse<Void> put(@Valid @RequestBody UpdateUserSettingsRequest body) {
        if (body.retroEnabled() == null && body.statsEnabled() == null && body.inspectionDay() == null) {
            throw new IllegalArgumentException("请求体至少提供一个可更新字段");
        }
        userSettingService.merge(body);
        return ApiResponse.ok(null);
    }
}
