package com.loree.task.infrastructure.port;

import com.loree.task.application.port.TaskExistenceChecker;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * {@link TaskExistenceChecker} 的读模型驱动实现（M2.2 起启用，替换 M2.1 的 Noop 占位）。
 *
 * <p>直接查询 {@code task_board_view}：M2.2 阶段任务无"删除"概念（只会推进到 DONE），
 * 所以行存在 == 该项目下仍有活跃任务，不必额外按 status 过滤。未来若引入 Task 软删除，
 * 再在此处追加 {@code status <> 'ARCHIVED'} 类的条件。
 *
 * <p>使用 {@code EXISTS} 短路查询避免全表扫描；{@code idx_task_board_project} 索引
 * 支撑该断言（Commit 1+2 的 V5 迁移已建立）。
 */
@Component
public class JdbcTaskExistenceChecker implements TaskExistenceChecker {

    private static final String SQL_EXISTS = """
            SELECT EXISTS(SELECT 1 FROM task_board_view WHERE project_id = ?)
            """;

    private final JdbcTemplate jdbc;

    public JdbcTaskExistenceChecker(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean hasTasksForProject(UUID projectId) {
        Boolean result = jdbc.queryForObject(SQL_EXISTS, Boolean.class, projectId);
        return Boolean.TRUE.equals(result);
    }
}
