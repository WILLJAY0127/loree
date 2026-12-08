package com.loree.mvp.source;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
public class SourceIndexRepository {

    private final JdbcTemplate jdbc;

    public SourceIndexRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, String> findHashes(long repositoryId) {
        return jdbc.query(
                        """
                        SELECT path, content_hash
                        FROM source_index
                        WHERE repository_id = ? AND content_hash IS NOT NULL
                        """,
                        (rs, rowNum) -> Map.entry(rs.getString("path"), rs.getString("content_hash")),
                        repositoryId)
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a));
    }

    public void upsert(long repositoryId, String path, String title, String frontmatterJson,
                       String tags, String excerpt, String contentHash, long sizeBytes) {
        jdbc.update("""
                INSERT INTO source_index
                    (repository_id, path, title, frontmatter_json, tags, excerpt, content_hash, size_bytes, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())
                ON CONFLICT (repository_id, path) DO UPDATE
                SET title            = EXCLUDED.title,
                    frontmatter_json = EXCLUDED.frontmatter_json,
                    tags             = EXCLUDED.tags,
                    excerpt          = EXCLUDED.excerpt,
                    content_hash     = EXCLUDED.content_hash,
                    size_bytes       = EXCLUDED.size_bytes,
                    updated_at       = now()
                """, repositoryId, path, title, frontmatterJson, tags, excerpt, contentHash, sizeBytes);
    }

    public void deleteByPaths(long repositoryId, List<String> paths) {
        if (paths.isEmpty()) {
            return;
        }
        jdbc.batchUpdate(
                "DELETE FROM source_index WHERE repository_id = ? AND path = ?",
                paths.stream().map(path -> new Object[]{repositoryId, path}).toList());
    }

    public List<SourceHit> search(long repositoryId, String pathPrefix, String query, int limit) {
        String escapedQuery = escapeLike(query);
        String pathPattern = (pathPrefix == null || pathPrefix.isBlank())
                ? "%"
                : escapeLike(pathPrefix) + "%";
        String keyword = "%" + escapedQuery + "%";
        return jdbc.query("""
                SELECT id, path, title, excerpt, tags
                FROM source_index
                WHERE repository_id = ?
                  AND path LIKE ? ESCAPE '\\'
                  AND (title ILIKE ? ESCAPE '\\'
                       OR path ILIKE ? ESCAPE '\\'
                       OR excerpt ILIKE ? ESCAPE '\\')
                ORDER BY path
                LIMIT ?
                """, ROW_MAPPER, repositoryId, pathPattern, keyword, keyword, keyword, limit);
    }

    private static String escapeLike(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static final RowMapper<SourceHit> ROW_MAPPER = (rs, rowNum) -> new SourceHit(
            rs.getLong("id"),
            rs.getString("path"),
            rs.getString("title"),
            rs.getString("excerpt"),
            rs.getString("tags"));
}
