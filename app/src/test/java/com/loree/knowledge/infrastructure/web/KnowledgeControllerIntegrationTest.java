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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link KnowledgeController} 端到端集成测试 —— Phase 3 / M2 块 D1 收官。
 *
 * <p>一次性验证：
 * <ul>
 *   <li>Filter + AOP：{@code X-Current-Role} 头缺失 → 40302；角色限定生效
 *       （写操作 MIND 独占，查询 MIND/BODY 均放行）</li>
 *   <li>@Valid 校验：content 空白 / tags 0 或 4 个 / priority 非 P1~P3 → 40000</li>
 *   <li>Controller → Command → Handler → EventStore → Projection 全链路</li>
 *   <li>{@link KnowledgeExceptionHandler}：40403 / 40908 / 40909 精确映射</li>
 *   <li>复用 Task BC 的 40401：{@code UnknownProjectException}</li>
 *   <li>查询端点：筛选 / 分页 / 详情含 linkedKnowledge / 404</li>
 *   <li>成功响应：状态码 + Location 头 + {@code code}/{@code data}/{@code timestamp} 信封</li>
 * </ul>
 *
 * <p>D1 不覆盖 {@code /api/v1/knowledge-links}、{@code /api/v1/tags}、
 * {@code /api/v1/knowledge-network/stats} 三类端点，由 D2 续做。
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class KnowledgeControllerIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Autowired CreateKnowledgeCommandHandler createHandler;
    @Autowired ArchiveKnowledgeCommandHandler archiveCmdHandler;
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
    // POST /api/v1/knowledge —— 独立创建
    // ============================================================

    @Nested
    @DisplayName("POST /api/v1/knowledge")
    class CreateKnowledge {

        @Test
        @DisplayName("MIND + 完整 body → 201 + Location + data.knowledgeId")
        void createKnowledge_mind_valid_returns_201() throws Exception {
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    projectId,
                    "递归函数必须有 base case，否则栈溢出",
                    List.of("递归", "函数式"),
                    "P1"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(header().exists("Location"))
                    .andExpect(header().string("Location",
                            org.hamcrest.Matchers.startsWith("/api/v1/knowledge/")))
                    .andExpect(jsonPath("$.code").value(201))
                    .andExpect(jsonPath("$.data.knowledgeId").isString())
                    .andExpect(jsonPath("$.timestamp").exists());
        }

        @Test
        @DisplayName("BODY 角色 → 40301 / 403（创建为 MIND 独占）")
        void createKnowledge_body_role_returns_40301() throws Exception {
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    projectId, "内容", List.of("tag"), "P2"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }

        @Test
        @DisplayName("缺 X-Current-Role → 40302 / 403")
        void createKnowledge_missing_role_returns_40302() throws Exception {
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    projectId, "内容", List.of("tag"), "P2"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }

        @Test
        @DisplayName("content 空白 → 40000 / 400")
        void createKnowledge_blank_content_returns_40000() throws Exception {
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    projectId, "   ", List.of("tag"), "P2"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("tags 为空数组 → 40000 / 400")
        void createKnowledge_empty_tags_returns_40000() throws Exception {
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    projectId, "内容", List.of(), "P2"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("tags 超 3 个 → 40000 / 400")
        void createKnowledge_too_many_tags_returns_40000() throws Exception {
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    projectId, "内容", List.of("a", "b", "c", "d"), "P2"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("priority 非 P1~P3 → 40000 / 400")
        void createKnowledge_invalid_priority_returns_40000() throws Exception {
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    projectId, "内容", List.of("tag"), "P4"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("项目不存在 → 40401 / 404")
        void createKnowledge_unknown_project_returns_40401() throws Exception {
            UUID ghost = UUID.randomUUID();
            String body = json.writeValueAsString(new CreateKnowledgeRequest(
                    ghost, "内容", List.of("tag"), "P2"));

            mockMvc.perform(post("/api/v1/knowledge")
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40401))
                    .andExpect(jsonPath("$.detail.projectId").value(ghost.toString()));
        }
    }

    // ============================================================
    // PUT /api/v1/knowledge/{id}/content
    // ============================================================

    @Nested
    @DisplayName("PUT /api/v1/knowledge/{id}/content")
    class EditContent {

        @Test
        @DisplayName("活跃态 + 新内容 → 200")
        void editContent_active_ok() throws Exception {
            UUID kid = seedKnowledge("原内容", List.of("tag"));
            String body = json.writeValueAsString(new EditKnowledgeContentRequest("新内容"));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/content", kid)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
        }

        @Test
        @DisplayName("知识点不存在 → 40403 / 404 + detail.knowledgeId")
        void editContent_missing_returns_40403() throws Exception {
            UUID ghost = UUID.randomUUID();
            String body = json.writeValueAsString(new EditKnowledgeContentRequest("新内容"));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/content", ghost)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40403))
                    .andExpect(jsonPath("$.detail.knowledgeId").value(ghost.toString()));
        }

        @Test
        @DisplayName("已归档 → 40908 / 409 + detail.currentlyArchived=true")
        void editContent_archived_returns_40908() throws Exception {
            UUID kid = seedKnowledge("原内容", List.of("tag"));
            archiveCmdHandler.handle(new ArchiveKnowledgeCommand(kid));

            String body = json.writeValueAsString(new EditKnowledgeContentRequest("新内容"));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/content", kid)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40908))
                    .andExpect(jsonPath("$.detail.currentlyArchived").value(true))
                    .andExpect(jsonPath("$.detail.attemptedAction").value("changeContent"));
        }

        @Test
        @DisplayName("BODY 角色 → 40301 / 403")
        void editContent_body_returns_40301() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("tag"));
            String body = json.writeValueAsString(new EditKnowledgeContentRequest("新内容"));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/content", kid)
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }
    }

    // ============================================================
    // PUT /api/v1/knowledge/{id}/tags + /priority smoke
    // ============================================================

    @Nested
    @DisplayName("PUT /api/v1/knowledge/{id}/tags & /priority")
    class EditTagsAndPriority {

        @Test
        @DisplayName("editTags 活跃态 + 新集合 → 200")
        void editTags_ok() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("原"));
            String body = json.writeValueAsString(new EditKnowledgeTagsRequest(
                    List.of("新A", "新B")));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/tags", kid)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
        }

        @Test
        @DisplayName("editTags 空列表 → 40000 / 400")
        void editTags_empty_returns_40000() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("原"));
            String body = json.writeValueAsString(new EditKnowledgeTagsRequest(List.of()));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/tags", kid)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("editPriority 活跃态 P1 → 200")
        void editPriority_ok() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("tag"));
            String body = json.writeValueAsString(new EditKnowledgePriorityRequest("P1"));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/priority", kid)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
        }

        @Test
        @DisplayName("editPriority 非法值 → 40000 / 400")
        void editPriority_invalid_returns_40000() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("tag"));
            String body = json.writeValueAsString(new EditKnowledgePriorityRequest("P9"));

            mockMvc.perform(put("/api/v1/knowledge/{kid}/priority", kid)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }
    }

    // ============================================================
    // POST /api/v1/knowledge/{id}/archive & /restore
    // ============================================================

    @Nested
    @DisplayName("POST /api/v1/knowledge/{id}/archive & /restore")
    class ArchiveRestore {

        @Test
        @DisplayName("archive 活跃 → 200")
        void archive_active_ok() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("tag"));

            mockMvc.perform(post("/api/v1/knowledge/{kid}/archive", kid)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
        }

        @Test
        @DisplayName("archive 已归档 → 40908 / 409")
        void archive_already_archived_returns_40908() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("tag"));
            archiveCmdHandler.handle(new ArchiveKnowledgeCommand(kid));

            mockMvc.perform(post("/api/v1/knowledge/{kid}/archive", kid)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40908))
                    .andExpect(jsonPath("$.detail.attemptedAction").value("archive"));
        }

        @Test
        @DisplayName("restore 已归档 → 200")
        void restore_archived_ok() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("tag"));
            archiveCmdHandler.handle(new ArchiveKnowledgeCommand(kid));

            mockMvc.perform(post("/api/v1/knowledge/{kid}/restore", kid)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
        }

        @Test
        @DisplayName("restore 活跃 → 40909 / 409 + detail.currentlyArchived=false")
        void restore_active_returns_40909() throws Exception {
            UUID kid = seedKnowledge("内容", List.of("tag"));

            mockMvc.perform(post("/api/v1/knowledge/{kid}/restore", kid)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40909))
                    .andExpect(jsonPath("$.detail.currentlyArchived").value(false))
                    .andExpect(jsonPath("$.detail.attemptedAction").value("restore"));
        }
    }

    // ============================================================
    // GET /api/v1/knowledge —— 列表
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/knowledge")
    class ListKnowledge {

        @Test
        @DisplayName("无筛选 → 默认只看活跃，按 updated_at DESC")
        void list_default_active_only() throws Exception {
            UUID first = seedKnowledge("A", List.of("tagA"));
            Thread.sleep(10);
            UUID second = seedKnowledge("B", List.of("tagB"));
            UUID archived = seedKnowledge("Arc", List.of("tagC"));
            archiveCmdHandler.handle(new ArchiveKnowledgeCommand(archived));

            mockMvc.perform(get("/api/v1/knowledge")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.totalElements").value(2))
                    .andExpect(jsonPath("$.data.content.length()").value(2))
                    .andExpect(jsonPath("$.data.content[0].knowledgeId").value(second.toString()))
                    .andExpect(jsonPath("$.data.content[1].knowledgeId").value(first.toString()))
                    .andExpect(jsonPath("$.data.page").value(0))
                    .andExpect(jsonPath("$.data.size").value(20))
                    .andExpect(jsonPath("$.data.totalPages").value(1));
        }

        @Test
        @DisplayName("projectId 过滤 → 仅命中该项目")
        void list_filter_by_project() throws Exception {
            seedKnowledge("A", List.of("tagA"));

            UUID otherProject = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO project_view
                        (project_id, name, goal, period, task_count, done_count, created_at, updated_at)
                    VALUES (?, '法律', '民法', '4 周', 0, 0, now(), now())
                    """, otherProject);
            createHandler.handle(new CreateKnowledgeCommand(
                    otherProject, "其他项目内容", List.of("民法"), Priority.P2));

            mockMvc.perform(get("/api/v1/knowledge")
                            .param("projectId", otherProject.toString())
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].projectName").value("法律"));
        }

        @Test
        @DisplayName("priority=P1 过滤 → 仅高优先级")
        void list_filter_by_priority() throws Exception {
            createHandler.handle(new CreateKnowledgeCommand(
                    projectId, "高危", List.of("重要"), Priority.P1));
            createHandler.handle(new CreateKnowledgeCommand(
                    projectId, "一般", List.of("其他"), Priority.P3));

            mockMvc.perform(get("/api/v1/knowledge")
                            .param("priority", "P1")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].priority").value("P1"))
                    .andExpect(jsonPath("$.data.content[0].content").value("高危"));
        }

        @Test
        @DisplayName("tag 过滤 → JSONB 精确包含")
        void list_filter_by_tag() throws Exception {
            createHandler.handle(new CreateKnowledgeCommand(
                    projectId, "A", List.of("递归", "函数式"), Priority.P2));
            createHandler.handle(new CreateKnowledgeCommand(
                    projectId, "B", List.of("Python"), Priority.P2));

            mockMvc.perform(get("/api/v1/knowledge")
                            .param("tag", "递归")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].content").value("A"));
        }

        @Test
        @DisplayName("isArchived=true → 只返回归档项")
        void list_filter_by_archived_true() throws Exception {
            UUID active = seedKnowledge("活", List.of("tag"));
            UUID archived = seedKnowledge("归", List.of("tag"));
            archiveCmdHandler.handle(new ArchiveKnowledgeCommand(archived));

            mockMvc.perform(get("/api/v1/knowledge")
                            .param("isArchived", "true")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].knowledgeId").value(archived.toString()))
                    .andExpect(jsonPath("$.data.content[0].isArchived").value(true));
        }

        @Test
        @DisplayName("size=1 分页 → page=1 取第二条")
        void list_pagination() throws Exception {
            UUID first = seedKnowledge("A", List.of("tag"));
            Thread.sleep(10);
            UUID second = seedKnowledge("B", List.of("tag"));

            mockMvc.perform(get("/api/v1/knowledge")
                            .param("size", "1")
                            .param("page", "1")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(2))
                    .andExpect(jsonPath("$.data.totalPages").value(2))
                    .andExpect(jsonPath("$.data.content.length()").value(1))
                    .andExpect(jsonPath("$.data.content[0].knowledgeId").value(first.toString()));
        }

        @Test
        @DisplayName("空结果 → 零长 content 而非 404")
        void list_empty_returns_empty_page() throws Exception {
            mockMvc.perform(get("/api/v1/knowledge")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(0))
                    .andExpect(jsonPath("$.data.content").isArray())
                    .andExpect(jsonPath("$.data.content.length()").value(0));
        }
    }

    // ============================================================
    // GET /api/v1/knowledge/{id} —— 详情
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/knowledge/{id}")
    class Detail {

        @Test
        @DisplayName("活跃知识点 + 一条关联 → 返回完整字段 + linkedKnowledge")
        void detail_with_links() throws Exception {
            UUID a = seedKnowledge("A 内容", List.of("递归"));
            UUID b = seedKnowledge("B 内容", List.of("函数式"));
            createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            mockMvc.perform(get("/api/v1/knowledge/{kid}", a)
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.knowledgeId").value(a.toString()))
                    .andExpect(jsonPath("$.data.content").value("A 内容"))
                    .andExpect(jsonPath("$.data.projectName").value("CS61A"))
                    .andExpect(jsonPath("$.data.tags[0]").value("递归"))
                    .andExpect(jsonPath("$.data.priority").value("P2"))
                    .andExpect(jsonPath("$.data.isArchived").value(false))
                    .andExpect(jsonPath("$.data.linkedKnowledge.length()").value(1))
                    .andExpect(jsonPath("$.data.linkedKnowledge[0].knowledgeId").value(b.toString()))
                    .andExpect(jsonPath("$.data.linkedKnowledge[0].content").value("B 内容"))
                    .andExpect(jsonPath("$.data.linkedKnowledge[0].tags[0]").value("函数式"))
                    .andExpect(jsonPath("$.data.linkedKnowledge[0].linkId").isString())
                    .andExpect(jsonPath("$.data.reviewNotes").isArray())
                    .andExpect(jsonPath("$.data.reviewNotes.length()").value(0));
        }

        @Test
        @DisplayName("无关联 → linkedKnowledge 为空数组")
        void detail_no_links() throws Exception {
            UUID kid = seedKnowledge("孤岛", List.of("tag"));

            mockMvc.perform(get("/api/v1/knowledge/{kid}", kid)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.linkedKnowledge").isArray())
                    .andExpect(jsonPath("$.data.linkedKnowledge.length()").value(0));
        }

        @Test
        @DisplayName("不存在 → 40403 / 404")
        void detail_missing_returns_40403() throws Exception {
            UUID ghost = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/knowledge/{kid}", ghost)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40403))
                    .andExpect(jsonPath("$.detail.knowledgeId").value(ghost.toString()));
        }
    }

    // ============================================================
    // GET /api/v1/knowledge/{id}/recommendations —— D3 关联推荐
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/knowledge/{id}/recommendations")
    class Recommendations {

        @Test
        @DisplayName("共同标签 + 同项目 + 无匹配 → 按 COMMON_TAG > SAME_PROJECT 排序，不命中的不返回")
        void recommendations_mixed_reasons() throws Exception {
            UUID source = seedKnowledge("源", List.of("递归", "函数式"));
            UUID commonTag = seedKnowledge("同标签", List.of("递归"));
            UUID sameProject = seedKnowledge("同项目异标签", List.of("Python"));

            UUID otherProject = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO project_view
                        (project_id, name, goal, period, task_count, done_count, created_at, updated_at)
                    VALUES (?, '法律', '民法', '4 周', 0, 0, now(), now())
                    """, otherProject);
            createHandler.handle(new CreateKnowledgeCommand(
                    otherProject, "不相关", List.of("民法"), Priority.P2));

            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", source)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.length()").value(2))
                    .andExpect(jsonPath("$.data[0].knowledgeId").value(commonTag.toString()))
                    .andExpect(jsonPath("$.data[0].matchReason").value("COMMON_TAG"))
                    .andExpect(jsonPath("$.data[0].commonTags[0]").value("递归"))
                    .andExpect(jsonPath("$.data[1].knowledgeId").value(sameProject.toString()))
                    .andExpect(jsonPath("$.data[1].matchReason").value("SAME_PROJECT"))
                    .andExpect(jsonPath("$.data[1].commonTags.length()").value(0));
        }

        @Test
        @DisplayName("已归档候选 → 从推荐中过滤")
        void recommendations_archived_filtered() throws Exception {
            UUID source = seedKnowledge("源", List.of("递归"));
            UUID archivedCandidate = seedKnowledge("归档共同标签", List.of("递归"));
            archiveCmdHandler.handle(new ArchiveKnowledgeCommand(archivedCandidate));

            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", source)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }

        @Test
        @DisplayName("已建立关联的候选 → 从推荐中过滤")
        void recommendations_already_linked_filtered() throws Exception {
            UUID source = seedKnowledge("源", List.of("递归"));
            UUID linked = seedKnowledge("已关联", List.of("递归"));
            UUID unlinked = seedKnowledge("未关联", List.of("递归"));
            createLinkHandler.handle(new CreateKnowledgeLinkCommand(source, linked));

            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", source)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].knowledgeId").value(unlinked.toString()));
        }

        @Test
        @DisplayName("源不存在 → 40403 / 404")
        void recommendations_unknown_source_returns_40403() throws Exception {
            UUID ghost = UUID.randomUUID();
            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", ghost)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40403))
                    .andExpect(jsonPath("$.detail.knowledgeId").value(ghost.toString()));
        }

        @Test
        @DisplayName("BODY 角色 → 40301 / 403")
        void recommendations_body_returns_40301() throws Exception {
            UUID source = seedKnowledge("源", List.of("递归"));
            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", source)
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }

        @Test
        @DisplayName("limit 非法（0 / 超 50）→ 40000 / 400")
        void recommendations_invalid_limit_returns_40000() throws Exception {
            UUID source = seedKnowledge("源", List.of("递归"));
            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", source)
                            .param("limit", "0")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", source)
                            .param("limit", "51")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("limit 截断：3 个匹配但 limit=2 → 返回前 2 个")
        void recommendations_limit_trims() throws Exception {
            UUID source = seedKnowledge("源", List.of("递归"));
            seedKnowledge("候1", List.of("递归"));
            seedKnowledge("候2", List.of("递归"));
            seedKnowledge("候3", List.of("递归"));

            mockMvc.perform(get("/api/v1/knowledge/{kid}/recommendations", source)
                            .param("limit", "2")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(2));
        }
    }

    // ============================================================
    // 辅助
    // ============================================================

    private UUID seedKnowledge(String content, List<String> tags) {
        return createHandler.handle(
                new CreateKnowledgeCommand(projectId, content, tags, Priority.P2)).value();
    }
}
