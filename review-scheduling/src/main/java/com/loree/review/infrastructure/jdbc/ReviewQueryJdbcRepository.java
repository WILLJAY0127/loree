package com.loree.review.infrastructure.jdbc;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loree.review.application.query.ReviewHistoryItemView;
import com.loree.review.application.query.ReviewHistoryPageView;
import com.loree.review.application.query.TodayReviewItemView;
import com.loree.review.application.query.TodayReviewListView;
import com.loree.review.domain.schedule.Mastery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * M3 动态查询：今日复习列表 + 复习历史分页。
 */
@Repository
public class ReviewQueryJdbcRepository {

    private static final String POOL_FROM = """
            FROM review_schedule_view r
            JOIN knowledge_list_view k ON k.knowledge_id = r.knowledge_id
           WHERE r.status = 'ACTIVE'
             AND k.is_archived = FALSE
             AND (
                   (r.next_review_date <= ?
                    AND (r.last_completed_at IS NULL
                         OR ((r.last_completed_at AT TIME ZONE 'UTC')::date) < ?))
                OR (((r.last_completed_at AT TIME ZONE 'UTC')::date) = ?)
                 )
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public ReviewQueryJdbcRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public TodayReviewListView findTodayReviewList(LocalDate today) {
        Date td = Date.valueOf(today);

        Long total = jdbc.queryForObject("SELECT COUNT(*) " + POOL_FROM, Long.class, td, td, td);
        long totalCount = total == null ? 0L : total;

        Long completed = jdbc.queryForObject(
                "SELECT COUNT(*) " + POOL_FROM
                        + " AND (((r.last_completed_at AT TIME ZONE 'UTC')::date) = ?)",
                Long.class, td, td, td, td);
        long completedCount = completed == null ? 0L : completed;

        String listSql = """
                SELECT r.knowledge_id,
                       k.project_name,
                       k.content,
                       k.tags::text AS tags_json,
                       k.priority AS knowledge_priority,
                       r.total_completions,
                       r.last_completed_at,
                       (SELECT h.mastery FROM review_history_view h
                         WHERE h.knowledge_id = r.knowledge_id
                           AND ((h.completed_at AT TIME ZONE 'UTC')::date) = ?
                         ORDER BY h.completed_at DESC LIMIT 1) AS last_mastery
                """
                + POOL_FROM
                + """
                 ORDER BY
                       CASE WHEN ((r.last_completed_at AT TIME ZONE 'UTC')::date) = ? THEN 1 ELSE 0 END,
                       CASE r.schedule_priority WHEN 'P1' THEN 1 WHEN 'P2' THEN 2 ELSE 3 END,
                       r.next_review_date,
                       r.knowledge_id
                 LIMIT 10
                """;

        List<TodayReviewItemView> items = jdbc.query(listSql,
                (rs, row) -> mapTodayRow(rs, today),
                td,
                td, td, td,
                td);

        return new TodayReviewListView(today, totalCount, completedCount, items);
    }

    private TodayReviewItemView mapTodayRow(ResultSet rs, LocalDate today) throws SQLException {
        UUID knowledgeId = (UUID) rs.getObject("knowledge_id");
        Timestamp lastTs = rs.getTimestamp("last_completed_at");
        boolean completedToday = lastTs != null
                && LocalDate.ofInstant(lastTs.toInstant(), ZoneOffset.UTC).equals(today);
        int totalCompletions = rs.getInt("total_completions");
        int round = completedToday ? totalCompletions : totalCompletions + 1;
        String masteryLabel = null;
        Instant completedAt = null;
        if (completedToday) {
            String raw = rs.getString("last_mastery");
            if (raw != null) {
                masteryLabel = Mastery.valueOf(raw).apiLabel();
            }
            if (lastTs != null) {
                completedAt = lastTs.toInstant();
            }
        }
        return new TodayReviewItemView(
                knowledgeId,
                knowledgeId,
                rs.getString("project_name"),
                rs.getString("content"),
                readTags(rs.getString("tags_json")),
                rs.getString("knowledge_priority"),
                round,
                completedToday,
                masteryLabel,
                completedAt
        );
    }

    private List<String> readTags(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    public ReviewHistoryPageView findHistory(UUID knowledgeId,
                                              LocalDate startDate,
                                              LocalDate endDate,
                                              int page,
                                              int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (knowledgeId != null) {
            where.append(" AND knowledge_id = ?");
            params.add(knowledgeId);
        }
        if (startDate != null) {
            where.append(" AND ((completed_at AT TIME ZONE 'UTC')::date) >= ?");
            params.add(Date.valueOf(startDate));
        }
        if (endDate != null) {
            where.append(" AND ((completed_at AT TIME ZONE 'UTC')::date) <= ?");
            params.add(Date.valueOf(endDate));
        }

        String countSql = "SELECT COUNT(*) FROM review_history_view" + where;
        Long total = jdbc.queryForObject(countSql, Long.class, params.toArray());
        long totalElements = total == null ? 0L : total;

        if (totalElements == 0) {
            return ReviewHistoryPageView.of(List.of(), page, size, 0L);
        }

        // priority_before 来自全量历史的窗口函数（按 knowledge_id 分区、按 completed_at 升序），
        // 同 knowledge_id 的最早一条 priority_before 为 null（首次复习无前序）。
        // 子查询里先算窗口，再外层再做过滤+分页，确保过滤不会让 LAG 错位。
        String listSql = """
                SELECT record_id, knowledge_id, scheduled_date, completed_at, mastery, note,
                       total_completions_after AS round_after,
                       priority_before,
                       schedule_priority_after AS priority_after
                  FROM (
                      SELECT record_id, knowledge_id, scheduled_date, completed_at, mastery, note,
                             total_completions_after, schedule_priority_after,
                             LAG(schedule_priority_after) OVER (
                                 PARTITION BY knowledge_id ORDER BY completed_at
                             ) AS priority_before
                        FROM review_history_view
                  ) AS h
                """
                + where
                + " ORDER BY completed_at DESC, record_id DESC LIMIT ? OFFSET ?";
        List<Object> listParams = new ArrayList<>(params);
        listParams.add(size);
        listParams.add((long) page * size);

        List<ReviewHistoryItemView> rows = jdbc.query(listSql, (rs, n) -> new ReviewHistoryItemView(
                (UUID) rs.getObject("record_id"),
                (UUID) rs.getObject("knowledge_id"),
                rs.getDate("scheduled_date").toLocalDate(),
                rs.getTimestamp("completed_at").toInstant(),
                Mastery.valueOf(rs.getString("mastery")).apiLabel(),
                rs.getString("note"),
                rs.getInt("round_after"),
                rs.getString("priority_before"),
                rs.getString("priority_after")
        ), listParams.toArray());

        return ReviewHistoryPageView.of(rows, page, size, totalElements);
    }
}
