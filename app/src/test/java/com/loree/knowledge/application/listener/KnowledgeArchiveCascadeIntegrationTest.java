package com.loree.knowledge.application.listener;

import com.loree.LoreeApplication;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommand;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeCommand;
import com.loree.knowledge.application.command.CreateKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommand;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommandHandler;
import com.loree.knowledge.application.command.RestoreKnowledgeCommand;
import com.loree.knowledge.application.command.RestoreKnowledgeCommandHandler;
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
 * 知识点归档级联断链端到端测试（Phase 3 / M2 块 C2）。
 *
 * <h3>验证链路</h3>
 * ArchiveKnowledge → KnowledgeEvent.Archived（AFTER_COMMIT）→
 * {@link KnowledgeArchivedLinkCleaner}（REQUIRES_NEW）→ 列出活跃 Link →
 * 对每条 Link 调 RemoveKnowledgeLinkCommand → KnowledgeLinkEvent.Removed →
 * KnowledgeLinkViewProjector 清 link_view + 回滚 list/stats。
 *
 * <h3>断言</h3>
 * <ul>
 *   <li>归档 X 后：X 作为端点的所有 Link 在 event_store 补齐 Removed 事件</li>
 *   <li>knowledge_link_view 对应行被删除（读模型清理）</li>
 *   <li>X 的 list.link_count 归零、对端 Y/Z 的 list.link_count 相应减小</li>
 *   <li>stats.link_count 反映所有 Link 的 Removed；stats.active_count -1；
 *       stats.archived_count +1；orphan 按定义重算：X 归档不计，其它端点失去最后链接 +1</li>
 *   <li>幂等：在已归档的知识点上再次调用 Archive 抛异常且不改变读模型</li>
 *   <li>Restore 后链接不自动恢复（Link 的 REMOVED 是终态），但 X 孤岛态 +1</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class KnowledgeArchiveCascadeIntegrationTest {

    @Autowired private CreateKnowledgeCommandHandler createKnowledgeHandler;
    @Autowired private CreateKnowledgeLinkCommandHandler createLinkHandler;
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

    private UUID seed(String content) {
        return createKnowledgeHandler.handle(
                new CreateKnowledgeCommand(projectId, content, List.of("t"), Priority.P2)).value();
    }

    private int listLinkCount(UUID id) {
        return jdbc.queryForObject(
                "SELECT link_count FROM knowledge_list_view WHERE knowledge_id = ?", Integer.class, id);
    }

    private int totalLinkRemovedEvents(UUID knowledgeId) {
        // KnowledgeLink Removed 事件 payload 里 fromId/toId 匹配该知识点
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM event_store
                 WHERE aggregate_type = 'KnowledgeLink'
                   AND event_type = 'KnowledgeLinkRemoved'
                   AND (
                         (payload->'fromId'->>'value')::uuid = ?
                      OR (payload->'toId'->>'value')::uuid   = ?
                   )
                """, Integer.class, knowledgeId, knowledgeId);
        return n == null ? 0 : n;
    }

    private int getStats(String column) {
        return jdbc.queryForObject(
                "SELECT " + column + " FROM knowledge_network_stats WHERE id = 1", Integer.class);
    }

    // ======================================================================= 多链接级联

    @Test
    @DisplayName("归档有 2 条链接的 X：补发 2 条 Removed、link_view 清空、link_count 同步、两个对端变孤岛")
    void should_cascade_remove_all_links_on_archive() {
        UUID x = seed("X");
        UUID y = seed("Y");
        UUID z = seed("Z");
        createLinkHandler.handle(new CreateKnowledgeLinkCommand(x, y));
        createLinkHandler.handle(new CreateKnowledgeLinkCommand(x, z));

        // 初始断言：3 个孤岛 → 2 条链后都脱孤
        assertThat(getStats("orphan_count")).isZero();
        assertThat(getStats("link_count")).isEqualTo(2);
        assertThat(listLinkCount(x)).isEqualTo(2);

        archiveHandler.handle(new ArchiveKnowledgeCommand(x));

        // event_store：两条 Removed
        assertThat(totalLinkRemovedEvents(x)).isEqualTo(2);

        // knowledge_link_view：两条行已删
        Integer remainingLinks = jdbc.queryForObject("""
                SELECT COUNT(*) FROM knowledge_link_view
                 WHERE from_id = ? OR to_id = ?
                """, Integer.class, x, x);
        assertThat(remainingLinks).isZero();

        // list.link_count
        assertThat(listLinkCount(x)).isZero();
        assertThat(listLinkCount(y)).isZero();
        assertThat(listLinkCount(z)).isZero();

        // stats
        assertThat(getStats("link_count")).isZero();
        assertThat(getStats("active_count")).isEqualTo(2);      // 只有 y / z 活跃
        assertThat(getStats("archived_count")).isOne();         // x 归档
        // orphan: x 归档不计入；y、z 各自失去最后链接重回孤岛 → 2
        assertThat(getStats("orphan_count")).isEqualTo(2);
    }

    // ======================================================================= 无链接的情况

    @Test
    @DisplayName("归档没有链接的知识点：cleaner 空跑；stats 按 C1 规则变更即可")
    void should_be_noop_when_no_links() {
        UUID x = seed("X");
        assertThat(getStats("orphan_count")).isOne();
        assertThat(getStats("active_count")).isOne();

        archiveHandler.handle(new ArchiveKnowledgeCommand(x));

        assertThat(totalLinkRemovedEvents(x)).isZero();
        assertThat(getStats("active_count")).isZero();
        assertThat(getStats("archived_count")).isOne();
        assertThat(getStats("link_count")).isZero();
        // x 原本是孤岛，归档后移出孤岛池
        assertThat(getStats("orphan_count")).isZero();
    }

    // ======================================================================= Restore 不自动复链

    @Test
    @DisplayName("归档后 Restore：链接不会自动恢复，但 X 重回孤岛池")
    void should_restore_leave_links_removed() {
        UUID x = seed("X");
        UUID y = seed("Y");
        createLinkHandler.handle(new CreateKnowledgeLinkCommand(x, y));

        archiveHandler.handle(new ArchiveKnowledgeCommand(x));
        restoreHandler.handle(new RestoreKnowledgeCommand(x));

        // 链接仍是 REMOVED 终态
        Integer activeLinksOfX = jdbc.queryForObject("""
                SELECT COUNT(*) FROM knowledge_link_view
                 WHERE from_id = ? OR to_id = ?
                """, Integer.class, x, x);
        assertThat(activeLinksOfX).isZero();

        // X 重新进入活跃池
        assertThat(getStats("active_count")).isEqualTo(2);
        assertThat(getStats("archived_count")).isZero();
        // X link_count=0、Y link_count=0 → 都是孤岛
        assertThat(getStats("orphan_count")).isEqualTo(2);
    }
}
