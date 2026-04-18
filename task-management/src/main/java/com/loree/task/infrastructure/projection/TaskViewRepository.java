package com.loree.task.infrastructure.projection;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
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
}
