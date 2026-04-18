package com.loree.knowledge.infrastructure.web;

import com.loree.LoreeApplication;
import com.loree.knowledge.application.command.CreateKnowledgeCommand;
import com.loree.knowledge.application.command.CreateKnowledgeCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommand;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommandHandler;
import com.loree.knowledge.domain.knowledge.Priority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link TagController} 端到端集成测试 —— Phase 3 / M2 块 D3。
 *
 * <h3>覆盖目标</h3>
 * <ul>
 *   <li>GET /api/v1/tags 按 usage_count DESC 排序，tie-break tag_name ASC</li>
 *   <li>keyword 前缀模糊匹配：ILIKE 不区分大小写，LIKE 通配符被转义</li>
 *   <li>limit 参数：默认 20、下限 1、上限 {@code ListTagsQuery.MAX_LIMIT} = 100</li>
 *   <li>角色：MIND / BODY 双角色均放行</li>
 *   <li>TagsUpdated 事件的 tag_view usage_count diff 反映在接口返回中</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TagControllerIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;

    @Autowired CreateKnowledgeCommandHandler createHandler;
    @Autowired EditKnowledgeTagsCommandHandler editTagsHandler;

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

        projectId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO project_view
                    (project_id, name, goal, period, task_count, done_count, created_at, updated_at)
                VALUES (?, 'CS61A', '掌握递归', '12 周', 0, 0, now(), now())
                """, projectId);
    }

    @Nested
    @DisplayName("GET /api/v1/tags")
    class ListTags {

        @Test
        @DisplayName("无 keyword → 按 usage_count DESC 返回；空 DB → 空数组")
        void list_all_by_usage_desc() throws Exception {
            seed("递归");                         // 1
            seed("递归");                         // 2
            seed("递归");                         // 3
            seed("函数式");                       // 1
            seed("函数式");                       // 2
            seed("Python");                       // 1

            mockMvc.perform(get("/api/v1/tags")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.length()").value(3))
                    .andExpect(jsonPath("$.data[0].tagName").value("递归"))
                    .andExpect(jsonPath("$.data[0].usageCount").value(3))
                    .andExpect(jsonPath("$.data[1].tagName").value("函数式"))
                    .andExpect(jsonPath("$.data[1].usageCount").value(2))
                    .andExpect(jsonPath("$.data[2].tagName").value("Python"))
                    .andExpect(jsonPath("$.data[2].usageCount").value(1));
        }

        @Test
        @DisplayName("空 tag_view → 空数组而非 404")
        void list_empty_returns_empty_array() throws Exception {
            mockMvc.perform(get("/api/v1/tags")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }

        @Test
        @DisplayName("usage_count tie-break → tag_name ASC")
        void list_tie_break_tag_name_asc() throws Exception {
            seed("bbb");
            seed("aaa");
            seed("ccc");

            mockMvc.perform(get("/api/v1/tags")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].tagName").value("aaa"))
                    .andExpect(jsonPath("$.data[1].tagName").value("bbb"))
                    .andExpect(jsonPath("$.data[2].tagName").value("ccc"));
        }

        @Test
        @DisplayName("keyword 前缀模糊：'递' → 仅匹配以'递'开头")
        void list_keyword_prefix() throws Exception {
            seed("递归");
            seed("递推");
            seed("函数式");

            mockMvc.perform(get("/api/v1/tags")
                            .param("keyword", "递")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(2))
                    .andExpect(jsonPath("$.data[*].tagName",
                            org.hamcrest.Matchers.containsInAnyOrder("递归", "递推")));
        }

        @Test
        @DisplayName("keyword ILIKE 不区分大小写")
        void list_keyword_case_insensitive() throws Exception {
            seed("Python");
            seed("Java");

            mockMvc.perform(get("/api/v1/tags")
                            .param("keyword", "pyt")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].tagName").value("Python"));
        }

        @Test
        @DisplayName("keyword 中 '%' 被转义 → 不触发 SQL 通配符")
        void list_keyword_escapes_percent() throws Exception {
            seed("递归");
            seed("Python");

            mockMvc.perform(get("/api/v1/tags")
                            .param("keyword", "%")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }

        @Test
        @DisplayName("limit 截断 → 默认 20，指定 2 → 只取前 2 条")
        void list_limit_applies() throws Exception {
            seed("递归"); seed("递归"); seed("递归");
            seed("函数式"); seed("函数式");
            seed("Python");

            mockMvc.perform(get("/api/v1/tags")
                            .param("limit", "2")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(2))
                    .andExpect(jsonPath("$.data[0].tagName").value("递归"))
                    .andExpect(jsonPath("$.data[1].tagName").value("函数式"));
        }

        @Test
        @DisplayName("limit 非法（0 / 超 100）→ 40000 / 400")
        void list_invalid_limit_returns_40000() throws Exception {
            mockMvc.perform(get("/api/v1/tags")
                            .param("limit", "0")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));

            mockMvc.perform(get("/api/v1/tags")
                            .param("limit", "101")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("MIND / BODY 均可访问；缺角色 → 40302")
        void list_roles() throws Exception {
            seed("递归");

            mockMvc.perform(get("/api/v1/tags")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/v1/tags")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/v1/tags"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }

        @Test
        @DisplayName("TagsUpdated 事件反映：移除标签后 usage_count 递减")
        void list_reflects_tags_updated_decrement() throws Exception {
            UUID k1 = seed("递归", "函数式");
            seed("递归");

            mockMvc.perform(get("/api/v1/tags")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(jsonPath("$.data[0].tagName").value("递归"))
                    .andExpect(jsonPath("$.data[0].usageCount").value(2))
                    .andExpect(jsonPath("$.data[1].tagName").value("函数式"))
                    .andExpect(jsonPath("$.data[1].usageCount").value(1));

            editTagsHandler.handle(new EditKnowledgeTagsCommand(k1, List.of("Python")));

            mockMvc.perform(get("/api/v1/tags")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(jsonPath("$.data[*].tagName",
                            org.hamcrest.Matchers.hasItems("递归", "函数式", "Python")))
                    .andExpect(jsonPath("$.data[?(@.tagName=='递归')].usageCount")
                            .value(org.hamcrest.Matchers.hasItem(1)))
                    .andExpect(jsonPath("$.data[?(@.tagName=='函数式')].usageCount")
                            .value(org.hamcrest.Matchers.hasItem(0)))
                    .andExpect(jsonPath("$.data[?(@.tagName=='Python')].usageCount")
                            .value(org.hamcrest.Matchers.hasItem(1)));
        }
    }

    // ============================================================================= helpers

    private UUID seed(String... tags) {
        return createHandler.handle(new CreateKnowledgeCommand(
                projectId, "content-" + UUID.randomUUID(), List.of(tags), Priority.P2)).value();
    }
}
