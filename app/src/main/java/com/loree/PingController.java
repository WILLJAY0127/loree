package com.loree;

import com.loree.infra.web.ApiResponse;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import com.loree.shared.security.RoleContextHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * 冒烟探针 Controller —— M1.3 验证 Filter → AOP → Controller → 全局异常处理 → 统一响应
 * 这条链路是通的。业务模块上线后可以删除。
 *
 * <h3>端点映射</h3>
 * <table border="1">
 *   <tr><th>路径</th><th>角色要求</th><th>预期响应</th></tr>
 *   <tr><td>GET /api/v1/ping</td><td>MIND 或 BODY</td><td>200 + 回显当前角色</td></tr>
 *   <tr><td>GET /api/v1/ping/mind</td><td>仅 MIND</td><td>BODY 调用返回 40301</td></tr>
 *   <tr><td>GET /api/v1/ping/body</td><td>仅 BODY</td><td>MIND 调用返回 40301</td></tr>
 *   <tr><td>GET /api/v1/ping/public</td><td>无需角色</td><td>任何请求 200（验证 Filter 不强制 Header）</td></tr>
 * </table>
 *
 * <p>本类直接放在 {@code com.loree} 根包，而非 {@code com.loree.xxx} 子包 —— Spring Modulith
 * 将子包识别为 "模块"，根包下的类则被视为 bootstrap 层，不触发模块检测。
 */
@RestController
@RequestMapping("/api/v1/ping")
@Tag(name = "Ping（冒烟探针）", description = "验证基础平台链路的只读端点，业务上线后可移除")
public class PingController {

    @GetMapping
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "通用探针 —— 双角色均可调用")
    public ApiResponse<Map<String, Object>> pingAll() {
        return ApiResponse.ok(payload("ping-all"));
    }

    @GetMapping("/mind")
    @RequireRole(Role.MIND)
    @Operation(summary = "仅 MIND 可调用的探针")
    public ApiResponse<Map<String, Object>> pingMind() {
        return ApiResponse.ok(payload("ping-mind"));
    }

    @GetMapping("/body")
    @RequireRole(Role.BODY)
    @Operation(summary = "仅 BODY 可调用的探针")
    public ApiResponse<Map<String, Object>> pingBody() {
        return ApiResponse.ok(payload("ping-body"));
    }

    @GetMapping("/public")
    @Operation(summary = "无鉴权公共探针 —— 不带 X-Current-Role 也能访问")
    public ApiResponse<Map<String, Object>> pingPublic() {
        return ApiResponse.ok(payload("ping-public"));
    }

    private Map<String, Object> payload(String endpoint) {
        return Map.of(
                "endpoint", endpoint,
                "currentRole", RoleContextHolder.currentRole()
                        .map(Enum::name)
                        .orElse("(none)"),
                "serverTime", Instant.now().toString()
        );
    }
}
