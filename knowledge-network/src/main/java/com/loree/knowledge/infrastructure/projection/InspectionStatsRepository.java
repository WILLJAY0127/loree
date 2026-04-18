package com.loree.knowledge.infrastructure.projection;

import com.loree.knowledge.application.query.InspectionStep1Item;
import com.loree.knowledge.application.query.InspectionStep2Pair;
import com.loree.knowledge.application.query.InspectionStep3Item;
import com.loree.knowledge.application.query.InspectionStep4Summary;
import com.loree.knowledge.application.query.InspectionStatusView;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 巡检相关读模型访问（Phase 3 / M2 块 E）。
 *
 * <h3>职责</h3>
 * <ul>
 *   <li>{@code knowledge_network_stats.last_inspection_at} 读写</li>
 *   <li>Step1：本周新增知识点列表（活跃 + {@code created_at ≥ weekStart}）</li>
 *   <li>Step2：本周新增知识点与其他活跃知识点的共同标签推荐对（未建立关联者）</li>
 *   <li>Step3：孤岛知识点（活跃 + {@code link_count = 0}）</li>
 *   <li>Step4：健康摘要 —— stats 单行 + 按 {@code weekStart} 聚合的 week_new 口径</li>
 * </ul>
 *
 * <h3>Step2 推荐对的匹配口径</h3>
 * 为对齐 API §S3.4 "本周可能存在关联的知识点对"：
 * <ul>
 *   <li>A 必须是本周新增的活跃知识点（{@code created_at ≥ weekStart AND is_archived = FALSE}）</li>
 *   <li>B 是任意活跃知识点，且与 A 存在至少 1 个共同标签</li>
 *   <li>(A, B) 与源/目标方向无关：{@code A.id < B.id}，避免同一对重复返回</li>
 *   <li>{@code knowledge_link_view} 中不存在 (A,B) 或 (B,A) 对（过滤已建立关联）</li>
 * </ul>
 * 标签匹配用 {@code a.tags ?| SELECT jsonb_array_elements_text(b.tags)} 不便在 JDBC 下拼装，
 * 这里改用 {@code a.tags @> jsonb_build_array(...) OR ...}——但标签数动态，故退回为
 * {@code EXISTS (SELECT 1 FROM jsonb_array_elements_text(a.tags) t1
 *                 WHERE b.tags @> jsonb_build_array(t1))}，PG 原生支持。
 */
@Repository
public class InspectionStatsRepository {

    // ========================================================================= last_inspection_at

    private static final String SQL_UPDATE_LAST_INSPECTION_AT = """
            UPDATE knowledge_network_stats
               SET last_inspection_at = ?,
                   updated_at         = ?
             WHERE id = 1
            """;

    private static final String SQL_READ_LAST_INSPECTION_AT = """
            SELECT last_inspection_at FROM knowledge_network_stats WHERE id = 1
            """;

    // ========================================================================= Step1 本周新增

    private static final String SQL_STEP1_NEW_THIS_WEEK = """
            SELECT knowledge_id, content, tags, priority, created_at
              FROM knowledge_list_view
             WHERE is_archived = FALSE
               AND created_at >= ?
             ORDER BY created_at DESC, knowledge_id ASC
            """;

    // ========================================================================= Step2 推荐对

    // 共同标签判定：A.tags 中存在任一元素出现在 B.tags 里
    // EXISTS + jsonb_array_elements_text 扫描 A 标签；再用 B.tags @> jsonb_build_array(t)
    // 命中 B 的 GIN 索引。
    // 对称去重：a.knowledge_id < b.knowledge_id
    // 筛选"至少一侧是本周新增"：(a.created_at >= ? OR b.created_at >= ?)
    //   仅用 a.created_at >= ? 会导致"当老点的 uuid < 新点的 uuid"时该对被漏掉
    //   （ON 约束把老点排到 a 位，filter 再把它过滤掉）。
    // 过滤已关联：NOT EXISTS knowledge_link_view 双向判重
    private static final String SQL_STEP2_PAIRS = """
            SELECT
                a.knowledge_id AS from_id,
                a.content      AS from_content,
                a.tags         AS from_tags,
                b.knowledge_id AS to_id,
                b.content      AS to_content,
                b.tags         AS to_tags
              FROM knowledge_list_view a
              JOIN knowledge_list_view b
                ON a.knowledge_id < b.knowledge_id
             WHERE a.is_archived = FALSE
               AND b.is_archived = FALSE
               AND (a.created_at >= ? OR b.created_at >= ?)
               AND EXISTS (
                    SELECT 1
                      FROM jsonb_array_elements_text(a.tags) t(tag)
                     WHERE b.tags @> jsonb_build_array(t.tag)
                 )
               AND NOT EXISTS (
                    SELECT 1 FROM knowledge_link_view l
                     WHERE (l.from_id = a.knowledge_id AND l.to_id = b.knowledge_id)
                        OR (l.from_id = b.knowledge_id AND l.to_id = a.knowledge_id)
                 )
             ORDER BY GREATEST(a.created_at, b.created_at) DESC,
                      a.knowledge_id ASC, b.knowledge_id ASC
            """;

    // ========================================================================= Step3 孤岛

    private static final String SQL_STEP3_ORPHANS = """
            SELECT knowledge_id, content, tags, priority, link_count
              FROM knowledge_list_view
             WHERE is_archived = FALSE
               AND link_count  = 0
             ORDER BY created_at ASC, knowledge_id ASC
            """;

