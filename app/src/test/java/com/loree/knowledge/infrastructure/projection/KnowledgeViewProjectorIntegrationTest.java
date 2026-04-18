package com.loree.knowledge.infrastructure.projection;

import com.loree.LoreeApplication;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommand;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeCommand;
import com.loree.knowledge.application.command.CreateKnowledgeCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgeContentCommand;
import com.loree.knowledge.application.command.EditKnowledgeContentCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgePriorityCommand;
import com.loree.knowledge.application.command.EditKnowledgePriorityCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommand;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommandHandler;
import com.loree.knowledge.application.command.RestoreKnowledgeCommand;
import com.loree.knowledge.application.command.RestoreKnowledgeCommandHandler;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.Priority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Knowledge 聚合事件 → 4 张读模型表的端到端投影测试（Phase 3 / M2 块 C1）。
 *
 * <h3>验证链路</h3>
 * CommandHandler → Aggregate → EventStore.appendEvents → ApplicationEventPublisher
 * → {@link KnowledgeViewProjector}（AFTER_COMMIT）→
 * {@code knowledge_list_view} / {@code knowledge_detail_view} /
 * {@code tag_view} / {@code knowledge_network_stats}。
 *
 * <h3>覆盖</h3>
 * <ul>
 *   <li>Deposited 投影全四张表（list/detail 插入 + 每个 tag UPSERT + stats.active_count +1）</li>
 *   <li>ContentUpdated / PriorityChanged 刷列 + updated_at 增长</li>
 *   <li>TagsUpdated：新增 tag +1、移除 tag -1；保持的 tag 不重复 +1</li>
 *   <li>Archived：list/detail.is_archived=true、stats (active -1, archived +1)；
 *       tag_view.usage_count 保持不变（"归档不递减"）</li>
 *   <li>Restored：反向回滚 stats，list/detail.archived_at 清空</li>
 *   <li>tag_view 跨知识点 +1 聚合：两个知识点共用 "递归" 标签 → usage_count = 2</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class KnowledgeViewProjectorIntegrationTest {

    @Autowired private CreateKnowledgeCommandHandler createHandler;
    @Autowired private EditKnowledgeContentCommandHandler editContentHandler;
    @Autowired private EditKnowledgeTagsCommandHandler editTagsHandler;
    @Autowired private EditKnowledgePriorityCommandHandler editPriorityHandler;
    @Autowired private ArchiveKnowledgeCommandHandler archiveHandler;
    @Autowired private RestoreKnowledgeCommandHandler restoreHandler;
    @Autowired private JdbcTemplate jdbc;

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

    // ---------- helpers ----------

    private UUID createKnowledge(String content, List<String> tags, Priority p) {
        KnowledgeId id = createHandler.handle(
                new CreateKnowledgeCommand(projectId, content, tags, p));
        return id.value();
    }

    private Integer getInt(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private String getString(String sql, Object... args) {
        return jdbc.queryForObject(sql, String.class, args);
    }

    private Boolean getBool(String sql, Object... args) {
        return jdbc.queryForObject(sql, Boolean.class, args);
    }

    // ======================================================================= Deposited

    @Test
    @DisplayName("Deposited：list+detail 插入、tag_view 每个 tag UPSERT、stats.active_count +1")
    void should_project_deposited() {
        UUID id = createKnowledge("尾递归", List.of("递归", "函数式"), Priority.P1);

        // list_view
        assertThat(getInt("SELECT COUNT(*) FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isOne();
        assertThat(getString("SELECT project_name FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("CS61A");
        assertThat(getString("SELECT content FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("尾递归");
        assertThat(getString("SELECT priority FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("P1");
        assertThat(getString("SELECT tags::text FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("[\"递归\", \"函数式\"]");
        assertThat(getBool("SELECT is_archived FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isFalse();
        assertThat(getInt("SELECT link_count FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isZero();

        // detail_view
        assertThat(getInt("SELECT COUNT(*) FROM knowledge_detail_view WHERE knowledge_id = ?", id))
                .isOne();
        assertThat(getString("SELECT linked_ids::text FROM knowledge_detail_view WHERE knowledge_id = ?", id))
                .isEqualTo("[]");

        // tag_view
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "递归")).isOne();
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "函数式")).isOne();

        // stats
        assertThat(getInt("SELECT active_count   FROM knowledge_network_stats WHERE id = 1")).isOne();
        assertThat(getInt("SELECT archived_count FROM knowledge_network_stats WHERE id = 1")).isZero();
    }

    @Test
    @DisplayName("两个知识点共享 '递归' tag：tag_view.usage_count 聚合到 2")
    void should_aggregate_tag_count_across_knowledge() {
        createKnowledge("知识点 1", List.of("递归", "A"), Priority.P1);
        createKnowledge("知识点 2", List.of("递归", "B"), Priority.P2);

        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "递归")).isEqualTo(2);
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "A")).isOne();
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "B")).isOne();
        assertThat(getInt("SELECT active_count FROM knowledge_network_stats WHERE id = 1")).isEqualTo(2);
    }

    // ======================================================================= ContentUpdated

    @Test
    @DisplayName("ContentUpdated：刷 list+detail.content + updated_at")
    void should_project_content_updated() {
        UUID id = createKnowledge("旧内容", List.of("t"), Priority.P1);

        editContentHandler.handle(new EditKnowledgeContentCommand(id, "新内容"));

        assertThat(getString("SELECT content FROM knowledge_list_view   WHERE knowledge_id = ?", id))
                .isEqualTo("新内容");
        assertThat(getString("SELECT content FROM knowledge_detail_view WHERE knowledge_id = ?", id))
                .isEqualTo("新内容");
    }

    // ======================================================================= TagsUpdated

    @Test
    @DisplayName("TagsUpdated：added +1 / removed -1 / 保持的 tag 不变")
    void should_project_tags_updated_diff() {
        UUID id = createKnowledge("c", List.of("A", "B"), Priority.P1);

        // Deposited 后：A=1, B=1
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "A")).isOne();
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "B")).isOne();

        // 改为 [B, C]：A 移除、B 保持、C 新增
        editTagsHandler.handle(new EditKnowledgeTagsCommand(id, List.of("B", "C")));

        assertThat(getString("SELECT tags::text FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("[\"B\", \"C\"]");
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "A")).isZero();
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "B")).isOne();
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "C")).isOne();
    }

    // ======================================================================= PriorityChanged

    @Test
    @DisplayName("PriorityChanged：list+detail.priority 同步；不影响 tag_view / stats")
    void should_project_priority_changed() {
        UUID id = createKnowledge("c", List.of("t"), Priority.P1);

        editPriorityHandler.handle(EditKnowledgePriorityCommand.manual(id, Priority.P3));

        assertThat(getString("SELECT priority FROM knowledge_list_view   WHERE knowledge_id = ?", id))
                .isEqualTo("P3");
        assertThat(getString("SELECT priority FROM knowledge_detail_view WHERE knowledge_id = ?", id))
                .isEqualTo("P3");
        assertThat(getInt("SELECT active_count FROM knowledge_network_stats WHERE id = 1")).isOne();
    }

    // ======================================================================= Archived / Restored

    @Test
    @DisplayName("Archived：is_archived=true、archived_at 写入、stats 活跃 -1 / 归档 +1；tag_view 不变")
    void should_project_archived() {
        UUID id = createKnowledge("c", List.of("t"), Priority.P1);

        archiveHandler.handle(new ArchiveKnowledgeCommand(id));

        assertThat(getBool("SELECT is_archived FROM knowledge_list_view   WHERE knowledge_id = ?", id)).isTrue();
        assertThat(getBool("SELECT is_archived FROM knowledge_detail_view WHERE knowledge_id = ?", id)).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT archived_at IS NOT NULL FROM knowledge_list_view WHERE knowledge_id = ?",
                Boolean.class, id)).isTrue();

        assertThat(getInt("SELECT active_count   FROM knowledge_network_stats WHERE id = 1")).isZero();
        assertThat(getInt("SELECT archived_count FROM knowledge_network_stats WHERE id = 1")).isOne();

        // 归档不递减
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "t")).isOne();
    }

    @Test
    @DisplayName("Restored：is_archived=false、archived_at=NULL、stats 反向回滚")
    void should_project_restored() {
        UUID id = createKnowledge("c", List.of("t"), Priority.P1);
        archiveHandler.handle(new ArchiveKnowledgeCommand(id));

        restoreHandler.handle(new RestoreKnowledgeCommand(id));

        assertThat(getBool("SELECT is_archived FROM knowledge_list_view   WHERE knowledge_id = ?", id)).isFalse();
        assertThat(getBool("SELECT is_archived FROM knowledge_detail_view WHERE knowledge_id = ?", id)).isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT archived_at IS NULL FROM knowledge_list_view WHERE knowledge_id = ?",
                Boolean.class, id)).isTrue();

        assertThat(getInt("SELECT active_count   FROM knowledge_network_stats WHERE id = 1")).isOne();
        assertThat(getInt("SELECT archived_count FROM knowledge_network_stats WHERE id = 1")).isZero();
    }

    @Test
    @DisplayName("完整生命周期：Deposited → 编辑 × 3 → Archive → Restore 投影一致")
    void should_project_full_lifecycle() {
        UUID id = createKnowledge("v1", List.of("A", "B"), Priority.P1);
        editContentHandler.handle(new EditKnowledgeContentCommand(id, "v2"));
        editTagsHandler.handle(new EditKnowledgeTagsCommand(id, List.of("B", "C")));
        editPriorityHandler.handle(EditKnowledgePriorityCommand.manual(id, Priority.P2));
        archiveHandler.handle(new ArchiveKnowledgeCommand(id));
        restoreHandler.handle(new RestoreKnowledgeCommand(id));

        assertThat(getString("SELECT content FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("v2");
        assertThat(getString("SELECT tags::text FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("[\"B\", \"C\"]");
        assertThat(getString("SELECT priority FROM knowledge_list_view WHERE knowledge_id = ?", id))
                .isEqualTo("P2");
        assertThat(getBool("SELECT is_archived FROM knowledge_list_view WHERE knowledge_id = ?", id)).isFalse();

        // A 移除 -> 0，B 保持 -> 1，C 新增 -> 1
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "A")).isZero();
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "B")).isOne();
        assertThat(getInt("SELECT usage_count FROM tag_view WHERE tag_name = ?", "C")).isOne();

        // active_count 先 -1 再 +1 = 1；archived_count 先 +1 再 -1 = 0
        assertThat(getInt("SELECT active_count   FROM knowledge_network_stats WHERE id = 1")).isOne();
        assertThat(getInt("SELECT archived_count FROM knowledge_network_stats WHERE id = 1")).isZero();
    }
}
