package com.loree.review.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.LoreeApplication;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommand;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeCommand;
import com.loree.knowledge.application.command.CreateKnowledgeCommandHandler;
import com.loree.knowledge.domain.knowledge.Priority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ReviewController} 集成测试 —— M3 复习调度：今日列表 / 作答 / 历史 + 与 M2 联动。
 *
 * <p>入库时间由 {@link com.loree.knowledge.domain.knowledge.KnowledgeEvent.Deposited} 的
 * {@code Instant.now()} 决定；本测试在创建后读取 {@code review_schedule_view.next_review_date}，
 * 再用 {@link MockBean}{@code Clock} 对齐「应复习日」，避免对机器日历的依赖。
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewControllerIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Autowired CreateKnowledgeCommandHandler createHandler;
    @Autowired ArchiveKnowledgeCommandHandler archiveHandler;

    @MockBean Clock clock;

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
        jdbc.update("TRUNCATE TABLE review_schedule_view");
        jdbc.update("TRUNCATE TABLE review_history_view");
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

        clockNow(Instant.parse("2026-04-18T12:00:00Z"));
    }

    @Nested
    @DisplayName("GET /api/v1/reviews/today")
    class TodayList {

        @Test
        @DisplayName("未到应复习日 → items 为空")
        void before_due_date_returns_empty_items() throws Exception {
            UUID kid = seedKnowledge("间隔与 UTC 日期", List.of("复习"), Priority.P1);
            LocalDate due = readNextReviewDate(kid);
            clockOnUtcDate(due.minusDays(1));

            mockMvc.perform(get("/api/v1/reviews/today")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.items.length()").value(0));
        }

        @Test
        @DisplayName("应复习日当天 → 出现在列表；P1 知识点排在 P3 之前")
        void due_day_orders_p1_before_p3() throws Exception {
            UUID kP3 = seedKnowledge("P3 内容 A", List.of("a"), Priority.P3);
            UUID kP1 = seedKnowledge("P1 内容 B", List.of("b"), Priority.P1);
            LocalDate due = readNextReviewDate(kP1);
            assertThat(readNextReviewDate(kP3)).isEqualTo(due);

            clockOnUtcDate(due);

            mockMvc.perform(get("/api/v1/reviews/today")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items.length()").value(2))
                    .andExpect(jsonPath("$.data.items[0].knowledgeId").value(kP1.toString()))
                    .andExpect(jsonPath("$.data.items[1].knowledgeId").value(kP3.toString()));
        }

        @Test
        @DisplayName("归档知识点不出现在今日池")
        void archived_knowledge_excluded() throws Exception {
            UUID kid = seedKnowledge("将归档", List.of("x"), Priority.P2);
            LocalDate due = readNextReviewDate(kid);
            clockOnUtcDate(due);

            mockMvc.perform(get("/api/v1/reviews/today")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items.length()").value(1));

            archiveHandler.handle(new ArchiveKnowledgeCommand(kid));

            mockMvc.perform(get("/api/v1/reviews/today")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items.length()").value(0));
        }

        @Test
        @DisplayName("缺 X-Current-Role → 40302")
        void missing_role_returns_40302() throws Exception {
            mockMvc.perform(get("/api/v1/reviews/today"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }

        @Test
        @DisplayName("MIND 访问今日列表 → 40301（仅 BODY）")
        void mind_role_forbidden() throws Exception {
            mockMvc.perform(get("/api/v1/reviews/today")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }
    }

    @Nested
    @DisplayName("POST /api/v1/reviews/{scheduleId}/complete")
    class CompleteReview {

        @Test
        @DisplayName("未到应复习日 → 40010")
        void not_yet_due_returns_40010() throws Exception {
            UUID kid = seedKnowledge("未到日", List.of("t"), Priority.P2);
            LocalDate due = readNextReviewDate(kid);
            clockOnUtcDate(due.minusDays(1));

            String body = json.writeValueAsString(new CompleteReviewRequestStub("会", null));

            mockMvc.perform(post("/api/v1/reviews/" + kid + "/complete")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40010))
                    .andExpect(jsonPath("$.detail.reason").value("NOT_YET_DUE"));
        }

        @Test
        @DisplayName("未知 scheduleId → 40406")
        void unknown_schedule_returns_40406() throws Exception {
            clockOnUtcDate(LocalDate.of(2026, 5, 1));
            UUID random = UUID.randomUUID();
            String body = json.writeValueAsString(new CompleteReviewRequestStub("会", null));

            mockMvc.perform(post("/api/v1/reviews/" + random + "/complete")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40406));
        }

        @Test
        @DisplayName("应复习日作答「会」→ 200；同日第二次 → 40011")
        void complete_then_duplicate_returns_40011() throws Exception {
            UUID kid = seedKnowledge("作答两次", List.of("r"), Priority.P1);
            LocalDate due = readNextReviewDate(kid);
            clockOnUtcDate(due);

            String body = json.writeValueAsString(new CompleteReviewRequestStub("会", "第一条笔记"));

            mockMvc.perform(post("/api/v1/reviews/" + kid + "/complete")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.priorityChanged").value(false))
                    .andExpect(jsonPath("$.data.nextReviewDate").exists());

            mockMvc.perform(post("/api/v1/reviews/" + kid + "/complete")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40011))
                    .andExpect(jsonPath("$.detail.reason").value("ALREADY_COMPLETED_TODAY"));
        }

        @Test
        @DisplayName("P2 + 「模糊」→ priorityChanged；M2 列表优先级与 review_notes 回写")
        void hazy_on_p2_triggers_auto_priority_and_review_notes() throws Exception {
            UUID kid = seedKnowledge("P2 待升档", List.of("m3"), Priority.P2);
            LocalDate due = readNextReviewDate(kid);
            clockOnUtcDate(due);

            String body = json.writeValueAsString(new CompleteReviewRequestStub("模糊", null));

            mockMvc.perform(post("/api/v1/reviews/" + kid + "/complete")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.priorityChanged").value(true))
                    .andExpect(jsonPath("$.data.oldPriority").value("P2"))
                    .andExpect(jsonPath("$.data.newPriority").value("P1"));

            String prio = jdbc.queryForObject(
                    "SELECT priority FROM knowledge_list_view WHERE knowledge_id = ?",
                    String.class,
                    kid);
            assertThat(prio).isEqualTo("P1");

            String notes = jdbc.queryForObject(
                    "SELECT review_notes::text FROM knowledge_detail_view WHERE knowledge_id = ?",
                    String.class,
                    kid);
            assertThat(notes).contains("模糊");
        }
    }

    @Nested
    @DisplayName("GET /api/v1/reviews/history")
    class History {

        @Test
        @DisplayName("作答后按 knowledgeId 查询 → content 含掌握度中文标签")
        void after_complete_history_lists_mastery() throws Exception {
            UUID kid = seedKnowledge("历史一条", List.of("h"), Priority.P1);
            LocalDate due = readNextReviewDate(kid);
            clockOnUtcDate(due);

            String body = json.writeValueAsString(new CompleteReviewRequestStub("不会", "备注"));

            mockMvc.perform(post("/api/v1/reviews/" + kid + "/complete")
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/v1/reviews/history")
                            .param("knowledgeId", kid.toString())
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].mastery").value("不会"))
                    .andExpect(jsonPath("$.data.content[0].note").value("备注"));
        }

        @Test
        @DisplayName("缺角色 → 40302")
        void missing_role_returns_40302() throws Exception {
            mockMvc.perform(get("/api/v1/reviews/history"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }
    }

    // -------------------------------------------------------------------------

    /** 与 {@code CompleteReviewRequest} 字段一致，供 ObjectMapper 序列化。 */
    private record CompleteReviewRequestStub(String mastery, String note) {
    }

    private UUID seedKnowledge(String content, List<String> tags, Priority priority) {
        return createHandler.handle(
                new CreateKnowledgeCommand(projectId, content, tags, priority)).value();
    }

    private LocalDate readNextReviewDate(UUID knowledgeId) {
        return jdbc.queryForObject(
                "SELECT next_review_date FROM review_schedule_view WHERE knowledge_id = ?",
                LocalDate.class,
                knowledgeId);
    }

    /** 将 Clock 固定到 UTC 日历日的正午（与 Query 使用的 UTC 日期对齐）。 */
    private void clockOnUtcDate(LocalDate day) {
        clockNow(day.atStartOfDay(ZoneOffset.UTC).plusHours(12).toInstant());
    }

    private void clockNow(Instant at) {
        when(clock.instant()).thenReturn(at);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.withZone(org.mockito.ArgumentMatchers.any(ZoneId.class))).thenReturn(clock);
    }
}
