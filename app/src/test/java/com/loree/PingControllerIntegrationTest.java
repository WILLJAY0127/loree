package com.loree;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Ping 端点端到端集成测试 —— M1.3 的链路冒烟。
 *
 * <p>一次性验证：
 * <ul>
 *   <li>{@code RoleContextFilter} 正确读取 {@code X-Current-Role} 并清理</li>
 *   <li>{@code RoleAuthorizationAspect} 根据 {@code @RequireRole} 正确放行 / 拒绝</li>
 *   <li>{@code GlobalExceptionHandler} 把 {@link com.loree.infra.web.MissingRoleHeaderException} / {@link com.loree.shared.security.RoleAccessDeniedException} 映射成标准 {@code ApiError}</li>
 *   <li>统一响应 {@link com.loree.infra.web.ApiResponse} 字段格式正确</li>
 *   <li>公共端点（无 {@code @RequireRole}）不受影响</li>
 * </ul>
 *
 * <p>依赖真实 PostgreSQL（loree_test 库），因为完整 Spring 上下文包含 Flyway 迁移。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PingControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    // --- /api/v1/ping —— 双角色允许 ---

    @Test
    @DisplayName("/ping 带 MIND 头 → 200，回显 currentRole=MIND")
    void pingAll_with_mind_should_return_ok() throws Exception {
        mockMvc.perform(get("/api/v1/ping").header("X-Current-Role", "MIND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.endpoint").value("ping-all"))
                .andExpect(jsonPath("$.data.currentRole").value("MIND"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    @DisplayName("/ping 带 BODY 头 → 200")
    void pingAll_with_body_should_return_ok() throws Exception {
        mockMvc.perform(get("/api/v1/ping").header("X-Current-Role", "BODY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentRole").value("BODY"));
    }

    @Test
    @DisplayName("/ping 不带头 → 403 + 40302")
    void pingAll_without_header_should_return_40302() throws Exception {
        mockMvc.perform(get("/api/v1/ping"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40302))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("X-Current-Role")));
    }

    // --- /api/v1/ping/mind —— 仅 MIND ---

    @Test
    @DisplayName("/ping/mind 带 MIND 头 → 200")
    void pingMind_with_mind_should_return_ok() throws Exception {
        mockMvc.perform(get("/api/v1/ping/mind").header("X-Current-Role", "MIND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.endpoint").value("ping-mind"));
    }

    @Test
    @DisplayName("/ping/mind 带 BODY 头 → 403 + 40301，detail.currentRole=BODY")
    void pingMind_with_body_should_return_40301() throws Exception {
        mockMvc.perform(get("/api/v1/ping/mind").header("X-Current-Role", "BODY"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301))
                .andExpect(jsonPath("$.detail.currentRole").value("BODY"));
    }

    // --- /api/v1/ping/body —— 仅 BODY ---

    @Test
    @DisplayName("/ping/body 带 MIND 头 → 403 + 40301")
    void pingBody_with_mind_should_return_40301() throws Exception {
        mockMvc.perform(get("/api/v1/ping/body").header("X-Current-Role", "MIND"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));
    }

    // --- /api/v1/ping/public —— 无鉴权 ---

    @Test
    @DisplayName("/ping/public 不带头 → 200，currentRole=(none)")
    void pingPublic_without_header_should_return_ok() throws Exception {
        mockMvc.perform(get("/api/v1/ping/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.currentRole").value("(none)"));
    }

    // --- 无效 Header 值 —— Filter 阻断在 AOP 之前 ---

    @Test
    @DisplayName("非法 Header 值 → 400 + 40000")
    void invalid_role_header_should_return_400() throws Exception {
        mockMvc.perform(get("/api/v1/ping/public").header("X-Current-Role", "GHOST"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }
}
