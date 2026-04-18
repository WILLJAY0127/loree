package com.loree.knowledge.infrastructure.projection;

import com.loree.LoreeApplication;
import com.loree.knowledge.application.command.CreateKnowledgeCommand;
import com.loree.knowledge.application.command.CreateKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommand;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgeContentCommand;
import com.loree.knowledge.application.command.EditKnowledgeContentCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommand;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommandHandler;
import com.loree.knowledge.application.command.RemoveKnowledgeLinkCommand;
import com.loree.knowledge.application.command.RemoveKnowledgeLinkCommandHandler;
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
 * KnowledgeLink 事件 + Knowledge 级联事件 → {@code knowledge_link_view} +
 * list.link_count + detail.linked_ids + stats.link_count/orphan_count 的端到端
 * 投影测试（Phase 3 / M2 块 C2）。
 *
 * <h3>覆盖</h3>
 * <ul>
 *   <li>LinkCreated：插入 link_view（反查 list 取 content/tags 填充）、list.link_count ±1、
 *       detail.linked_ids 双向追加、stats.link_count +1、orphan 端点 -1</li>
 *   <li>LinkRemoved：删 link_view、list.link_count -1、detail.linked_ids 双向移除、
 *       stats.link_count -1、后续端点变孤岛时 orphan +1</li>
 *   <li>Knowledge ContentUpdated / TagsUpdated：级联刷 link_view 的 from/to 冗余副本</li>
 *   <li>Deposited：orphan_count +1（刚入库必为孤岛）</li>
 *   <li>Archived/Restored 对 orphan 的纯度单测（不触发级联清理场景）放
 *       KnowledgeArchiveCascadeIntegrationTest 专题覆盖</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class KnowledgeLinkViewProjectorIntegrationTest {

    @Autowired private CreateKnowledgeCommandHandler createKnowledgeHandler;
    @Autowired private CreateKnowledgeLinkCommandHandler createLinkHandler;
    @Autowired private RemoveKnowledgeLinkCommandHandler removeLinkHandler;
    @Autowired private EditKnowledgeContentCommandHandler editContentHandler;
    @Autowired private EditKnowledgeTagsCommandHandler editTagsHandler;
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

    private UUID seedKnowledge(String content, List<String> tags) {
        return createKnowledgeHandler.handle(
                new CreateKnowledgeCommand(projectId, content, tags, Priority.P2)).value();
    }

    private Integer getInt(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private String getString(String sql, Object... args) {
        return jdbc.queryForObject(sql, String.class, args);
    }

    private int listLinkCount(UUID id) {
        return getInt("SELECT link_count FROM knowledge_list_view WHERE knowledge_id = ?", id);
    }

    private String detailLinkedIds(UUID id) {
        return getString("SELECT linked_ids::text FROM knowledge_detail_view WHERE knowledge_id = ?", id);
    }

    private int statsLinkCount() {
        return getInt("SELECT link_count FROM knowledge_network_stats WHERE id = 1");
    }

    private int statsOrphanCount() {
        return getInt("SELECT orphan_count FROM knowledge_network_stats WHERE id = 1");
    }

    // ======================================================================= Deposited → orphan +1

    @Test
    @DisplayName("Deposited：新知识点进入孤岛池（orphan_count +1）")
    void should_bump_orphan_on_deposited() {
        seedKnowledge("A", List.of("t"));
        assertThat(statsOrphanCount()).isOne();

        seedKnowledge("B", List.of("t"));
        assertThat(statsOrphanCount()).isEqualTo(2);
    }

    // ======================================================================= LinkCreated

    @Test
    @DisplayName("LinkCreated：link_view 插入、list.link_count=1、detail.linked_ids 互含、stats +1、两端脱孤")
    void should_project_link_created() {
        UUID a = seedKnowledge("A-内容", List.of("tagA"));
        UUID b = seedKnowledge("B-内容", List.of("tagB1", "tagB2"));

        assertThat(statsOrphanCount()).isEqualTo(2);

        UUID linkId = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b)).value();

        assertThat(getInt("SELECT COUNT(*) FROM knowledge_link_view WHERE link_id = ?", linkId)).isOne();

        // from_id < to_id 规范化：读出来的 from/to 可能不是我们传入的 a/b 顺序
        UUID fromId = jdbc.queryForObject(
                "SELECT from_id FROM knowledge_link_view WHERE link_id = ?", UUID.class, linkId);
        UUID toId = jdbc.queryForObject(
                "SELECT to_id FROM knowledge_link_view WHERE link_id = ?", UUID.class, linkId);
        assertThat(fromId.compareTo(toId)).isNegative();
        assertThat(List.of(fromId, toId)).containsExactlyInAnyOrder(a, b);

        // 冗余副本：from_content / to_content 与 list_view 一致
        String fromContent = getString(
                "SELECT from_content FROM knowledge_link_view WHERE link_id = ?", linkId);
        String toContent = getString(
                "SELECT to_content FROM knowledge_link_view WHERE link_id = ?", linkId);
        assertThat(fromContent).isEqualTo(fromId.equals(a) ? "A-内容" : "B-内容");
        assertThat(toContent).isEqualTo(toId.equals(a) ? "A-内容" : "B-内容");

        // list.link_count 双侧 +1
        assertThat(listLinkCount(a)).isOne();
        assertThat(listLinkCount(b)).isOne();

        // detail.linked_ids 双侧互含
        assertThat(detailLinkedIds(a)).contains("\"" + b + "\"");
        assertThat(detailLinkedIds(b)).contains("\"" + a + "\"");

        // stats
        assertThat(statsLinkCount()).isOne();
        assertThat(statsOrphanCount()).isZero(); // 两端都脱孤
    }

    @Test
    @DisplayName("同端点多条 Link：第二条只让双侧 link_count +1，不再影响 orphan（已为 0）")
    void should_increment_link_count_without_further_orphan_change() {
        UUID a = seedKnowledge("A", List.of("tA"));
        UUID b = seedKnowledge("B", List.of("tB"));
        UUID c = seedKnowledge("C", List.of("tC"));

        createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));
        // 此时 orphan = 1（只有 c 孤立）

        assertThat(listLinkCount(a)).isOne();
        assertThat(listLinkCount(b)).isOne();
        assertThat(statsOrphanCount()).isEqualTo(1);

        createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, c));

        assertThat(listLinkCount(a)).isEqualTo(2);
        assertThat(listLinkCount(b)).isOne();
        assertThat(listLinkCount(c)).isOne();
        assertThat(statsLinkCount()).isEqualTo(2);
        assertThat(statsOrphanCount()).isZero(); // c 也脱孤
    }

    // ======================================================================= LinkRemoved

    @Test
    @DisplayName("LinkRemoved：link_view 删除、link_count 回滚、detail.linked_ids 互除、端点重回孤岛")
    void should_project_link_removed() {
        UUID a = seedKnowledge("A", List.of("tA"));
        UUID b = seedKnowledge("B", List.of("tB"));
        UUID linkId = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b)).value();

        removeLinkHandler.handle(new RemoveKnowledgeLinkCommand(linkId));

        assertThat(getInt("SELECT COUNT(*) FROM knowledge_link_view WHERE link_id = ?", linkId)).isZero();
        assertThat(listLinkCount(a)).isZero();
        assertThat(listLinkCount(b)).isZero();
        assertThat(detailLinkedIds(a)).doesNotContain(b.toString());
        assertThat(detailLinkedIds(b)).doesNotContain(a.toString());
        assertThat(statsLinkCount()).isZero();
        assertThat(statsOrphanCount()).isEqualTo(2); // 都变回孤岛
    }

    @Test
    @DisplayName("多 Link 场景下 Remove 其一：只有失去最后一条活跃关联的端点才变回孤岛")
    void should_respect_orphan_edge_when_still_linked() {
        UUID a = seedKnowledge("A", List.of("tA"));
        UUID b = seedKnowledge("B", List.of("tB"));
        UUID c = seedKnowledge("C", List.of("tC"));

        UUID linkAB = createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b)).value();
        createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, c));
        // 此时 a.link_count=2, b.link_count=1, c.link_count=1, orphan=0

        removeLinkHandler.handle(new RemoveKnowledgeLinkCommand(linkAB));

        assertThat(listLinkCount(a)).isOne();
        assertThat(listLinkCount(b)).isZero();
        assertThat(listLinkCount(c)).isOne();
        assertThat(statsOrphanCount()).isEqualTo(1); // 只有 b 重回孤岛
    }

    // ======================================================================= ContentUpdated 级联

    @Test
    @DisplayName("ContentUpdated：link_view 中该端点作为 from 或 to 的所有行 content 同步刷新")
    void should_cascade_content_update_to_link_view() {
        UUID a = seedKnowledge("A-原", List.of("t"));
        UUID b = seedKnowledge("B-原", List.of("t"));
        UUID c = seedKnowledge("C-原", List.of("t"));
        createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));
        createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, c));

        editContentHandler.handle(new EditKnowledgeContentCommand(a, "A-新"));

        Integer aAsFromRows = getInt(
                "SELECT COUNT(*) FROM knowledge_link_view WHERE from_id = ? AND from_content = 'A-新'", a);
        Integer aAsToRows = getInt(
                "SELECT COUNT(*) FROM knowledge_link_view WHERE to_id = ? AND to_content = 'A-新'", a);
        assertThat(aAsFromRows + aAsToRows).isEqualTo(2);

        // b/c 未改动
        assertThat(getInt("SELECT COUNT(*) FROM knowledge_link_view WHERE from_content = 'B-原' OR to_content = 'B-原'")).isOne();
        assertThat(getInt("SELECT COUNT(*) FROM knowledge_link_view WHERE from_content = 'C-原' OR to_content = 'C-原'")).isOne();
    }

    // ======================================================================= TagsUpdated 级联

    @Test
    @DisplayName("TagsUpdated：link_view 中该端点的 from_tags / to_tags 冗余副本刷新")
    void should_cascade_tags_update_to_link_view() {
        UUID a = seedKnowledge("A", List.of("旧A"));
        UUID b = seedKnowledge("B", List.of("旧B"));
        createLinkHandler.handle(new CreateKnowledgeLinkCommand(a, b));

        editTagsHandler.handle(new EditKnowledgeTagsCommand(a, List.of("新A1", "新A2")));

        // 找到 a 对应的 tags 列（要么 from_tags 要么 to_tags，由规范化决定）
        String tagsJson = jdbc.queryForObject("""
                SELECT CASE WHEN from_id = ? THEN from_tags::text ELSE to_tags::text END
                  FROM knowledge_link_view
                 WHERE from_id = ? OR to_id = ?
                """, String.class, a, a, a);

        assertThat(tagsJson).isEqualTo("[\"新A1\", \"新A2\"]");
    }
}
