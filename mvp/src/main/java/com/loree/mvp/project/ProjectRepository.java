package com.loree.mvp.project;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class ProjectRepository {

    private static final String SELECT_BASE = """
            SELECT p.id, p.name, p.goal, p.repository_id, p.source_root,
                   p.enable_review, p.enable_report, p.enable_portfolio,
                   p.status, p.created_at, p.updated_at,
                   COALESCE(t.open_tasks, 0)     AS open_tasks,
                   o.last_outcome_at             AS last_outcome_at,
                   COALESCE(r.due_reviews, 0)    AS due_reviews
            FROM project p
            LEFT JOIN LATERAL (
                SELECT count(*) AS open_tasks
                FROM task t
                WHERE t.project_id = p.id AND t.deleted_at IS NULL AND t.status <> 'DONE'
            ) t ON TRUE
            LEFT JOIN LATERAL (
                SELECT max(o.created_at) AS last_outcome_at
                FROM outcome o
                WHERE o.project_id = p.id
            ) o ON TRUE
            LEFT JOIN LATERAL (
                SELECT count(*) AS due_reviews
                FROM review_node n
                WHERE n.project_id = p.id AND n.state <> 'PAUSED' AND n.next_due_at <= CURRENT_DATE
            ) r ON TRUE
            """;

    private final JdbcTemplate jdbc;

    public ProjectRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Project> findAll(boolean includeArchived) {
        String sql = SELECT_BASE
                + (includeArchived ? "" : " WHERE p.status <> 'ARCHIVED'")
                + " ORDER BY p.created_at DESC";
        return jdbc.query(sql, projectRowMapper());
    }

    public Optional<Project> findById(long id) {
        return jdbc.query(SELECT_BASE + " WHERE p.id = ?", projectRowMapper(), id).stream().findFirst();
    }

    public long insert(ProjectInput input, boolean review, boolean report, boolean portfolio) {
        String sql = """
                INSERT INTO project (name, goal, repository_id, source_root,
                                     enable_review, enable_report, enable_portfolio)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """;
        Long id = jdbc.queryForObject(sql, Long.class,
                input.name().trim(),
                input.goal(),
                input.repositoryId(),
                normalizePath(input.sourceRoot()),
                review,
                report,
                portfolio);
        if (id == null) {
            throw new IllegalStateException("创建项目失败：未返回主键");
        }
        return id;
    }

    public boolean update(long id, ProjectInput input) {
        String sql = """
                UPDATE project
                SET name             = ?,
                    goal             = ?,
                    repository_id    = ?,
                    source_root      = ?,
                    enable_review    = COALESCE(?, enable_review),
                    enable_report    = COALESCE(?, enable_report),
                    enable_portfolio = COALESCE(?, enable_portfolio),
                    updated_at       = now()
                WHERE id = ?
                """;
        int rows = jdbc.update(sql,
                input.name().trim(),
                input.goal(),
                input.repositoryId(),
                normalizePath(input.sourceRoot()),
                input.enableReview(),
                input.enableReport(),
                input.enablePortfolio(),
                id);
        return rows > 0;
    }

    public boolean updateStatus(long id, String status) {
        return jdbc.update("UPDATE project SET status = ?, updated_at = now() WHERE id = ?", status, id) > 0;
    }

    private static String normalizePath(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().replace('\\', '/');
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized.isEmpty() ? null : normalized;
    }

    private static RowMapper<Project> projectRowMapper() {
        return (rs, rowNum) -> new Project(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("goal"),
                getLong(rs, "repository_id"),
                rs.getString("source_root"),
                rs.getBoolean("enable_review"),
                rs.getBoolean("enable_report"),
                rs.getBoolean("enable_portfolio"),
                rs.getString("status"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"),
                rs.getLong("open_tasks"),
                instant(rs, "last_outcome_at"),
                rs.getLong("due_reviews"));
    }

    private static Long getLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
