package com.loree.task.infrastructure.projection;

import com.loree.task.application.query.TaskBoardView;
import com.loree.task.application.query.TaskDetailView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code task_board_view} + {@code task_detail_view} 读模型的 JDBC 访问适配器。
 *
 * <p>两张表的 Task 快照列高度重合（仅 {@code is_carried_over} / {@code knowledge_count} 独有），
 * 共用同一个 Repository 可减少 Projector 的依赖数并把两次 INSERT 放在同一调用点，方便
 * 审阅 CQRS 链路。
 *
 * <h3>Created 的幂等插入</h3>
 * 两条 INSERT 均使用 {@code ON CONFLICT (task_id) DO NOTHING}：若同一 TaskCreated 事件
 * 被意外重放（Modulith 补投 / 进程崩溃重启），二次 INSERT 直接丢弃，不会抛唯一约束冲突。
 */
@Repository
public class TaskViewRepository {

    private static final String SQL_INSERT_BOARD = """
            INSERT INTO task_board_view
                (task_id, project_id, project_name, title, status,
                 estimated_minutes, acceptance_criteria, reject_reason,
                 sub_module, due_at, is_carried_over, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, FALSE, ?, ?)
            ON CONFLICT (task_id) DO NOTHING
            """;

    private static final String SQL_INSERT_DETAIL = """
            INSERT INTO task_detail_view
                (task_id, project_id, project_name, title, status,
                 estimated_minutes, acceptance_criteria, reject_reason,
                 sub_module, due_at, knowledge_count, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, 0, ?, ?)
            ON CONFLICT (task_id) DO NOTHING
            """;

    private static final String SQL_UPDATE_STATUS_BOARD = """
            UPDATE task_board_view SET status = ?, updated_at = ?
             WHERE task_id = ?
            """;

    private static final String SQL_UPDATE_STATUS_DETAIL = """
            UPDATE task_detail_view SET status = ?, updated_at = ?
             WHERE task_id = ?
            """;

    private static final String SQL_UPDATE_STATUS_REJECT_BOARD = """
            UPDATE task_board_view
               SET status = ?, reject_reason = ?, updated_at = ?
             WHERE task_id = ?
            """;

    private static final String SQL_UPDATE_STATUS_REJECT_DETAIL = """
            UPDATE task_detail_view
               SET status = ?, reject_reason = ?, updated_at = ?
             WHERE task_id = ?
            """;

    private static final String SQL_FIND_PROJECT_ID = """
            SELECT project_id FROM task_board_view WHERE task_id = ?
            """;

    // ---------- 编辑类单列 UPDATE（board + detail 同步） ----------

    private static final String SQL_UPDATE_TITLE_BOARD = """
            UPDATE task_board_view SET title = ?, updated_at = ? WHERE task_id = ?
            """;
    private static final String SQL_UPDATE_TITLE_DETAIL = """
            UPDATE task_detail_view SET title = ?, updated_at = ? WHERE task_id = ?
            """;

    private static final String SQL_UPDATE_DURATION_BOARD = """
            UPDATE task_board_view SET estimated_minutes = ?, updated_at = ? WHERE task_id = ?
            """;
    private static final String SQL_UPDATE_DURATION_DETAIL = """
            UPDATE task_detail_view SET estimated_minutes = ?, updated_at = ? WHERE task_id = ?
            """;

    private static final String SQL_UPDATE_CRITERIA_BOARD = """
            UPDATE task_board_view SET acceptance_criteria = ?, updated_at = ? WHERE task_id = ?
            """;
    private static final String SQL_UPDATE_CRITERIA_DETAIL = """
            UPDATE task_detail_view SET acceptance_criteria = ?, updated_at = ? WHERE task_id = ?
            """;

    private static final String SQL_UPDATE_SUB_MODULE_BOARD = """
            UPDATE task_board_view SET sub_module = ?, updated_at = ? WHERE task_id = ?
            """;
    private static final String SQL_UPDATE_SUB_MODULE_DETAIL = """
            UPDATE task_detail_view SET sub_module = ?, updated_at = ? WHERE task_id = ?
            """;

    private static final String SQL_UPDATE_DUE_AT_BOARD = """
            UPDATE task_board_view SET due_at = ?, updated_at = ? WHERE task_id = ?
            """;
    private static final String SQL_UPDATE_DUE_AT_DETAIL = """
            UPDATE task_detail_view SET due_at = ?, updated_at = ? WHERE task_id = ?
            """;

