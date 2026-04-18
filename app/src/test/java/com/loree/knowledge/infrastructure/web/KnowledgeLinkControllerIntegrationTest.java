package com.loree.knowledge.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.LoreeApplication;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommand;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeCommand;
import com.loree.knowledge.application.command.CreateKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommand;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommandHandler;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.knowledge.domain.link.KnowledgeLinkId;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link KnowledgeLinkController} 端到端集成测试 —— Phase 3 / M2 块 D2 收官。
 *
 * <p>覆盖：
 * <ul>
 *   <li>POST /api/v1/knowledge-links Happy Path：201 + Location + data.linkId</li>
 *   <li>角色限定：BODY → 40301；缺头 → 40302</li>
 *   <li>Jakarta 校验：fromId/toId 为 null → 40000</li>
 *   <li>领域错误：
 *     <ul>
 *       <li>自关联 → 40912 / 409</li>
 *       <li>任一端不存在 → 40403 / 404</li>
 *       <li>任一端已归档 → 40911 / 409</li>
 *       <li>端点对已存在活跃关联 → 40910 / 409（含反向顺序判重）</li>
 *     </ul>
 *   </li>
 *   <li>DELETE /api/v1/knowledge-links/{id} Happy Path：204 + Link 被投影删除</li>
 *   <li>DELETE 幂等：二次删除同 linkId 仍 204（AlreadyRemoved 被 Controller 吞吃）</li>
 *   <li>DELETE 不存在 linkId → 40405 / 404（"从未存在" 与 "已删除" 语义分开）</li>
 *   <li>成功响应信封：code / data / timestamp</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class KnowledgeLinkControllerIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Autowired CreateKnowledgeCommandHandler createKnowledgeHandler;
    @Autowired ArchiveKnowledgeCommandHandler archiveHandler;
    @Autowired CreateKnowledgeLinkCommandHandler createLinkHandler;

    private UUID projectId;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE project_view");
        jdbc.update("TRUNCATE TABLE task_board_view");
        jdbc.update("TRUNCATE TABLE task_detail_view");
        jdbc.update("TRUNCATE TABLE knowledge_list_view");
        jdbc.update("TRUNCATE TABLE knowledge_detail_view");
        jdbc.update("TRUNCATE TABLE knowledge_link_view");
        jdbc.update("TRUNCATE TABLE tag_view");
        jdbc.update("""
                UPDATE knowledge_network_stats
                   SET active_count = 0, archived_count = 0, link_count = 0,
                       orphan_count = 0, week_new_count = 0, week_new_link_count = 0,
                       last_inspection_at = NULL, updated_at = now()
                 WHERE id = 1
                """);

        projectId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO project_view
                    (project_id, name, goal, period, task_count, done_count, created_at, updated_at)
                VALUES (?, 'CS61A', '掌握递归', '12 周', 0, 0, now(), now())
                """, projectId);
    }

    // ============================================================
    // POST /api/v1/knowledge-links
    // ============================================================

    @Nested
    @DisplayName("POST /api/v1/knowledge-links")
    class CreateLink {

        @Test
        @DisplayName("MIND + 两个活跃知识点 → 201 + Location + data.linkId")
        void createLink_mind_valid_returns_201() throws Exception {
            UUID a = seedKnowledge("递归 A", List.of("递归"));
            UUID b = seedKnowledge("尾调用 B", List.of("函数式"));
            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(a, b));

            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(header().exists("Location"))
                    .andExpect(header().string("Location",
                            org.hamcrest.Matchers.startsWith("/api/v1/knowledge-links/")))
                    .andExpect(jsonPath("$.code").value(201))
                    .andExpect(jsonPath("$.data.linkId").isString())
                    .andExpect(jsonPath("$.timestamp").exists());

            Long rows = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM knowledge_link_view WHERE from_id IN (?, ?) AND to_id IN (?, ?)",
                    Long.class, a, b, a, b);
            assertThat(rows).isEqualTo(1L);
        }

        @Test
        @DisplayName("BODY 角色 → 40301 / 403（MIND 独占）")
        void createLink_body_role_returns_40301() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t2"));
            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(a, b));

            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }

        @Test
        @DisplayName("缺 X-Current-Role → 40302 / 403")
        void createLink_missing_role_returns_40302() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t2"));
            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(a, b));

            mockMvc.perform(post("/api/v1/knowledge-links")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }

        @Test
        @DisplayName("fromId 为 null → 40000 / 400")
        void createLink_null_fromId_returns_40000() throws Exception {
            String body = """
                    { "fromId": null, "toId": "%s" }
                    """.formatted(UUID.randomUUID());

            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("自关联 → 40912 / 409 + detail.knowledgeId")
        void createLink_self_loop_returns_40912() throws Exception {
            UUID kid = seedKnowledge("自关联", List.of("t"));
            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(kid, kid));

            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40912))
                    .andExpect(jsonPath("$.detail.knowledgeId").value(kid.toString()));
        }

        @Test
        @DisplayName("fromId 不存在 → 40403 / 404 + detail.knowledgeId")
        void createLink_ghost_from_returns_40403() throws Exception {
            UUID ghost = UUID.randomUUID();
            UUID b = seedKnowledge("B", List.of("t"));
            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(ghost, b));

            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40403))
                    .andExpect(jsonPath("$.detail.knowledgeId").value(ghost.toString()));
        }

        @Test
        @DisplayName("toId 已归档 → 40911 / 409 + detail.knowledgeId")
        void createLink_archived_endpoint_returns_40911() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t"));
            archiveHandler.handle(new ArchiveKnowledgeCommand(b));
            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(a, b));

            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40911))
                    .andExpect(jsonPath("$.detail.knowledgeId").value(b.toString()));
        }

        @Test
        @DisplayName("端点对已有活跃关联 → 40910 / 409 + 规范化 fromId/toId")
        void createLink_duplicate_returns_40910() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t"));
            createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(a, b));
            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40910));
        }

        @Test
        @DisplayName("端点对反向顺序仍判重 → 40910（无向规范化 from < to）")
        void createLink_duplicate_reverse_order_returns_40910() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t"));
            createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            String body = json.writeValueAsString(new CreateKnowledgeLinkRequest(b, a));
            mockMvc.perform(post("/api/v1/knowledge-links")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40910));
        }
    }

    // ============================================================
    // DELETE /api/v1/knowledge-links/{linkId}
    // ============================================================

    @Nested
    @DisplayName("DELETE /api/v1/knowledge-links/{linkId}")
    class DeleteLink {

        @Test
        @DisplayName("MIND + 活跃 linkId → 204 + knowledge_link_view 删行")
        void deleteLink_active_returns_204() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t"));
            KnowledgeLinkId linkId = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            mockMvc.perform(delete("/api/v1/knowledge-links/{id}", linkId.value())
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNoContent());

            Long rows = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM knowledge_link_view WHERE link_id = ?",
                    Long.class, linkId.value());
            assertThat(rows).isEqualTo(0L);
        }

        @Test
        @DisplayName("对已删除 linkId 再次 DELETE → 仍返回 204（幂等）")
        void deleteLink_idempotent_returns_204() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t"));
            KnowledgeLinkId linkId = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            mockMvc.perform(delete("/api/v1/knowledge-links/{id}", linkId.value())
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNoContent());

            mockMvc.perform(delete("/api/v1/knowledge-links/{id}", linkId.value())
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("linkId 从未存在 → 40405 / 404 + detail.linkId")
        void deleteLink_ghost_returns_40405() throws Exception {
            UUID ghost = UUID.randomUUID();

            mockMvc.perform(delete("/api/v1/knowledge-links/{id}", ghost)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40405))
                    .andExpect(jsonPath("$.detail.linkId").value(ghost.toString()));
        }

        @Test
        @DisplayName("BODY 角色 → 40301 / 403")
        void deleteLink_body_role_returns_40301() throws Exception {
            UUID a = seedKnowledge("A", List.of("t"));
            UUID b = seedKnowledge("B", List.of("t"));
            KnowledgeLinkId linkId = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            mockMvc.perform(delete("/api/v1/knowledge-links/{id}", linkId.value())
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }
    }

    // ============================================================
    // 辅助
    // ============================================================

    private UUID seedKnowledge(String content, List<String> tags) {
        return createKnowledgeHandler.handle(
                new CreateKnowledgeCommand(projectId, content, tags, Priority.P2)).value();
    }
}
