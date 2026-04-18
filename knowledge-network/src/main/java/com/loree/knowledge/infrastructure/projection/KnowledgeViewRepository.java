package com.loree.knowledge.infrastructure.projection;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.knowledge.application.query.KnowledgeDetailView;
import com.loree.knowledge.application.query.KnowledgeListItem;
import com.loree.knowledge.application.query.KnowledgePageView;
import com.loree.knowledge.application.query.LinkedKnowledgeView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code knowledge_list_view} + {@code knowledge_detail_view} + {@code tag_view}
 * + {@code knowledge_network_stats} 四张读模型的 JDBC 访问适配器（Phase 3 / M2 块 C1）。
 *
 * <h3>为什么把四张表封在一个 Repository</h3>
 * <ul>
 *   <li>list / detail 的 Knowledge 快照列高度重合（仅 {@code linked_ids} / {@code review_notes}
 *       独有），两条 INSERT/UPDATE 放在同一调用点便于审阅 CQRS 链路</li>
 *   <li>tag_view / network_stats 的维护天然与 Knowledge 事件联动（Deposited → 标签 +1，
 *       Archived → active_count -1），放同一 Repository 可避免 Projector 散开注入多个 Repo</li>
 * </ul>
 *
 * <h3>跨 BC 读 {@code project_view}</h3>
 * {@code project_view} 由 M1 ProjectManagement 维护，但作为项目字典型读模型
 * 在 M2 场景中属于可共享查询。通过 {@link #findProjectName(UUID)} 只读访问，
 * 不侵犯 M1 的写路径；若未来要彻底隔离，可将其抽取为独立 Port。
 *
 * <h3>JSONB 写入</h3>
 * tags / linked_ids / review_notes 列类型为 JSONB，Spring JDBC 不会自动识别 String →
 * JSONB，因此 SQL 中用 {@code ?::jsonb} 强制转换，参数仍是 {@link ObjectMapper} 序列化出来
 * 的字符串。
 */
@Repository
public class KnowledgeViewRepository {

    // ---------- project_view 字典（跨 BC 读） ----------

    private static final String SQL_FIND_PROJECT_NAME = """
            SELECT name FROM project_view WHERE project_id = ?
            """;

    // ---------- knowledge_list_view ----------

    private static final String SQL_INSERT_LIST = """
            INSERT INTO knowledge_list_view
                (knowledge_id, task_id, project_id, project_name,
                 content, tags, priority, link_count, is_archived,
                 created_at, updated_at, archived_at)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, 0, FALSE, ?, ?, NULL)
            ON CONFLICT (knowledge_id) DO NOTHING
            """;

    private static final String SQL_UPDATE_LIST_CONTENT = """
            UPDATE knowledge_list_view
               SET content = ?, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_UPDATE_LIST_TAGS = """
            UPDATE knowledge_list_view
               SET tags = ?::jsonb, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_UPDATE_LIST_PRIORITY = """
            UPDATE knowledge_list_view
               SET priority = ?, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_ARCHIVE_LIST = """
            UPDATE knowledge_list_view
               SET is_archived = TRUE, archived_at = ?, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_RESTORE_LIST = """
            UPDATE knowledge_list_view
               SET is_archived = FALSE, archived_at = NULL, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_FIND_LIST_TAGS = """
            SELECT tags FROM knowledge_list_view WHERE knowledge_id = ?
            """;

    // ---------- knowledge_detail_view ----------

    private static final String SQL_INSERT_DETAIL = """
            INSERT INTO knowledge_detail_view
                (knowledge_id, task_id, project_id, project_name,
                 content, tags, priority, is_archived,
                 linked_ids, review_notes,
                 created_at, updated_at, archived_at)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, FALSE,
                    '[]'::jsonb, '[]'::jsonb,
                    ?, ?, NULL)
            ON CONFLICT (knowledge_id) DO NOTHING
            """;

    private static final String SQL_UPDATE_DETAIL_CONTENT = """
            UPDATE knowledge_detail_view
               SET content = ?, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_UPDATE_DETAIL_TAGS = """
            UPDATE knowledge_detail_view
               SET tags = ?::jsonb, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_UPDATE_DETAIL_PRIORITY = """
            UPDATE knowledge_detail_view
               SET priority = ?, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_ARCHIVE_DETAIL = """
            UPDATE knowledge_detail_view
               SET is_archived = TRUE, archived_at = ?, updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_RESTORE_DETAIL = """
            UPDATE knowledge_detail_view
               SET is_archived = FALSE, archived_at = NULL, updated_at = ?
             WHERE knowledge_id = ?
            """;

    // ---------- tag_view ----------

    // 幂等 UPSERT：首次引用时 usage_count=1，已存在时 +1；last_used_at 用 GREATEST 防止
    // 乱序事件把时间回拨（Modulith AFTER_COMMIT 场景下通常顺序，但留出保险）。
    private static final String SQL_UPSERT_TAG = """
            INSERT INTO tag_view (tag_name, usage_count, last_used_at)
            VALUES (?, 1, ?)
            ON CONFLICT (tag_name) DO UPDATE
              SET usage_count = tag_view.usage_count + 1,
                  last_used_at = GREATEST(tag_view.last_used_at, EXCLUDED.last_used_at)
            """;

    // 归档不递减（仓库注释：COMMENT ON COLUMN tag_view.usage_count 已明确说明），
    // 只有 TagsUpdated 把一个 tag 从集合中真正移除时才调用本方法。
    // usage_count 保底不低于 0，保留 0 计数的历史标签便于"曾用过"审计。
    private static final String SQL_DECREMENT_TAG = """
            UPDATE tag_view
               SET usage_count = GREATEST(usage_count - 1, 0)
             WHERE tag_name = ?
            """;

    // ---------- knowledge_network_stats（单行表 id=1） ----------

    private static final String SQL_BUMP_STATS_ON_DEPOSIT = """
            UPDATE knowledge_network_stats
               SET active_count = active_count + 1,
                   updated_at   = ?
             WHERE id = 1
            """;

    private static final String SQL_BUMP_STATS_ON_ARCHIVE = """
            UPDATE knowledge_network_stats
               SET active_count   = GREATEST(active_count - 1, 0),
                   archived_count = archived_count + 1,
                   updated_at     = ?
             WHERE id = 1
            """;

    private static final String SQL_BUMP_STATS_ON_RESTORE = """
            UPDATE knowledge_network_stats
               SET active_count   = active_count + 1,
                   archived_count = GREATEST(archived_count - 1, 0),
                   updated_at     = ?
             WHERE id = 1
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public KnowledgeViewRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    // ===================================================================== project 字典

    /**
     * 查 {@code project_view.name}；项目不存在返回 {@link Optional#empty()}。
     *
     * <p>Projector 拿它把 {@code project_name} 冗余写入 list/detail，避免查询侧 JOIN。
     */
    public Optional<String> findProjectName(UUID projectId) {
        List<String> rows = jdbc.query(SQL_FIND_PROJECT_NAME,
                (rs, n) -> rs.getString("name"), projectId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    // ===================================================================== list / detail

    /**
     * 插入 {@code knowledge_list_view} + {@code knowledge_detail_view} 两行。
     *
     * <p>{@code taskId} 允许为 {@code null}（独立创建场景）。
     *
     * @return 两张表总受影响行数；上游按 &gt; 0 判断"命中 / 漏投"
     */
    public int insertViews(UUID knowledgeId,
                           UUID taskId,
                           UUID projectId,
                           String projectName,
                           String content,
                           List<String> tagNames,
                           String priorityName,
                           Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        String tagsJson = writeJson(tagNames);
        int listRows = jdbc.update(SQL_INSERT_LIST,
                knowledgeId, taskId, projectId, projectName,
                content, tagsJson, priorityName,
                ts, ts);
        int detailRows = jdbc.update(SQL_INSERT_DETAIL,
                knowledgeId, taskId, projectId, projectName,
                content, tagsJson, priorityName,
                ts, ts);
        return listRows + detailRows;
    }

    public int updateContent(UUID knowledgeId, String newContent, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_UPDATE_LIST_CONTENT, newContent, ts, knowledgeId)
                + jdbc.update(SQL_UPDATE_DETAIL_CONTENT, newContent, ts, knowledgeId);
    }

    public int updateTags(UUID knowledgeId, List<String> newTags, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        String tagsJson = writeJson(newTags);
        return jdbc.update(SQL_UPDATE_LIST_TAGS, tagsJson, ts, knowledgeId)
                + jdbc.update(SQL_UPDATE_DETAIL_TAGS, tagsJson, ts, knowledgeId);
    }

    public int updatePriority(UUID knowledgeId, String priorityName, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_UPDATE_LIST_PRIORITY, priorityName, ts, knowledgeId)
                + jdbc.update(SQL_UPDATE_DETAIL_PRIORITY, priorityName, ts, knowledgeId);
    }

    public int archive(UUID knowledgeId, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_ARCHIVE_LIST, ts, ts, knowledgeId)
                + jdbc.update(SQL_ARCHIVE_DETAIL, ts, ts, knowledgeId);
    }

    public int restore(UUID knowledgeId, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_RESTORE_LIST, ts, knowledgeId)
                + jdbc.update(SQL_RESTORE_DETAIL, ts, knowledgeId);
    }

    /**
     * 读取 list_view 当前标签集合，供 {@link
     * com.loree.knowledge.domain.knowledge.KnowledgeEvent.TagsUpdated}
     * 事件 diff 出 added / removed 两组标签。
     *
     * @return 空 Optional 表示行不存在（漏投）；空列表表示当前标签为空（目前 VO 约束禁止此态）
     */
    public Optional<List<String>> findCurrentTags(UUID knowledgeId) {
        List<List<String>> rows = jdbc.query(SQL_FIND_LIST_TAGS,
                (rs, n) -> readTags(rs.getString("tags")), knowledgeId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    // ===================================================================== tag_view

    public int upsertTag(String tagName, Instant occurredAt) {
        return jdbc.update(SQL_UPSERT_TAG, tagName, Timestamp.from(occurredAt));
    }

    public int decrementTag(String tagName) {
        return jdbc.update(SQL_DECREMENT_TAG, tagName);
    }

    // ===================================================================== stats

    public int bumpStatsOnDeposit(Instant occurredAt) {
        return jdbc.update(SQL_BUMP_STATS_ON_DEPOSIT, Timestamp.from(occurredAt));
    }

    public int bumpStatsOnArchive(Instant occurredAt) {
        return jdbc.update(SQL_BUMP_STATS_ON_ARCHIVE, Timestamp.from(occurredAt));
    }

    public int bumpStatsOnRestore(Instant occurredAt) {
        return jdbc.update(SQL_BUMP_STATS_ON_RESTORE, Timestamp.from(occurredAt));
    }

    // ===================================================================== 私有工具

    private String writeJson(List<String> tags) {
        try {
            return objectMapper.writeValueAsString(tags);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("标签列表序列化为 JSON 失败：" + tags, e);
        }
    }

    private List<String> readTags(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("标签 JSON 反序列化失败：" + json, e);
        }
    }

    // ===================================================================== 查询（Phase 3 / M2 块 D1）

    private static final String LIST_SELECT_COLUMNS = """
            knowledge_id, task_id, project_id, project_name,
            content, tags, priority, link_count, is_archived,
            created_at, updated_at
            """;

    private static final String DETAIL_SELECT_COLUMNS = """
            knowledge_id, task_id, project_id, project_name,
            content, tags, priority, is_archived,
            created_at, updated_at, archived_at
            """;

    private static final String SQL_FIND_DETAIL_BY_ID = """
            SELECT %s FROM knowledge_detail_view WHERE knowledge_id = ?
            """.formatted(DETAIL_SELECT_COLUMNS);

    // 端点的 content / tags 已由 C2 projector 冗余进 link_view，避免 JOIN 回 list_view。
    private static final String SQL_FIND_LINKS_OF_KNOWLEDGE = """
            SELECT link_id, from_id, to_id, from_content, to_content, from_tags, to_tags
              FROM knowledge_link_view
             WHERE from_id = ? OR to_id = ?
             ORDER BY created_at DESC
            """;

    private final RowMapper<KnowledgeListItem> listItemRowMapper = (rs, n) -> new KnowledgeListItem(
            (UUID) rs.getObject("knowledge_id"),
            (UUID) rs.getObject("task_id"),
            (UUID) rs.getObject("project_id"),
            rs.getString("project_name"),
            rs.getString("content"),
            readTags(rs.getString("tags")),
            rs.getString("priority"),
            rs.getInt("link_count"),
            rs.getBoolean("is_archived"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant()
    );

    /**
     * 按筛选条件 + 分页查询 {@code knowledge_list_view}。
     *
     * <h3>动态 SQL 策略</h3>
     * <ul>
     *   <li>用 {@link StringBuilder} 拼接 WHERE 子句，只在非 null 时追加条件，参数用占位符
     *       避免拼接导致 SQL 注入</li>
     *   <li>{@code tag} 走 JSONB 包含：{@code tags @> '["<name>"]'::jsonb}，命中
     *       {@code idx_knowledge_list_tags} GIN 索引</li>
     *   <li>{@code isArchived} 始终参与筛选（null 由 Handler 默认为 false，参数列表不会出现 null）</li>
     *   <li>排序：{@code updated_at DESC, knowledge_id ASC}，tie-break 让分页稳定</li>
     *   <li>分页：{@code LIMIT ? OFFSET ?}；count 单独查一次确保 totalElements 准确</li>
     * </ul>
     */
    public KnowledgePageView<KnowledgeListItem> findKnowledgeList(UUID projectId,
                                                                  UUID taskId,
                                                                  String priority,
                                                                  String tagName,
                                                                  Boolean isArchived,
                                                                  int page,
                                                                  int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (projectId != null) {
            where.append(" AND project_id = ?");
            params.add(projectId);
        }
        if (taskId != null) {
            where.append(" AND task_id = ?");
            params.add(taskId);
        }
        if (priority != null && !priority.isBlank()) {
            where.append(" AND priority = ?");
            params.add(priority);
        }
        if (tagName != null && !tagName.isBlank()) {
            where.append(" AND tags @> ?::jsonb");
            params.add("[\"" + tagName.replace("\"", "\\\"") + "\"]");
        }
        if (isArchived != null) {
            where.append(" AND is_archived = ?");
            params.add(isArchived);
        }

        String countSql = "SELECT COUNT(*) FROM knowledge_list_view" + where;
        Long total = jdbc.queryForObject(countSql, Long.class, params.toArray());
        long totalElements = total == null ? 0L : total;

        if (totalElements == 0) {
            return KnowledgePageView.of(List.of(), page, size, 0L);
        }

        String listSql = "SELECT " + LIST_SELECT_COLUMNS
                + " FROM knowledge_list_view"
                + where
                + " ORDER BY updated_at DESC, knowledge_id ASC"
                + " LIMIT ? OFFSET ?";
        List<Object> listParams = new ArrayList<>(params);
        listParams.add(size);
        listParams.add((long) page * size);

        List<KnowledgeListItem> items = jdbc.query(listSql, listItemRowMapper, listParams.toArray());
        return KnowledgePageView.of(items, page, size, totalElements);
    }

    /**
     * 按主键查 {@code knowledge_detail_view} + 关联知识点列表。
     *
     * <p>不存在返回 {@link Optional#empty()}；Handler 决定抛
     * {@code KnowledgeNotFoundException} 还是退化为其他行为。
     *
     * <p>{@code reviewNotes} 在 Phase 3 / M2 阶段恒为空数组（由 M3 回写），这里不读
     * {@code review_notes} 列以避免 JSONB 反序列化对详情页的开销。
     */
    public Optional<KnowledgeDetailView> findKnowledgeDetail(UUID knowledgeId) {
        List<DetailCore> rows = jdbc.query(SQL_FIND_DETAIL_BY_ID, detailCoreRowMapper(), knowledgeId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        DetailCore core = rows.get(0);
        List<LinkedKnowledgeView> linked = findLinkedKnowledge(knowledgeId);
        return Optional.of(new KnowledgeDetailView(
                core.knowledgeId,
                core.taskId,
                core.projectId,
                core.projectName,
                core.content,
                core.tags,
                core.priority,
                core.isArchived,
                linked,
                List.of(),
                core.createdAt,
                core.updatedAt,
                core.archivedAt
        ));
    }

    /**
     * 查 {@code knowledge_link_view} 中所有以 {@code knowledgeId} 为端点的关联，
     * 翻转端点后返回"对端"信息（内容 / 标签 / linkId）。
     *
     * <p>聚合层保证 {@code from_id < to_id}，但从用户视角无方向：查询时两端都要扫。
     * 索引命中：{@code idx_knowledge_link_from} 或 {@code idx_knowledge_link_to} 的组合扫描。
     */
    public List<LinkedKnowledgeView> findLinkedKnowledge(UUID knowledgeId) {
        return jdbc.query(SQL_FIND_LINKS_OF_KNOWLEDGE, (rs, n) -> {
            UUID fromId = (UUID) rs.getObject("from_id");
            UUID toId = (UUID) rs.getObject("to_id");
            boolean queriedIsFrom = fromId.equals(knowledgeId);
            UUID otherId = queriedIsFrom ? toId : fromId;
            String otherContent = queriedIsFrom ? rs.getString("to_content") : rs.getString("from_content");
            List<String> otherTags = queriedIsFrom
                    ? readTags(rs.getString("to_tags"))
                    : readTags(rs.getString("from_tags"));
            return new LinkedKnowledgeView(otherId, otherContent, otherTags,
                    (UUID) rs.getObject("link_id"));
        }, knowledgeId, knowledgeId);
    }

    // ---------- 详情核心字段中间结构 ----------

    private record DetailCore(
            UUID knowledgeId,
            UUID taskId,
            UUID projectId,
            String projectName,
            String content,
            List<String> tags,
            String priority,
            boolean isArchived,
            Instant createdAt,
            Instant updatedAt,
            Instant archivedAt
    ) {
    }

    private RowMapper<DetailCore> detailCoreRowMapper() {
        return (ResultSet rs, int n) -> mapDetailCore(rs);
    }

    private DetailCore mapDetailCore(ResultSet rs) throws SQLException {
        Timestamp archivedTs = rs.getTimestamp("archived_at");
        return new DetailCore(
                (UUID) rs.getObject("knowledge_id"),
                (UUID) rs.getObject("task_id"),
                (UUID) rs.getObject("project_id"),
                rs.getString("project_name"),
                rs.getString("content"),
                readTags(rs.getString("tags")),
                rs.getString("priority"),
                rs.getBoolean("is_archived"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                archivedTs == null ? null : archivedTs.toInstant()
        );
    }
}
