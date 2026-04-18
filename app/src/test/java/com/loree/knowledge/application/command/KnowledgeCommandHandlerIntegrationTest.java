package com.loree.knowledge.application.command;

import com.loree.LoreeApplication;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.knowledge.domain.knowledge.KnowledgeStateException;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.knowledge.domain.knowledge.PriorityChangeSource;
import com.loree.knowledge.domain.knowledge.UnknownProjectException;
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
 * Knowledge 聚合 6 个应用层命令 Handler 的端到端集成测试（Phase 3 / M2 块 B1）。
 *
 * <h3>验证链路</h3>
 * Command → Handler → Knowledge.reconstitute/deposit → EventStore appendEvents
 * → event_store 表行持久化。
 *
 * <p>B1 阶段尚未引入 KnowledgeViewProjector（放在块 E），因此断言只基于
 * {@code event_store} 的事件计数与 {@code event_type} 列；投影表存在但会保持空。
 *
 * <h3>关键断言点</h3>
 * <ul>
 *   <li>CreateKnowledge：新建产生 1 条 {@code KnowledgeDeposited}，taskId 为 null</li>
 *   <li>CreateKnowledge 项目不存在：{@link UnknownProjectException} + 不产生事件</li>
 *   <li>Edit*：事件递增 + {@code event_type} 正确</li>
 *   <li>Edit* 同值 no-op：不产生新事件</li>
 *   <li>Knowledge 不存在：{@link KnowledgeNotFoundException}</li>
 *   <li>Archive/Restore 状态机：归档态拒绝编辑，ACTIVE 态拒绝 restore</li>
 *   <li>TagSet 1-3 硬约束：VO 构造时拒绝，Handler 透传 {@link IllegalArgumentException}</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class KnowledgeCommandHandlerIntegrationTest {

    @Autowired
    private CreateKnowledgeCommandHandler createHandler;

    @Autowired
    private EditKnowledgeContentCommandHandler editContentHandler;

    @Autowired
    private EditKnowledgeTagsCommandHandler editTagsHandler;

    @Autowired
    private EditKnowledgePriorityCommandHandler editPriorityHandler;

    @Autowired
    private ArchiveKnowledgeCommandHandler archiveHandler;

    @Autowired
    private RestoreKnowledgeCommandHandler restoreHandler;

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
        // knowledge_network_stats 单行表，重置为初值避免 chk_singleton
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

    private UUID seedActiveKnowledge() {
        return createHandler.handle(new CreateKnowledgeCommand(
                seededProjectId,
                "尾递归可把线性栈变成常量空间",
                List.of("递归", "函数式"),
                Priority.P1
        )).value();
    }

    private int countEvents(UUID knowledgeId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_type = 'Knowledge' AND aggregate_id = ?",
                Integer.class, knowledgeId);
        return n == null ? 0 : n;
    }

    private List<String> eventTypes(UUID knowledgeId) {
        return jdbc.queryForList(
                "SELECT event_type FROM event_store WHERE aggregate_type = 'Knowledge' AND aggregate_id = ? ORDER BY version",
                String.class, knowledgeId);
    }

    // ======================================================================= Create

    @Nested
    @DisplayName("CreateKnowledgeCommandHandler")
    class Create {

        @Test
        @DisplayName("成功：返回新 KnowledgeId + event_store 1 条 KnowledgeDeposited")
        void should_create_independent_knowledge() {
            KnowledgeId id = createHandler.handle(new CreateKnowledgeCommand(
                    seededProjectId,
                    "一点知识",
                    List.of("T1", "T2"),
                    Priority.P2
            ));

            assertThat(id).isNotNull();
            assertThat(countEvents(id.value())).isOne();
            assertThat(eventTypes(id.value())).containsExactly("KnowledgeDeposited");
        }

        @Test
        @DisplayName("项目不存在：抛 UnknownProjectException，不写事件")
        void should_reject_unknown_project() {
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> createHandler.handle(new CreateKnowledgeCommand(
                    ghost, "c", List.of("t"), Priority.P1)))
                    .isInstanceOf(UnknownProjectException.class)
                    .extracting("projectId").isEqualTo(ghost);

            Integer total = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM event_store WHERE aggregate_type = 'Knowledge'",
                    Integer.class);
            assertThat(total).isZero();
        }

        @Test
        @DisplayName("tagNames 空 / 超过 3：TagSet VO 拒绝 → IllegalArgumentException")
        void should_reject_invalid_tag_count() {
            assertThatThrownBy(() -> createHandler.handle(new CreateKnowledgeCommand(
                    seededProjectId, "c", List.of(), Priority.P1)))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThatThrownBy(() -> createHandler.handle(new CreateKnowledgeCommand(
                    seededProjectId, "c", List.of("a", "b", "c", "d"), Priority.P1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("content 空白：KnowledgeContent VO 拒绝")
        void should_reject_blank_content() {
            assertThatThrownBy(() -> createHandler.handle(new CreateKnowledgeCommand(
                    seededProjectId, "   ", List.of("t"), Priority.P1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    // ======================================================================= EditContent

    @Nested
    @DisplayName("EditKnowledgeContentCommandHandler")
    class EditContent {

        @Test
        @DisplayName("成功：event_store +1 条 KnowledgeContentUpdated")
        void should_edit_content() {
            UUID id = seedActiveKnowledge();

            editContentHandler.handle(new EditKnowledgeContentCommand(id, "新内容"));

            assertThat(eventTypes(id))
                    .containsExactly("KnowledgeDeposited", "KnowledgeContentUpdated");
        }

        @Test
        @DisplayName("同内容：Handler 透传聚合 no-op，不产生新事件")
        void should_noop_on_same_content() {
            UUID id = seedActiveKnowledge();

            editContentHandler.handle(new EditKnowledgeContentCommand(id,
                    "尾递归可把线性栈变成常量空间"));

            assertThat(countEvents(id)).isOne();
        }

        @Test
        @DisplayName("知识点不存在：KnowledgeNotFoundException")
        void should_throw_when_missing() {
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> editContentHandler.handle(
                    new EditKnowledgeContentCommand(ghost, "x")))
                    .isInstanceOf(KnowledgeNotFoundException.class)
                    .extracting("knowledgeId").isEqualTo(ghost);
        }

        @Test
        @DisplayName("归档态：KnowledgeStateException（attemptedAction = changeContent）")
        void should_reject_when_archived() {
            UUID id = seedActiveKnowledge();
            archiveHandler.handle(new ArchiveKnowledgeCommand(id));

            assertThatThrownBy(() -> editContentHandler.handle(
                    new EditKnowledgeContentCommand(id, "新")))
                    .isInstanceOf(KnowledgeStateException.class)
                    .satisfies(e -> {
                        KnowledgeStateException kse = (KnowledgeStateException) e;
                        assertThat(kse.currentlyArchived()).isTrue();
                        assertThat(kse.attemptedAction()).isEqualTo("changeContent");
                    });
        }
    }

    // ======================================================================= EditTags

    @Nested
    @DisplayName("EditKnowledgeTagsCommandHandler")
    class EditTags {

        @Test
        @DisplayName("成功：KnowledgeTagsUpdated 落库")
        void should_edit_tags() {
            UUID id = seedActiveKnowledge();

            editTagsHandler.handle(new EditKnowledgeTagsCommand(id,
                    List.of("新标签A", "新标签B", "新标签C")));

            assertThat(eventTypes(id))
                    .containsExactly("KnowledgeDeposited", "KnowledgeTagsUpdated");
        }

        @Test
        @DisplayName("超过 3 个：TagSet VO 拒绝")
        void should_reject_too_many_tags() {
            UUID id = seedActiveKnowledge();

            assertThatThrownBy(() -> editTagsHandler.handle(new EditKnowledgeTagsCommand(
                    id, List.of("a", "b", "c", "d"))))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("相同标签集：no-op")
        void should_noop_on_same_tagset() {
            UUID id = seedActiveKnowledge();

            editTagsHandler.handle(new EditKnowledgeTagsCommand(id,
                    List.of("递归", "函数式")));

            assertThat(countEvents(id)).isOne();
        }
    }

    // ======================================================================= EditPriority

    @Nested
    @DisplayName("EditKnowledgePriorityCommandHandler")
    class EditPriority {

        @Test
        @DisplayName("MANUAL 调整：产生 KnowledgePriorityChanged")
        void should_edit_priority_manual() {
            UUID id = seedActiveKnowledge();

            editPriorityHandler.handle(
                    EditKnowledgePriorityCommand.manual(id, Priority.P3));

            assertThat(eventTypes(id))
                    .containsExactly("KnowledgeDeposited", "KnowledgePriorityChanged");
        }

        @Test
        @DisplayName("AUTO 来源：同样产生事件（M3 回写链路）")
        void should_edit_priority_auto() {
            UUID id = seedActiveKnowledge();

            editPriorityHandler.handle(new EditKnowledgePriorityCommand(
                    id, Priority.P2, PriorityChangeSource.AUTO));

            assertThat(eventTypes(id)).hasSize(2);
        }

        @Test
        @DisplayName("同值优先级：no-op")
        void should_noop_on_same_priority() {
            UUID id = seedActiveKnowledge();

            editPriorityHandler.handle(EditKnowledgePriorityCommand.manual(id, Priority.P1));

            assertThat(countEvents(id)).isOne();
        }
    }

    // ======================================================================= Archive / Restore

    @Nested
    @DisplayName("Archive / Restore 状态机")
    class ArchiveRestore {

        @Test
        @DisplayName("ACTIVE → ARCHIVED：KnowledgeArchived 落库")
        void should_archive_active() {
            UUID id = seedActiveKnowledge();

            archiveHandler.handle(new ArchiveKnowledgeCommand(id));

            assertThat(eventTypes(id))
                    .containsExactly("KnowledgeDeposited", "KnowledgeArchived");
        }

        @Test
        @DisplayName("归档态再 archive：KnowledgeStateException")
        void should_reject_double_archive() {
            UUID id = seedActiveKnowledge();
            archiveHandler.handle(new ArchiveKnowledgeCommand(id));

            assertThatThrownBy(() -> archiveHandler.handle(new ArchiveKnowledgeCommand(id)))
                    .isInstanceOf(KnowledgeStateException.class)
                    .satisfies(e -> assertThat(((KnowledgeStateException) e).attemptedAction())
                            .isEqualTo("archive"));
        }

        @Test
        @DisplayName("ARCHIVED → ACTIVE：KnowledgeRestored 落库")
        void should_restore_archived() {
            UUID id = seedActiveKnowledge();
            archiveHandler.handle(new ArchiveKnowledgeCommand(id));

            restoreHandler.handle(new RestoreKnowledgeCommand(id));

            assertThat(eventTypes(id))
                    .containsExactly("KnowledgeDeposited", "KnowledgeArchived", "KnowledgeRestored");
        }

        @Test
        @DisplayName("ACTIVE 态 restore：KnowledgeStateException（currentlyArchived=false）")
        void should_reject_restore_when_active() {
            UUID id = seedActiveKnowledge();

            assertThatThrownBy(() -> restoreHandler.handle(new RestoreKnowledgeCommand(id)))
                    .isInstanceOf(KnowledgeStateException.class)
                    .satisfies(e -> {
                        KnowledgeStateException kse = (KnowledgeStateException) e;
                        assertThat(kse.currentlyArchived()).isFalse();
                        assertThat(kse.attemptedAction()).isEqualTo("restore");
                    });
        }

        @Test
        @DisplayName("Restore 后可恢复编辑")
        void should_resume_edit_after_restore() {
            UUID id = seedActiveKnowledge();
            archiveHandler.handle(new ArchiveKnowledgeCommand(id));
            restoreHandler.handle(new RestoreKnowledgeCommand(id));

            editContentHandler.handle(new EditKnowledgeContentCommand(id, "恢复后改"));

            assertThat(eventTypes(id)).containsExactly(
                    "KnowledgeDeposited",
                    "KnowledgeArchived",
                    "KnowledgeRestored",
                    "KnowledgeContentUpdated");
        }
    }
}
