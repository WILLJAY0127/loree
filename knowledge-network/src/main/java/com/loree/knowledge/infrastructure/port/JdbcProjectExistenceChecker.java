package com.loree.knowledge.infrastructure.port;

import com.loree.knowledge.application.port.ProjectExistenceChecker;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 通过查询 {@code project_view}（M1 读模型）判断项目是否存在。
 *
 * <p>{@code project_view} 记录 M1 所有活跃项目（已删除的项目其行已被物理移除），
 * 因此 {@code EXISTS(SELECT 1 ...)} 即可高效判断存在性。
 */
@Component
public class JdbcProjectExistenceChecker implements ProjectExistenceChecker {

    private static final String SQL_EXISTS = """
            SELECT EXISTS(SELECT 1 FROM project_view WHERE project_id = ?)
            """;

    private final JdbcTemplate jdbc;

    public JdbcProjectExistenceChecker(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean exists(UUID projectId) {
        Boolean result = jdbc.queryForObject(SQL_EXISTS, Boolean.class, projectId);
        return Boolean.TRUE.equals(result);
    }
}
