package com.loree.mvp.repository;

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
public class RepositoryConfigRepository {

    private static final String COLUMNS = """
            id, name, url, branch, local_path, source_include, source_exclude,
            enabled, last_sync_at, last_commit, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;

    public RepositoryConfigRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<RepositoryConfig> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM repository_config ORDER BY name", rowMapper());
    }

    public Optional<RepositoryConfig> findById(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM repository_config WHERE id = ?", rowMapper(), id)
                .stream().findFirst();
    }

    public long insert(RepositoryConfigInput input, boolean enabled) {
        String sql = """
                INSERT INTO repository_config (name, url, branch, local_path, source_include, source_exclude, enabled)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """;
        Long id = jdbc.queryForObject(sql, Long.class,
                input.name().trim(),
                input.url().trim(),
                branchOrDefault(input.branch()),
                blankToNull(input.localPath()),
                blankToNull(input.sourceInclude()),
                blankToNull(input.sourceExclude()),
                enabled);
        if (id == null) {
            throw new IllegalStateException("创建仓库配置失败：未返回主键");
        }
        return id;
    }

    public boolean update(long id, RepositoryConfigInput input) {
        String sql = """
                UPDATE repository_config
                SET name           = ?,
                    url            = ?,
                    branch         = ?,
                    local_path     = ?,
                    source_include = ?,
                    source_exclude = ?,
                    enabled        = COALESCE(?, enabled),
                    updated_at     = now()
                WHERE id = ?
                """;
        int rows = jdbc.update(sql,
                input.name().trim(),
                input.url().trim(),
                branchOrDefault(input.branch()),
                blankToNull(input.localPath()),
                blankToNull(input.sourceInclude()),
                blankToNull(input.sourceExclude()),
                input.enabled(),
                id);
        return rows > 0;
    }

    public boolean updateSyncResult(long id, String commit, Instant syncedAt) {
        return jdbc.update("""
                UPDATE repository_config
                SET last_commit = ?, last_sync_at = ?, updated_at = now()
                WHERE id = ?
                """, commit, OffsetDateTime.ofInstant(syncedAt, java.time.ZoneOffset.UTC), id) > 0;
    }

    public long countActiveProjects(long repositoryId) {
        Long count = jdbc.queryForObject(
                "SELECT count(*) FROM project WHERE repository_id = ? AND status = 'ACTIVE'",
                Long.class, repositoryId);
        return count == null ? 0 : count;
    }

    public boolean delete(long id) {
        return jdbc.update("DELETE FROM repository_config WHERE id = ?", id) > 0;
    }

    private static String branchOrDefault(String branch) {
        return branch == null || branch.isBlank() ? "main" : branch.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static RowMapper<RepositoryConfig> rowMapper() {
        return (rs, rowNum) -> new RepositoryConfig(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("url"),
                rs.getString("branch"),
                rs.getString("local_path"),
                rs.getString("source_include"),
                rs.getString("source_exclude"),
                rs.getBoolean("enabled"),
                instant(rs, "last_sync_at"),
                rs.getString("last_commit"),
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
