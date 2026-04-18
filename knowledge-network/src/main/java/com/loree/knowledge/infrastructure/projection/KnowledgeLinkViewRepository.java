package com.loree.knowledge.infrastructure.projection;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code knowledge_link_view} 及其联动列
 * （{@code knowledge_list_view.link_count}、{@code knowledge_detail_view.linked_ids}、
 *  {@code knowledge_network_stats.link_count / orphan_count}）
 * 的 JDBC 访问适配器（Phase 3 / M2 块 C2）。
 *
 * <h3>为什么不并入 {@link KnowledgeViewRepository}</h3>
 * <ul>
 *   <li>Link 事件 payload 只含 3 个 ID，投影时需要反查 list_view 取
 *       content / tags 填入冗余副本 —— 职责明显区别于 C1 的直写场景</li>
 *   <li>KnowledgeLink 的物理表结构（主键=link_id）与 Knowledge 解耦，分两个
 *       Repository 使各自 SQL 常量分组清晰、便于 CQRS 审阅</li>
 * </ul>
 *
 * <h3>JSONB 细节</h3>
 * <ul>
 *   <li>{@code knowledge_list_view.link_count} 是 INT 列，用算术自增/自减；
 *       {@code GREATEST(link_count - 1, 0)} 保底</li>
 *   <li>{@code knowledge_detail_view.linked_ids} 是 JSONB 数组；新增用
 *       {@code jsonb_insert} 追加到尾部（已去重交由调用方避免重复写入），
 *       移除用 {@code ? - ?::text} 操作符结合 jsonb_path_exists / array 转换</li>
 * </ul>
 */
@Repository
public class KnowledgeLinkViewRepository {

    // ==================================================================== link_view

    private static final String SQL_INSERT_LINK = """
            INSERT INTO knowledge_link_view
                (link_id, from_id, to_id,
                 from_content, to_content, from_tags, to_tags,
                 created_at)
            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)
            ON CONFLICT (link_id) DO NOTHING
            """;

    private static final String SQL_DELETE_LINK = """
            DELETE FROM knowledge_link_view WHERE link_id = ?
            """;

    /** 按端点查所有活跃 Link（仅 link_view 中仍存在的行）。归档级联清理用。 */
    private static final String SQL_FIND_ACTIVE_LINKS_OF = """
            SELECT link_id, from_id, to_id
              FROM knowledge_link_view
             WHERE from_id = ? OR to_id = ?
            """;

    /** 内容变动级联刷新：若知识点位于 from_id，刷 from_content；位于 to_id，刷 to_content。 */
    private static final String SQL_CASCADE_CONTENT_FROM = """
            UPDATE knowledge_link_view
               SET from_content = ?
             WHERE from_id = ?
            """;

    private static final String SQL_CASCADE_CONTENT_TO = """
            UPDATE knowledge_link_view
               SET to_content = ?
             WHERE to_id = ?
            """;

    private static final String SQL_CASCADE_TAGS_FROM = """
            UPDATE knowledge_link_view
               SET from_tags = ?::jsonb
             WHERE from_id = ?
            """;

    private static final String SQL_CASCADE_TAGS_TO = """
            UPDATE knowledge_link_view
               SET to_tags = ?::jsonb
             WHERE to_id = ?
            """;

    // ==================================================================== list_view.link_count

    private static final String SQL_LIST_INC_LINK_COUNT = """
            UPDATE knowledge_list_view
               SET link_count = link_count + 1,
                   updated_at = ?
             WHERE knowledge_id = ?
            """;

    private static final String SQL_LIST_DEC_LINK_COUNT = """
            UPDATE knowledge_list_view
               SET link_count = GREATEST(link_count - 1, 0),
                   updated_at = ?
             WHERE knowledge_id = ?
            """;

    /** 读 Knowledge 当前活跃状态与 link_count，供 orphan_count 转换判断。 */
    private static final String SQL_READ_LIST_SNAPSHOT = """
            SELECT link_count, is_archived
              FROM knowledge_list_view
             WHERE knowledge_id = ?
            """;

    // ==================================================================== detail_view.linked_ids

    // jsonb 数组追加；重复写入交给调用方防御（发生 dup 的极端场景代价仅是数组里有重复字符串，
    // 前端可去重展示，C2 做到"事件级别幂等"已足够）。
    private static final String SQL_DETAIL_ADD_LINKED = """
            UPDATE knowledge_detail_view
               SET linked_ids = linked_ids || to_jsonb(?::text),
                   updated_at = ?
             WHERE knowledge_id = ?
            """;

    // jsonb 去除指定字符串；使用 jsonb 的 "-" 运算符接受 text key 会移除数组中"==key"的元素。
    private static final String SQL_DETAIL_REMOVE_LINKED = """
            UPDATE knowledge_detail_view
               SET linked_ids = linked_ids - ?::text,
                   updated_at = ?
             WHERE knowledge_id = ?
            """;

    // ==================================================================== stats

    private static final String SQL_STATS_BUMP_LINK = """
            UPDATE knowledge_network_stats
               SET link_count = GREATEST(link_count + ?, 0),
                   updated_at = ?
             WHERE id = 1
            """;

    private static final String SQL_STATS_BUMP_ORPHAN = """
            UPDATE knowledge_network_stats
               SET orphan_count = GREATEST(orphan_count + ?, 0),
                   updated_at = ?
             WHERE id = 1
            """;

    // ==================================================================== 字段辅助

