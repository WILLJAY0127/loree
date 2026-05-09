package com.loree;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * §S5.1 角色切换审计 + §S5.2 用户设置 —— 集成测试。
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformSettingsApiIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void resetPlatformTables() {
        jdbc.update("DELETE FROM role_switch_audit");
        jdbc.update("""
                UPDATE user_setting
                   SET retro_enabled = FALSE,
                       stats_enabled = FALSE,
                       inspection_day = 'SUNDAY',
                       updated_at = now()
                 WHERE id = 1
                """);
    }

    @Nested
    @DisplayName("GET /api/v1/settings")
    class GetSettings {

        @Test
        @DisplayName("MIND → 200 默认三字段")
        void mind_ok() throws Exception {
            mockMvc.perform(get("/api/v1/settings").header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.retroEnabled").value(false))
                    .andExpect(jsonPath("$.data.statsEnabled").value(false))
                    .andExpect(jsonPath("$.data.inspectionDay").value("SUNDAY"));
        }

        @Test
        @DisplayName("缺角色头 → 40302")
        void missing_role() throws Exception {
            mockMvc.perform(get("/api/v1/settings"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }
    }

    @Nested
    @DisplayName("PUT /api/v1/settings")
    class PutSettings {

        @Test
        @DisplayName("MIND 部分更新 → GET 可见")
        void mind_merge() throws Exception {
            String body = json.writeValueAsString(Map.of(
                    "retroEnabled", true,
                    "inspectionDay", "SATURDAY"));

            mockMvc.perform(put("/api/v1/settings")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));

            mockMvc.perform(get("/api/v1/settings").header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.retroEnabled").value(true))
                    .andExpect(jsonPath("$.data.statsEnabled").value(false))
                    .andExpect(jsonPath("$.data.inspectionDay").value("SATURDAY"));
        }

        @Test
        @DisplayName("BODY → 40301")
        void body_forbidden() throws Exception {
            mockMvc.perform(put("/api/v1/settings")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("retroEnabled", true))))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }

        @Test
        @DisplayName("无效 inspectionDay → 40000")
        void bad_day() throws Exception {
            mockMvc.perform(put("/api/v1/settings")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("inspectionDay", "FUNDAY"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("空对象 → 40000")
        void empty_body() throws Exception {
            mockMvc.perform(put("/api/v1/settings")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/role/switch")
    class RoleSwitch {

        @Test
        @DisplayName("MIND 切到 BODY → 200 + 审计一行")
        void switch_records_audit() throws Exception {
            String body = json.writeValueAsString(Map.of("role", "BODY"));

            mockMvc.perform(post("/api/v1/role/switch")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.currentRole").value("BODY"));

            Long n = jdbc.queryForObject("SELECT COUNT(*) FROM role_switch_audit", Long.class);
            assertThat(n).isEqualTo(1);
            String toRole = jdbc.queryForObject(
                    "SELECT to_role FROM role_switch_audit ORDER BY id DESC LIMIT 1",
                    String.class);
            assertThat(toRole).isEqualTo("BODY");
        }

        @Test
        @DisplayName("缺角色头 → 40302")
        void missing_role() throws Exception {
            mockMvc.perform(post("/api/v1/role/switch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("role", "MIND"))))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }
    }
}
