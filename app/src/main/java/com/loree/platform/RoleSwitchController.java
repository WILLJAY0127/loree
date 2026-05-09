package com.loree.platform;

import com.loree.infra.web.ApiResponse;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/role")
@Tag(name = "Role（角色切换）", description = "服务端审计 — §S5.1")
public class RoleSwitchController {

    private final RoleSwitchService roleSwitchService;

    public RoleSwitchController(RoleSwitchService roleSwitchService) {
        this.roleSwitchService = roleSwitchService;
    }

    @PostMapping("/switch")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "切换角色", description = "落库审计；客户端仍须在后续请求中携带 X-Current-Role")
    public ApiResponse<RoleSwitchView> switchRole(@Valid @RequestBody SwitchRoleRequest body) {
        return ApiResponse.ok(roleSwitchService.switchTo(body.role()));
    }
}