    /** 读 list_view 的 content / tags / is_archived，Projector 写 link_view 冗余副本时用。 */
    private static final String SQL_READ_LIST_VIEW_CONTENT_TAGS = """
            SELECT content, tags, is_archived
              FROM knowledge_list_view
             WHERE knowledge_id = ?
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public KnowledgeLinkViewRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    // ==================================================================== link_view CRUD

    public int insertLink(UUID linkId,
                          UUID fromId,
                          UUID toId,
                          String fromContent,
                          String toContent,
                          List<String> fromTags,
                          List<String> toTags,
                          Instant occurredAt) {
        return jdbc.update(SQL_INSERT_LINK,
                linkId, fromId, toId,
                fromContent, toContent,
                writeJson(fromTags), writeJson(toTags),
                Timestamp.from(occurredAt));
    }

    public int deleteLink(UUID linkId) {
        return jdbc.update(SQL_DELETE_LINK, linkId);
    }

    /**
     * 查询与指定 Knowledge 关联的所有活跃 Link。用于归档级联清理前列出待删 Link。
     */
    public List<LinkEndpoints> findActiveLinksOf(UUID knowledgeId) {
        return jdbc.query(SQL_FIND_ACTIVE_LINKS_OF,
                (rs, n) -> new LinkEndpoints(
                        (UUID) rs.getObject("link_id"),
                        (UUID) rs.getObject("from_id"),
                        (UUID) rs.getObject("to_id")),
                knowledgeId, knowledgeId);
    }

    // ==================================================================== 冗余列级联刷新

    /** Knowledge 内容变动时刷 link_view 中所有将其作为端点的 Link 行的冗余 content 副本。 */
    public int cascadeContent(UUID knowledgeId, String newContent) {
        int fromRows = jdbc.update(SQL_CASCADE_CONTENT_FROM, newContent, knowledgeId);
        int toRows   = jdbc.update(SQL_CASCADE_CONTENT_TO,   newContent, knowledgeId);
        return fromRows + toRows;
    }

    /** Knowledge 标签变动时刷 link_view 中所有将其作为端点的 Link 行的冗余 tags 副本。 */
    public int cascadeTags(UUID knowledgeId, List<String> newTags) {
        String json = writeJson(newTags);
        int fromRows = jdbc.update(SQL_CASCADE_TAGS_FROM, json, knowledgeId);
        int toRows   = jdbc.update(SQL_CASCADE_TAGS_TO,   json, knowledgeId);
        return fromRows + toRows;
    }

    // ==================================================================== list_view.link_count

    public int incListLinkCount(UUID knowledgeId, Instant occurredAt) {
        return jdbc.update(SQL_LIST_INC_LINK_COUNT, Timestamp.from(occurredAt), knowledgeId);
    }

    public int decListLinkCount(UUID knowledgeId, Instant occurredAt) {
        return jdbc.update(SQL_LIST_DEC_LINK_COUNT, Timestamp.from(occurredAt), knowledgeId);
    }

    /**
     * 读 Knowledge 在 list_view 中的 link_count / is_archived 快照。
     *
     * <p>orphan_count 转换需要"操作前"或"操作后"的 link_count 状态；
     * 调用方据此决定是否 +1 / -1。返回 {@link Optional#empty()} 表示行不存在（漏投）。
     */
    public Optional<ListSnapshot> readListSnapshot(UUID knowledgeId) {
        List<ListSnapshot> rows = jdbc.query(SQL_READ_LIST_SNAPSHOT,
                (rs, n) -> new ListSnapshot(rs.getInt("link_count"), rs.getBoolean("is_archived")),
                knowledgeId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    // ==================================================================== detail_view.linked_ids

    public int detailAddLinked(UUID knowledgeId, UUID linkedOther, Instant occurredAt) {
        return jdbc.update(SQL_DETAIL_ADD_LINKED,
                linkedOther.toString(), Timestamp.from(occurredAt), knowledgeId);
    }

    public int detailRemoveLinked(UUID knowledgeId, UUID linkedOther, Instant occurredAt) {
        return jdbc.update(SQL_DETAIL_REMOVE_LINKED,
                linkedOther.toString(), Timestamp.from(occurredAt), knowledgeId);
    }

    // ==================================================================== stats

    public int bumpStatsLinkCount(int delta, Instant occurredAt) {
        return jdbc.update(SQL_STATS_BUMP_LINK, delta, Timestamp.from(occurredAt));
    }

    public int bumpStatsOrphanCount(int delta, Instant occurredAt) {
        return jdbc.update(SQL_STATS_BUMP_ORPHAN, delta, Timestamp.from(occurredAt));
    }

    // ==================================================================== 读 list_view 端点快照（供 LinkCreated 冗余填充）

    /** 读端点 content / tags / is_archived，供 LinkCreated 投影写 link_view 冗余副本。 */
    public Optional<EndpointSnapshot> readEndpointSnapshot(UUID knowledgeId) {
        List<EndpointSnapshot> rows = jdbc.query(SQL_READ_LIST_VIEW_CONTENT_TAGS,
                (rs, n) -> new EndpointSnapshot(
                        rs.getString("content"),
                        readTags(rs.getString("tags")),
                        rs.getBoolean("is_archived")),
                knowledgeId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    // ==================================================================== 私有工具

    private String writeJson(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values == null ? List.of() : values);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("标签列表序列化为 JSON 失败：" + values, e);
        }
    }

    private List<String> readTags(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("标签 JSON 反序列化失败：" + json, e);
        }
    }

    // ==================================================================== 传值结构

    public record LinkEndpoints(UUID linkId, UUID fromId, UUID toId) {}

    public record ListSnapshot(int linkCount, boolean isArchived) {}

    public record EndpointSnapshot(String content, List<String> tags, boolean isArchived) {}
}