    // ========================================================================= Step4 健康摘要

    private static final String SQL_STEP4_STATS = """
            SELECT active_count, archived_count, link_count, orphan_count
              FROM knowledge_network_stats
             WHERE id = 1
            """;

    private static final String SQL_STEP4_WEEK_NEW_COUNT = """
            SELECT COUNT(*) FROM knowledge_list_view
             WHERE is_archived = FALSE
               AND created_at >= ?
            """;

    private static final String SQL_STEP4_WEEK_NEW_LINK_COUNT = """
            SELECT COUNT(*) FROM knowledge_link_view
             WHERE created_at >= ?
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public InspectionStatsRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public int updateLastInspectionAt(Instant at) {
        Timestamp ts = Timestamp.from(at);
        return jdbc.update(SQL_UPDATE_LAST_INSPECTION_AT, ts, ts);
    }

    /** 读 {@code last_inspection_at}；单行表理论上恒存在，返回 Optional 保留兜底。 */
    public Optional<Instant> readLastInspectionAt() {
        List<Instant> rows = jdbc.query(SQL_READ_LAST_INSPECTION_AT, (rs, n) -> {
            Timestamp ts = rs.getTimestamp("last_inspection_at");
            return ts == null ? null : ts.toInstant();
        });
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Instant value = rows.get(0);
        return value == null ? Optional.empty() : Optional.of(value);
    }

    // ========================================================================= Step1

    public List<InspectionStep1Item> findStep1NewThisWeek(Instant weekStart) {
        return jdbc.query(SQL_STEP1_NEW_THIS_WEEK, (rs, n) -> new InspectionStep1Item(
                (UUID) rs.getObject("knowledge_id"),
                rs.getString("content"),
                readTags(rs.getString("tags")),
                rs.getString("priority"),
                rs.getTimestamp("created_at").toInstant()
        ), Timestamp.from(weekStart));
    }

    // ========================================================================= Step2

    public List<InspectionStep2Pair> findStep2Pairs(Instant weekStart) {
        Timestamp ts = Timestamp.from(weekStart);
        return jdbc.query(SQL_STEP2_PAIRS, (rs, n) -> {
            List<String> aTags = readTags(rs.getString("from_tags"));
            List<String> bTags = readTags(rs.getString("to_tags"));
            List<String> common = intersect(aTags, bTags);
            return new InspectionStep2Pair(
                    (UUID) rs.getObject("from_id"),
                    rs.getString("from_content"),
                    (UUID) rs.getObject("to_id"),
                    rs.getString("to_content"),
                    common,
                    false // 已在 SQL 侧过滤掉已关联对，这里恒为 false
            );
        }, ts, ts);
    }

    // ========================================================================= Step3

    public List<InspectionStep3Item> findStep3Orphans() {
        return jdbc.query(SQL_STEP3_ORPHANS, (rs, n) -> {
            List<String> tags = readTags(rs.getString("tags"));
            String reason = tags.isEmpty()
                    ? InspectionStep3Item.REASON_NO_TAGS
                    : InspectionStep3Item.REASON_NO_LINKS;
            return new InspectionStep3Item(
                    (UUID) rs.getObject("knowledge_id"),
                    rs.getString("content"),
                    tags,
                    rs.getString("priority"),
                    rs.getInt("link_count"),
                    reason
            );
        });
    }

    // ========================================================================= Step4

    public InspectionStep4Summary findStep4Summary(Instant weekStart) {
        StatsRow core = jdbc.queryForObject(SQL_STEP4_STATS, (rs, n) -> new StatsRow(
                rs.getLong("active_count"),
                rs.getLong("archived_count"),
                rs.getLong("link_count"),
                rs.getLong("orphan_count")
        ));
        if (core == null) {
            throw new IllegalStateException("knowledge_network_stats 单行表 id=1 缺失");
        }
        Timestamp ts = Timestamp.from(weekStart);
        Long weekNew = jdbc.queryForObject(SQL_STEP4_WEEK_NEW_COUNT, Long.class, ts);
        Long weekNewLinks = jdbc.queryForObject(SQL_STEP4_WEEK_NEW_LINK_COUNT, Long.class, ts);
        return new InspectionStep4Summary(
                core.activeCount,
                core.archivedCount,
                core.linkCount,
                core.orphanCount,
                weekNew == null ? 0L : weekNew,
                weekNewLinks == null ? 0L : weekNewLinks
        );
    }

    /** 组装 {@link InspectionStatusView}：当前周 + 基于 last_inspection_at 的 isCompleted 判定。 */
    public InspectionStatusView readStatus(java.time.LocalDate currentWeekOf, Instant currentWeekStart) {
        Optional<Instant> last = readLastInspectionAt();
        boolean completed = last.isPresent() && !last.get().isBefore(currentWeekStart);
        return new InspectionStatusView(currentWeekOf, completed, last.orElse(null));
    }

    // ========================================================================= 私有工具

    private record StatsRow(
            long activeCount,
            long archivedCount,
            long linkCount,
            long orphanCount
    ) {}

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

    private static List<String> intersect(List<String> a, List<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return List.of();
        }
        List<String> out = new java.util.ArrayList<>();
        java.util.Set<String> bSet = new java.util.HashSet<>(b);
        for (String t : a) {
            if (bSet.contains(t) && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

}
