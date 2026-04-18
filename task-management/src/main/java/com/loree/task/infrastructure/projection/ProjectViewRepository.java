package com.loree.task.infrastructure.projection;

import com.loree.task.application.query.ProjectView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

    private static final String SQL_FIND_NAME_BY_ID = """
            SELECT name FROM project_view WHERE project_id = ?
            """;

    private static final String SQL_INCREMENT_TASK_COUNT = """
            UPDATE project_view
               SET task_count = task_count + 1,
                   updated_at = ?
             WHERE project_id = ?
            """;

    private static final String SQL_INCREMENT_DONE_COUNT = """
            UPDATE project_view
               SET done_count = done_count + 1,
                   updated_at = ?
             WHERE project_id = ?
            """;

    private static final String SQL_SELECT_COLUMNS = """
            project_id, name, goal, period, task_count, done_count, created_at, updated_at
            """;

    private static final String SQL_FIND_ALL = """
            SELECT %s FROM project_view ORDER BY updated_at DESC
            """.formatted(SQL_SELECT_COLUMNS);

    private static final String SQL_FIND_BY_ID = """
            SELECT %s FROM project_view WHERE project_id = ?
            """.formatted(SQL_SELECT_COLUMNS);

    /**
     * project_view 行到 {@link ProjectView} DTO 的映射；所有字段均非 null（goal / period
     * 可能是 SQL NULL，JDBC 返回 Java null），{@code getInt} 对 NOT NULL DEFAULT 0 的
     * count 列安全。
     */
    private static final RowMapper<ProjectView> ROW_MAPPER = (rs, rowNum) -> new ProjectView(
            (UUID) rs.getObject("project_id"),
            rs.getString("name"),
            rs.getString("goal"),
            rs.getString("period"),
            rs.getInt("task_count"),
            rs.getInt("done_count"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant()
    );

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

    /**
     * 按 ID 只取项目名，供 Task 聚合事件投影时冗余写入 task_board_view / task_detail_view
     * 的 project_name 列使用。不存在返回 {@link Optional#empty()}，由上游决定跳过或告警。
     */
    public Optional<String> findProjectName(UUID projectId) {
        List<String> names = jdbc.query(
                SQL_FIND_NAME_BY_ID,
                (rs, n) -> rs.getString("name"),
                projectId);
        return names.isEmpty() ? Optional.empty() : Optional.of(names.get(0));
    }

    /**
     * 把指定项目的 {@code task_count} 自增 1 并刷新 {@code updated_at}。
     * 由 {@code TaskCreated} 投影触发；行不存在时返回 0，由 Projector 记 WARN 日志。
     */
    public int incrementTaskCount(UUID projectId, Instant occurredAt) {
        return jdbc.update(SQL_INCREMENT_TASK_COUNT, Timestamp.from(occurredAt), projectId);
    }

    /**
     * 把指定项目的 {@code done_count} 自增 1 并刷新 {@code updated_at}。
     * 由 {@code TaskCompleted} 投影触发；行不存在时返回 0。
     *
     * <p>注意 {@code task_count} 不变 —— 任务完成并不会从项目里消失。
     */
    public int incrementDoneCount(UUID projectId, Instant occurredAt) {
        return jdbc.update(SQL_INCREMENT_DONE_COUNT, Timestamp.from(occurredAt), projectId);
    }

    /**
     * 返回所有活跃项目，按 updated_at 倒序（命中 idx_project_view_updated_at 索引）。
     */
    public List<ProjectView> findAll() {
        return jdbc.query(SQL_FIND_ALL, ROW_MAPPER);
    }

    /**
     * 按主键查单个项目；不存在返回 {@link Optional#empty()}，由上游决定是否抛
     * {@code ProjectNotFoundException}（保持 Repository 层无业务语义）。
     */
    public Optional<ProjectView> findById(UUID projectId) {
        List<ProjectView> rows = jdbc.query(SQL_FIND_BY_ID, ROW_MAPPER, projectId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }
}
