package com.loree.knowledge.infrastructure.web;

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
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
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
 * {@link InspectionController} 端到端集成测试 —— Phase 3 / M2 块 E。
 *
 * <h3>覆盖目标</h3>
 * <ul>
 *   <li>6 个端点 happy path：current / step1~4 / complete</li>
 *   <li>POST /complete 幂等：同一周重复调用 → event_store 只 append 一次</li>
 *   <li>跨周边界：Clock 推进到下周 → isCompleted 回到 false，step1/step2/step4 按新 weekStart 重算</li>
 *   <li>step1 过滤：is_archived=true 的行不应返回；created_at &lt; weekStart 的行不应返回</li>
 *   <li>step2 过滤：已关联 (A,B) 的对不应返回；共同标签命中才入列</li>
 *   <li>step3 reason：NO_LINKS（有 tags，link_count=0）优先；空 tags 应标 NO_TAGS（理论不应出现）</li>
 *   <li>step4 汇总：active_count / archived_count 来自 C1 投影；week_new_count / week_new_link_count
 *       按当前周 Query 时计算</li>
 *   <li>InspectionStatsProjector：POST /complete 成功后 last_inspection_at 刷新到 stats 表</li>
 *   <li>角色：MIND 独占；缺 X-Current-Role → 40302；BODY → 40301</li>
 * </ul>
 *
 * <h3>时间控制策略</h3>
 * 通过 {@code @MockBean Clock} 冻结"当前时刻"到固定 {@code FIXED_NOW}；
 * 所有 Query/Command Handler 通过 {@link Clock#instant()} 拿到这个冻结时间。
 * 测试内通过 {@code clockNow(...)} 切换 Clock 模拟跨周场景，通过 JDBC 直接改
 * {@code created_at} 模拟"旧数据"。
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InspectionControllerIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    /** 固定在 2026-04-18T10:00:00Z（周六）；ISO 周一 = 2026-04-13。 */
    private static final Instant FIXED_NOW = Instant.parse("2026-04-18T10:00:00Z");
    private static final Instant THIS_WEEK_START = Instant.parse("2026-04-13T00:00:00Z");
    private static final Instant THIS_WEEK_WED = Instant.parse("2026-04-15T09:00:00Z");
    private static final Instant LAST_WEEK = Instant.parse("2026-04-08T09:00:00Z");

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;

    @Autowired CreateKnowledgeCommandHandler createHandler;
    @Autowired ArchiveKnowledgeCommandHandler archiveHandler;
    @Autowired CreateKnowledgeLinkCommandHandler createLinkHandler;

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

        clockNow(FIXED_NOW);
    }

    // ============================================================
    // GET /api/v1/inspections/current
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/inspections/current")
    class CurrentStatus {

        @Test
        @DisplayName("从未完成过 → weekOf=2026-04-13, isCompleted=false, lastInspectionAt=null")
        void never_completed_returns_weekof_uncompleted() throws Exception {
            mockMvc.perform(get("/api/v1/inspections/current")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.weekOf").value("2026-04-13"))
                    .andExpect(jsonPath("$.data.isCompleted").value(false))
                    .andExpect(jsonPath("$.data.lastInspectionAt").doesNotExist());
        }

        @Test
        @DisplayName("POST /complete 后 → isCompleted=true + lastInspectionAt 非空")
        void after_complete_returns_completed() throws Exception {
            mockMvc.perform(post("/api/v1/inspections/complete")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/api/v1/inspections/current")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.weekOf").value("2026-04-13"))
                    .andExpect(jsonPath("$.data.isCompleted").value(true))
                    .andExpect(jsonPath("$.data.lastInspectionAt").isNotEmpty());
        }

        @Test
        @DisplayName("跨周：Clock 推进到下周 → isCompleted 回到 false（但 lastInspectionAt 保留）")
        void cross_week_boundary_resets_is_completed() throws Exception {
            mockMvc.perform(post("/api/v1/inspections/complete")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk());

            // 推进到下周（2026-04-20 周一起）
            clockNow(Instant.parse("2026-04-22T10:00:00Z"));

            mockMvc.perform(get("/api/v1/inspections/current")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.weekOf").value("2026-04-20"))
                    .andExpect(jsonPath("$.data.isCompleted").value(false))
                    .andExpect(jsonPath("$.data.lastInspectionAt").isNotEmpty());
        }
    }

    // ============================================================
    // POST /api/v1/inspections/complete
    // ============================================================

    @Nested
    @DisplayName("POST /api/v1/inspections/complete")
    class CompleteInspection {

        @Test
        @DisplayName("首次调用 → 200 + event_store append 一条 InspectionCompleted")
        void first_call_appends_event() throws Exception {
            mockMvc.perform(post("/api/v1/inspections/complete")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));

            Integer events = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM event_store
                     WHERE aggregate_type = 'InspectionSession'
                    """, Integer.class);
            assertThat(events).isEqualTo(1);

            Timestamp last = jdbc.queryForObject(
                    "SELECT last_inspection_at FROM knowledge_network_stats WHERE id = 1",
                    Timestamp.class);
            assertThat(last).isNotNull();
        }

        @Test
        @DisplayName("同一周重复调用 → 幂等：event_store 仍只有 1 条")
        void idempotent_same_week() throws Exception {
            for (int i = 0; i < 3; i++) {
                mockMvc.perform(post("/api/v1/inspections/complete")
                                .header(HEADER_ROLE, "MIND"))
                        .andExpect(status().isOk());
            }

            Integer events = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM event_store
                     WHERE aggregate_type = 'InspectionSession'
                    """, Integer.class);
            assertThat(events).isEqualTo(1);
        }

        @Test
        @DisplayName("不同周各调用一次 → event_store 记录 2 条")
        void new_week_appends_new_event() throws Exception {
            mockMvc.perform(post("/api/v1/inspections/complete")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk());

            clockNow(Instant.parse("2026-04-22T10:00:00Z"));

            mockMvc.perform(post("/api/v1/inspections/complete")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk());

            Integer events = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM event_store
                     WHERE aggregate_type = 'InspectionSession'
                    """, Integer.class);
            assertThat(events).isEqualTo(2);
        }
    }

    // ============================================================
    // GET /api/v1/inspections/step1
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/inspections/step1")
    class Step1NewThisWeek {

        @Test
        @DisplayName("仅返回本周新增活跃知识点；归档 / 上周行不返回")
        void returns_active_new_this_week_only() throws Exception {
            UUID kThisWeek = seedKnowledge("本周尾递归", List.of("递归"), Priority.P1);
            UUID kLastWeek = seedKnowledge("上周内容", List.of("递归"), Priority.P2);
            UUID kArchived = seedKnowledge("已归档内容", List.of("递归"), Priority.P3);

            setKnowledgeCreatedAt(kThisWeek, THIS_WEEK_WED);
            setKnowledgeCreatedAt(kLastWeek, LAST_WEEK);
            archiveKnowledgeRow(kArchived, THIS_WEEK_WED);

            mockMvc.perform(get("/api/v1/inspections/step1")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].knowledgeId").value(kThisWeek.toString()))
                    .andExpect(jsonPath("$.data[0].content").value("本周尾递归"))
                    .andExpect(jsonPath("$.data[0].tags[0]").value("递归"))
                    .andExpect(jsonPath("$.data[0].priority").value("P1"));
        }

        @Test
        @DisplayName("空结果 → 空数组")
        void empty_returns_empty_array() throws Exception {
            mockMvc.perform(get("/api/v1/inspections/step1")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }
    }

    // ============================================================
    // GET /api/v1/inspections/step2
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/inspections/step2")
    class Step2Pairs {

        @Test
        @DisplayName("本周新增 + 共同标签 + 未关联 → 推荐对；已关联 / 无共同标签 → 排除")
        void common_tag_unlinked_pairs() throws Exception {
            // 本周新增
            UUID a = seedKnowledge("尾递归优化", List.of("递归"), Priority.P2);
            // 已存在（上周），与 a 有共同标签
            UUID b = seedKnowledge("递归基础", List.of("递归"), Priority.P2);
            // 已存在，无共同标签
            UUID c = seedKnowledge("民法总则", List.of("法律"), Priority.P3);
            // 本周新增且与 b 有共同标签，但已关联 —— 应排除
            UUID d = seedKnowledge("函数式递归", List.of("递归"), Priority.P2);

            setKnowledgeCreatedAt(a, THIS_WEEK_WED);
            setKnowledgeCreatedAt(b, LAST_WEEK);
            setKnowledgeCreatedAt(c, LAST_WEEK);
            setKnowledgeCreatedAt(d, THIS_WEEK_WED);

            // d ↔ b 已关联（本周新建）
            createLinkHandler.handle(new CreateKnowledgeLinkCommand(d, b));

            mockMvc.perform(get("/api/v1/inspections/step2")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    // 期望：(a,b), (a,d) —— 都是本周新增与其他活跃的共同标签；d 与 b 已关联被滤
                    // 同时 a < d 和 a < b 可能取决于 UUID 生成顺序，换为计数 + 内容断言
                    .andExpect(jsonPath("$.data.length()").value(2))
                    .andExpect(jsonPath("$.data[*].commonTags[0]",
                            org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("递归"))))
                    .andExpect(jsonPath("$.data[*].alreadyLinked",
                            org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(false))));
        }

        @Test
        @DisplayName("本周无新增 → 空数组")
        void no_new_this_week_returns_empty() throws Exception {
            UUID old = seedKnowledge("旧知识点", List.of("递归"), Priority.P2);
            setKnowledgeCreatedAt(old, LAST_WEEK);

            mockMvc.perform(get("/api/v1/inspections/step2")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }
    }

    // ============================================================
    // GET /api/v1/inspections/step3
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/inspections/step3")
    class Step3Orphans {

        @Test
        @DisplayName("活跃且 link_count=0 的知识点 → 孤岛；已关联 / 归档 不返回")
        void orphans_only_actives_with_zero_links() throws Exception {
            UUID orphan = seedKnowledge("孤岛点", List.of("民法"), Priority.P3);
            UUID linkedA = seedKnowledge("关联 A", List.of("合同"), Priority.P2);
            UUID linkedB = seedKnowledge("关联 B", List.of("合同"), Priority.P2);
            UUID archivedOrphan = seedKnowledge("已归档孤岛", List.of("宪法"), Priority.P3);

            setKnowledgeCreatedAt(orphan, LAST_WEEK);
            setKnowledgeCreatedAt(linkedA, LAST_WEEK);
            setKnowledgeCreatedAt(linkedB, LAST_WEEK);
            archiveKnowledgeRow(archivedOrphan, LAST_WEEK);

            createLinkHandler.handle(new CreateKnowledgeLinkCommand(linkedA, linkedB));

            mockMvc.perform(get("/api/v1/inspections/step3")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].knowledgeId").value(orphan.toString()))
                    .andExpect(jsonPath("$.data[0].linkCount").value(0))
                    .andExpect(jsonPath("$.data[0].reason").value("NO_LINKS"));
        }
    }

    // ============================================================
    // GET /api/v1/inspections/step4
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/inspections/step4")
    class Step4Summary {

        @Test
        @DisplayName("active/archived/link/orphan 来自投影；week_new_count 按当前周 Query 时计算")
        void summary_from_projection_and_query_time_week_new() throws Exception {
            UUID kActiveNew1 = seedKnowledge("本周新 1", List.of("a"), Priority.P2);
            UUID kActiveNew2 = seedKnowledge("本周新 2", List.of("a"), Priority.P2);
            UUID kActiveOld = seedKnowledge("上周旧", List.of("b"), Priority.P2);
            UUID kArchived = seedKnowledge("归档", List.of("c"), Priority.P2);

            setKnowledgeCreatedAt(kActiveNew1, THIS_WEEK_WED);
            setKnowledgeCreatedAt(kActiveNew2, THIS_WEEK_WED);
            setKnowledgeCreatedAt(kActiveOld, LAST_WEEK);
            archiveKnowledgeRow(kArchived, LAST_WEEK);

            // 建立一条关联（本周内）
            createLinkHandler.handle(new CreateKnowledgeLinkCommand(kActiveNew1, kActiveNew2));
            jdbc.update("UPDATE knowledge_link_view SET created_at = ?",
                    Timestamp.from(THIS_WEEK_WED));

            mockMvc.perform(get("/api/v1/inspections/step4")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.activeCount").value(3))
                    .andExpect(jsonPath("$.data.archivedCount").value(1))
                    .andExpect(jsonPath("$.data.linkCount").value(1))
                    // kActiveOld 是孤岛（无关联），kActiveNew1/2 互相关联 → orphan=1
                    .andExpect(jsonPath("$.data.orphanCount").value(1))
                    .andExpect(jsonPath("$.data.weekNewCount").value(2))
                    .andExpect(jsonPath("$.data.weekNewLinkCount").value(1));
        }
    }

    // ============================================================
    // 角色
    // ============================================================

    @Nested
    @DisplayName("角色限制")
    class RoleGuards {

        @Test
        @DisplayName("缺 X-Current-Role → 40302")
        void missing_role_returns_40302() throws Exception {
            mockMvc.perform(get("/api/v1/inspections/current"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }

        @Test
        @DisplayName("BODY 访问 → 40301")
        void body_role_forbidden() throws Exception {
            mockMvc.perform(get("/api/v1/inspections/current")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));

            mockMvc.perform(post("/api/v1/inspections/complete")
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40301));
        }
    }

    // ============================================================================= helpers

    private UUID seedKnowledge(String content, List<String> tags, Priority priority) {
        return createHandler.handle(
                new CreateKnowledgeCommand(projectId, content, tags, priority)).value();
    }

    /**
     * 覆盖 knowledge_list_view / knowledge_detail_view 两张表的 {@code created_at}，
     * 模拟"在 {@code at} 时刻创建"的知识点。
     */
    private void setKnowledgeCreatedAt(UUID knowledgeId, Instant at) {
        Timestamp ts = Timestamp.from(at);
        jdbc.update("UPDATE knowledge_list_view   SET created_at = ? WHERE knowledge_id = ?",
                ts, knowledgeId);
        jdbc.update("UPDATE knowledge_detail_view SET created_at = ? WHERE knowledge_id = ?",
                ts, knowledgeId);
    }

    /**
     * 通过命令归档（走完整投影链路，保证 stats.active/archived/orphan 联动正确）。
     * 归档后统一把 created_at 压成 {@code createdAt}，方便按周筛选。
     */
    private void archiveKnowledgeRow(UUID knowledgeId, Instant createdAt) {
        archiveHandler.handle(new ArchiveKnowledgeCommand(knowledgeId));
        Timestamp ts = Timestamp.from(createdAt);
        jdbc.update("UPDATE knowledge_list_view   SET created_at = ? WHERE knowledge_id = ?",
                ts, knowledgeId);
        jdbc.update("UPDATE knowledge_detail_view SET created_at = ? WHERE knowledge_id = ?",
                ts, knowledgeId);
    }

    private void clockNow(Instant at) {
        when(clock.instant()).thenReturn(at);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.withZone(org.mockito.ArgumentMatchers.any(ZoneId.class))).thenReturn(clock);
    }
}