    private final JdbcTemplate jdbc;

    public TaskViewRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 插入 {@code task_board_view} 行。{@code reject_reason} 恒为 NULL（创建态不存在驳回），
     * {@code is_carried_over} 恒为 FALSE（顺延由 M3 定时任务标记）。
     */
    public int insertBoard(UUID taskId,
                           UUID projectId,
                           String projectName,
                           String title,
                           String status,
                           int estimatedMinutes,
                           String acceptanceCriteria,
                           String subModule,
                           Instant dueAt,
                           Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_INSERT_BOARD,
                taskId, projectId, projectName, title, status,
                estimatedMinutes, acceptanceCriteria,
                subModule,
                dueAt == null ? null : Timestamp.from(dueAt),
                ts, ts);
    }

    /**
     * 插入 {@code task_detail_view} 行。{@code knowledge_count} 恒为 0（知识沉淀由 M2 事件投影）。
     */
    public int insertDetail(UUID taskId,
                            UUID projectId,
                            String projectName,
                            String title,
                            String status,
                            int estimatedMinutes,
                            String acceptanceCriteria,
                            String subModule,
                            Instant dueAt,
                            Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_INSERT_DETAIL,
                taskId, projectId, projectName, title, status,
                estimatedMinutes, acceptanceCriteria,
                subModule,
                dueAt == null ? null : Timestamp.from(dueAt),
                ts, ts);
    }

    /**
     * 更新任务状态（同时刷新 {@code task_board_view} 和 {@code task_detail_view}）。
     *
     * <p>用于 {@link com.loree.task.domain.task.TaskEvent.Started} /
     * {@link com.loree.task.domain.task.TaskEvent.SubmittedForReview} /
     * {@link com.loree.task.domain.task.TaskEvent.Approved} /
     * {@link com.loree.task.domain.task.TaskEvent.Restarted} /
     * {@link com.loree.task.domain.task.TaskEvent.Completed} 事件。
     *
     * <p>{@code Restarted} 不会清空 {@code reject_reason}（保留历史痕迹），因此走本方法
     * 而非 {@link #updateStatusAndRejectReason}。
     *
     * @return 两张表各自受影响的行数总和；上游只需判断是否 &gt; 0 即可识别"命中 / 漏投"
     */
    public int updateStatus(UUID taskId, String status, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        int boardRows = jdbc.update(SQL_UPDATE_STATUS_BOARD, status, ts, taskId);
        int detailRows = jdbc.update(SQL_UPDATE_STATUS_DETAIL, status, ts, taskId);
        return boardRows + detailRows;
    }

    /**
     * 一次性把状态置为 {@code REJECTED} 并写入驳回原因；
     * 仅由 {@link com.loree.task.domain.task.TaskEvent.Rejected} 分支调用。
     */
    public int updateStatusAndRejectReason(UUID taskId,
                                           String status,
                                           String rejectReason,
                                           Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        int boardRows = jdbc.update(SQL_UPDATE_STATUS_REJECT_BOARD,
                status, rejectReason, ts, taskId);
        int detailRows = jdbc.update(SQL_UPDATE_STATUS_REJECT_DETAIL,
                status, rejectReason, ts, taskId);
        return boardRows + detailRows;
    }

    /**
     * 按 taskId 反查 project_id；{@code TaskCompleted} 事件只携带 taskId，但 done_count 要
     * 更新到 {@code project_view}，故需这条辅助查询。未来若希望彻底避免反查，可在
     * 事件 schema 里把 projectId 冗余进 Completed（但会改动既有事件格式，此处以多一次
     * 主键查询作折中）。
     */
    public Optional<UUID> findProjectIdByTaskId(UUID taskId) {
        List<UUID> rows = jdbc.query(SQL_FIND_PROJECT_ID,
                (rs, n) -> (UUID) rs.getObject("project_id"),
                taskId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    // ---------- 编辑类方法：每次只刷一个业务列 + updated_at ----------

    public int updateTitle(UUID taskId, String newTitle, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_UPDATE_TITLE_BOARD, newTitle, ts, taskId)
                + jdbc.update(SQL_UPDATE_TITLE_DETAIL, newTitle, ts, taskId);
    }

    public int updateDuration(UUID taskId, int newMinutes, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_UPDATE_DURATION_BOARD, newMinutes, ts, taskId)
                + jdbc.update(SQL_UPDATE_DURATION_DETAIL, newMinutes, ts, taskId);
    }

    public int updateCriteria(UUID taskId, String newCriteria, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_UPDATE_CRITERIA_BOARD, newCriteria, ts, taskId)
                + jdbc.update(SQL_UPDATE_CRITERIA_DETAIL, newCriteria, ts, taskId);
    }

    /** 新值可为 {@code null}（清空子模块）。 */
    public int updateSubModule(UUID taskId, String newSubModule, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        return jdbc.update(SQL_UPDATE_SUB_MODULE_BOARD, newSubModule, ts, taskId)
                + jdbc.update(SQL_UPDATE_SUB_MODULE_DETAIL, newSubModule, ts, taskId);
    }

    /** 新值可为 {@code null}（清空截止时间）。 */
    public int updateDueAt(UUID taskId, Instant newDueAt, Instant occurredAt) {
        Timestamp ts = Timestamp.from(occurredAt);
        Timestamp dueTs = newDueAt == null ? null : Timestamp.from(newDueAt);
        return jdbc.update(SQL_UPDATE_DUE_AT_BOARD, dueTs, ts, taskId)
                + jdbc.update(SQL_UPDATE_DUE_AT_DETAIL, dueTs, ts, taskId);
    }

    // ---------- 查询（M2.2 Commit 8） ----------

    private static final String BOARD_COLUMNS = """
            task_id, project_id, project_name, title, status,
            estimated_minutes, sub_module, due_at, is_carried_over,
            created_at, updated_at
            """;

    private static final String SQL_FIND_BOARD_BY_PROJECT = """
            SELECT %s FROM task_board_view
             WHERE project_id = ?
             ORDER BY updated_at DESC
            """.formatted(BOARD_COLUMNS);

    private static final String SQL_FIND_BOARD_BY_PROJECT_AND_STATUS = """
            SELECT %s FROM task_board_view
             WHERE project_id = ? AND status = ?
             ORDER BY updated_at DESC
            """.formatted(BOARD_COLUMNS);

    private static final String SQL_FIND_DETAIL_BY_ID = """
            SELECT task_id, project_id, project_name, title, status,
                   estimated_minutes, acceptance_criteria, reject_reason,
                   sub_module, due_at, knowledge_count, created_at, updated_at
              FROM task_detail_view
             WHERE task_id = ?
            """;

    private static final RowMapper<TaskBoardView> BOARD_ROW_MAPPER = (rs, n) -> new TaskBoardView(
            (UUID) rs.getObject("task_id"),
            (UUID) rs.getObject("project_id"),
            rs.getString("project_name"),
            rs.getString("title"),
            rs.getString("status"),
            rs.getInt("estimated_minutes"),
            rs.getString("sub_module"),
            toInstantOrNull(rs.getTimestamp("due_at")),
            rs.getBoolean("is_carried_over"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant()
    );

    private static final RowMapper<TaskDetailView> DETAIL_ROW_MAPPER = (rs, n) -> new TaskDetailView(
            (UUID) rs.getObject("task_id"),
            (UUID) rs.getObject("project_id"),
            rs.getString("project_name"),
            rs.getString("title"),
            rs.getString("status"),
            rs.getInt("estimated_minutes"),
            rs.getString("acceptance_criteria"),
            rs.getString("reject_reason"),
            rs.getString("sub_module"),
            toInstantOrNull(rs.getTimestamp("due_at")),
            rs.getInt("knowledge_count"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant()
    );

    /** 列出项目下所有任务看板条目，按 updated_at DESC 排序。 */
    public List<TaskBoardView> findBoardByProject(UUID projectId) {
        return jdbc.query(SQL_FIND_BOARD_BY_PROJECT, BOARD_ROW_MAPPER, projectId);
    }

    /** 列出项目下指定状态的任务看板条目，按 updated_at DESC 排序。 */
    public List<TaskBoardView> findBoardByProjectAndStatus(UUID projectId, String status) {
        return jdbc.query(SQL_FIND_BOARD_BY_PROJECT_AND_STATUS, BOARD_ROW_MAPPER, projectId, status);
    }

    /** 按主键查任务详情；不存在返回 {@link Optional#empty()}，上游决定是否抛异常。 */
    public Optional<TaskDetailView> findDetailById(UUID taskId) {
        List<TaskDetailView> rows = jdbc.query(SQL_FIND_DETAIL_BY_ID, DETAIL_ROW_MAPPER, taskId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    private static Instant toInstantOrNull(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
