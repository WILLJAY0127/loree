package com.loree.knowledge.application.command;

import com.loree.LoreeApplication;
import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.knowledge.domain.link.KnowledgeLinkAlreadyRemovedException;
import com.loree.knowledge.domain.link.KnowledgeLinkId;
import com.loree.knowledge.domain.link.KnowledgeLinkNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * KnowledgeLink 聚合两个应用层命令 Handler 的端到端集成测试（Phase 3 / M2 块 B2）。
 *
 * <h3>验证链路</h3>
 * Command → Handler → KnowledgeExistenceChecker（查 event_store）→
 * KnowledgeLink.create / reconstitute + remove → EventStore appendEvents
 * → event_store 表行持久化。
 *
 * <p>B2 阶段尚未引入 KnowledgeLinkViewProjector（放在块 C），因此断言只基于
 * {@code event_store} 的事件计数 / {@code event_type} 与聚合行为。
 *
 * <h3>关键断言点</h3>
 * <ul>
 *   <li>CreateKnowledgeLink：两端 Knowledge 存在 → 1 条 {@code KnowledgeLinkCreated}</li>
 *   <li>两端任一不存在 → {@link KnowledgeNotFoundException}，不写事件</li>
 *   <li>自环 {@code from == to} → {@link IllegalArgumentException}</li>
 *   <li>规范化：传入 (B, A) 应与 (A, B) 落得相同的 fromId / toId</li>
 *   <li>RemoveKnowledgeLink：正常 → +1 条 {@code KnowledgeLinkRemoved}</li>
 *   <li>Link 不存在 → {@link KnowledgeLinkNotFoundException}</li>
 *   <li>REMOVED 终态再 remove → {@link KnowledgeLinkAlreadyRemovedException}</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class KnowledgeLinkCommandHandlerIntegrationTest {

    @Autowired
    private CreateKnowledgeCommandHandler createKnowledgeHandler;

    @Autowired
    private CreateKnowledgeLinkCommandHandler createLinkHandler;

    @Autowired
    private RemoveKnowledgeLinkCommandHandler removeLinkHandler;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID seededProjectId;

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

        seededProjectId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO project_view
                    (project_id, name, goal, period, task_count, done_count, created_at, updated_at)
                VALUES (?, 'CS61A', '掌握递归', '12 周', 0, 0, now(), now())
                """,
                seededProjectId);
    }

    // ---------- helpers ----------

    private UUID seedKnowledge(String content) {
        return createKnowledgeHandler.handle(new CreateKnowledgeCommand(
                seededProjectId,
                content,
                List.of("T1", "T2"),
                Priority.P2
        )).value();
    }

    private int countLinkEvents(UUID linkId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_type = 'KnowledgeLink' AND aggregate_id = ?",
                Integer.class, linkId);
        return n == null ? 0 : n;
    }

    private List<String> linkEventTypes(UUID linkId) {
        return jdbc.queryForList(
                "SELECT event_type FROM event_store WHERE aggregate_type = 'KnowledgeLink' AND aggregate_id = ? ORDER BY version",
                String.class, linkId);
    }

    private int totalLinkEvents() {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_type = 'KnowledgeLink'",
                Integer.class);
        return n == null ? 0 : n;
    }

    /** 直接读 payload 里的 fromId / toId，用于验证规范化。 */
    private record Endpoints(UUID fromId, UUID toId) {}

    private Endpoints loadCreatedEndpoints(UUID linkId) {
        return jdbc.queryForObject(
                """
                SELECT (payload->'fromId'->>'value')::uuid AS f,
                       (payload->'toId'->>'value')::uuid   AS t
                  FROM event_store
                 WHERE aggregate_type = 'KnowledgeLink'
                   AND aggregate_id = ?
                   AND event_type = 'KnowledgeLinkCreated'
                """,
                (rs, i) -> new Endpoints(
                        rs.getObject("f", UUID.class),
                        rs.getObject("t", UUID.class)
                ),
                linkId
        );
    }

    // ======================================================================= Create

    @Nested
    @DisplayName("CreateKnowledgeLinkCommandHandler")
    class Create {

        @Test
        @DisplayName("成功：两端存在 → 返回 LinkId + 1 条 KnowledgeLinkCreated")
        void should_create_link() {
            UUID a = seedKnowledge("A 的知识");
            UUID b = seedKnowledge("B 的知识");

            KnowledgeLinkId id = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            assertThat(id).isNotNull();
            assertThat(countLinkEvents(id.value())).isOne();
            assertThat(linkEventTypes(id.value())).containsExactly("KnowledgeLinkCreated");
        }

        @Test
        @DisplayName("规范化：传入 (B, A) 与 (A, B) 落得相同 fromId/toId（UUID 自然序小者在前）")
        void should_normalize_endpoint_order() {
            UUID a = seedKnowledge("A");
            UUID b = seedKnowledge("B");

            UUID smaller = a.compareTo(b) < 0 ? a : b;
            UUID bigger = a.compareTo(b) < 0 ? b : a;

            KnowledgeLinkId id1 = createLinkHandler.handle(new CreateKnowledgeLinkCommand(smaller, bigger));
            KnowledgeLinkId id2 = createLinkHandler.handle(new CreateKnowledgeLinkCommand(bigger, smaller));

            Endpoints e1 = loadCreatedEndpoints(id1.value());
            Endpoints e2 = loadCreatedEndpoints(id2.value());

            assertThat(e1.fromId()).isEqualTo(smaller);
            assertThat(e1.toId()).isEqualTo(bigger);
            assertThat(e2.fromId()).isEqualTo(smaller);
            assertThat(e2.toId()).isEqualTo(bigger);
        }

        @Test
        @DisplayName("fromId 不存在：抛 KnowledgeNotFoundException，不写任何 Link 事件")
        void should_reject_missing_from() {
            UUID b = seedKnowledge("B");
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> createLinkHandler.handle(
                    new CreateKnowledgeLinkCommand(ghost, b)))
                    .isInstanceOf(KnowledgeNotFoundException.class)
                    .extracting("knowledgeId").isEqualTo(ghost);

            assertThat(totalLinkEvents()).isZero();
        }

        @Test
        @DisplayName("toId 不存在：抛 KnowledgeNotFoundException（ghost 为 toId）")
        void should_reject_missing_to() {
            UUID a = seedKnowledge("A");
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> createLinkHandler.handle(
                    new CreateKnowledgeLinkCommand(a, ghost)))
                    .isInstanceOf(KnowledgeNotFoundException.class)
                    .extracting("knowledgeId").isEqualTo(ghost);

            assertThat(totalLinkEvents()).isZero();
        }

        @Test
        @DisplayName("自环 from == to：聚合拒绝 → IllegalArgumentException，不写事件")
        void should_reject_self_loop() {
            UUID a = seedKnowledge("A");

            assertThatThrownBy(() -> createLinkHandler.handle(
                    new CreateKnowledgeLinkCommand(a, a)))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThat(totalLinkEvents()).isZero();
        }

        @Test
        @DisplayName("null 端点：命令构造时即拒绝")
        void should_reject_null_endpoints() {
            UUID a = seedKnowledge("A");

            assertThatThrownBy(() -> new CreateKnowledgeLinkCommand(null, a))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new CreateKnowledgeLinkCommand(a, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    // ======================================================================= Remove

    @Nested
    @DisplayName("RemoveKnowledgeLinkCommandHandler")
    class Remove {

        @Test
        @DisplayName("成功：+1 条 KnowledgeLinkRemoved")
        void should_remove_link() {
            UUID a = seedKnowledge("A");
            UUID b = seedKnowledge("B");
            KnowledgeLinkId linkId = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

            removeLinkHandler.handle(new RemoveKnowledgeLinkCommand(linkId.value()));

            assertThat(linkEventTypes(linkId.value()))
                    .containsExactly("KnowledgeLinkCreated", "KnowledgeLinkRemoved");
        }

        @Test
        @DisplayName("Link 不存在：抛 KnowledgeLinkNotFoundException")
        void should_reject_missing_link() {
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> removeLinkHandler.handle(new RemoveKnowledgeLinkCommand(ghost)))
                    .isInstanceOf(KnowledgeLinkNotFoundException.class)
                    .extracting("linkId").isEqualTo(ghost);
        }

        @Test
        @DisplayName("已 REMOVED 再 remove：KnowledgeLinkAlreadyRemovedException")
        void should_reject_double_remove() {
            UUID a = seedKnowledge("A");
            UUID b = seedKnowledge("B");
            KnowledgeLinkId linkId = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));
            removeLinkHandler.handle(new RemoveKnowledgeLinkCommand(linkId.value()));

            assertThatThrownBy(() -> removeLinkHandler.handle(new RemoveKnowledgeLinkCommand(linkId.value())))
                    .isInstanceOf(KnowledgeLinkAlreadyRemovedException.class);

            assertThat(countLinkEvents(linkId.value())).isEqualTo(2);
        }

        @Test
        @DisplayName("null linkId：命令构造时拒绝")
        void should_reject_null_link_id() {
            assertThatThrownBy(() -> new RemoveKnowledgeLinkCommand(null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
