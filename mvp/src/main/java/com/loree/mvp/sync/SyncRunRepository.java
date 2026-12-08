package com.loree.mvp.sync;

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
public class SyncRunRepository {

    private final JdbcTemplate jdbc;

    public SyncRunRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long start(long repositoryId) {
        Long id = jdbc.queryForObject(
                "INSERT INTO sync_run (repository_id, status) VALUES (?, 'RUNNING') RETURNING id",
                Long.class, repositoryId);
        if (id == null) {
            throw new IllegalStateException("创建同步记录失败");
        }
        return id;
    }

    public void finish(long runId, String status, String commitHash,
                       int added, int updated, int deleted, String error) {
        jdbc.update("""
                UPDATE sync_run
                SET finished_at = now(),
                    status = ?,
                    commit_hash = ?,
                    added = ?,
                    updated = ?,
                    deleted = ?,
                    error = ?
                WHERE id = ?
                """, status, commitHash, added, updated, deleted, error, runId);
    }

    public Optional<SyncRun> findById(long id) {
        return jdbc.query("SELECT * FROM sync_run WHERE id = ?", rowMapper(), id).stream().findFirst();
    }

    public List<SyncRun> findRecent(long repositoryId, int limit) {
        return jdbc.query("""
                SELECT * FROM sync_run
                WHERE repository_id = ?
                ORDER BY started_at DESC
                LIMIT ?
                """, rowMapper(), repositoryId, limit);
    }

    private static RowMapper<SyncRun> rowMapper() {
        return (rs, rowNum) -> new SyncRun(
                rs.getLong("id"),
                rs.getLong("repository_id"),
                instant(rs, "started_at"),
                instant(rs, "finished_at"),
                rs.getString("status"),
                rs.getString("commit_hash"),
                rs.getInt("added"),
                rs.getInt("updated"),
                rs.getInt("deleted"),
                rs.getString("error"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
