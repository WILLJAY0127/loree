package com.loree.task.infrastructure.projection;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/**
 * {@code project_view} 读模型的 JDBC 访问适配器。
 *
 * <p>职责仅限于把 Projector 的事件映射翻译成 SQL，不做领域逻辑。所有方法返回
 * 受影响行数供上游判断幂等 / 陈旧事件场景（例如 UPDATE 命中 0 行 → 行不存在）。
 *
 * <h3>Created 的幂等插入</h3>
 * 使用 {@code ON CONFLICT (project_id) DO NOTHING}：若同一 ProjectCreated 事件
 * 被意外重放（进程崩溃重启后 Modulith 补投），二次 INSERT 直接丢弃，不会抛唯一约束冲突。
 *
 * <h3>updated_at 刷新</h3>
 * 每次字段变更都把 updated_at 设为事件的 occurredAt，便于列表按最近活跃排序
 * （{@code idx_project_view_updated_at DESC} 支撑）。
 */
@Repository
public class ProjectViewRepository {

    private static final String SQL_INSERT = """
            INSERT INTO project_view
                (project_id, name, goal, period, task_count, done_count, created_at, updated_at)
            VALUES (?, ?, ?, ?, 0, 0, ?, ?)
            ON CONFLICT (project_id) DO NOTHING
            """;

    private static final String SQL_UPDATE_NAME = """
            UPDATE project_view SET name = ?, updated_at = ?
            WHERE project_id = ?
            """;

    private static final String SQL_UPDATE_GOAL = """
            UPDATE project_view SET goal = ?, updated_at = ?
            WHERE project_id = ?
            """;

    private static final String SQL_UPDATE_PERIOD = """
            UPDATE project_view SET period = ?, updated_at = ?
            WHERE project_id = ?
            """;

    private static final String SQL_DELETE = """
            DELETE FROM project_view WHERE project_id = ?
            """;

    private static final String SQL_COUNT_ALL = """
            SELECT COUNT(*) FROM project_view
            """;

    private final JdbcTemplate jdbc;

    public ProjectViewRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int insert(UUID projectId,
                      String name,
                      String goal,
                      String period,
                      Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_INSERT, projectId, name, goal, period, ts, ts);
    }

    public int updateName(UUID projectId, String newName, Instant occurredAt) {
        return jdbc.update(SQL_UPDATE_NAME, newName, Timestamp.from(occurredAt), projectId);
    }

    public int updateGoal(UUID projectId, String newGoal, Instant occurredAt) {
        return jdbc.update(SQL_UPDATE_GOAL, newGoal, Timestamp.from(occurredAt), projectId);
    }

    public int updatePeriod(UUID projectId, String newPeriod, Instant occurredAt) {
        return jdbc.update(SQL_UPDATE_PERIOD, newPeriod, Timestamp.from(occurredAt), projectId);
    }

    public int delete(UUID projectId) {
        return jdbc.update(SQL_DELETE, projectId);
    }

    /**
     * 当前活跃项目总数。供命令处理器做"项目数量 ≤ 上限"跨聚合约束校验使用。
     *
     * <p>因为 Deleted 事件会把对应行从 project_view 移除，所以 COUNT(*) 直接代表
     * "活跃（未删除）项目数"，无需再加 WHERE 条件。
     */
    public int countAll() {
        Integer count = jdbc.queryForObject(SQL_COUNT_ALL, Integer.class);
        return count == null ? 0 : count;
    }
}
