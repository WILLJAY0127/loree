package com.loree.task.application.query;

import java.time.Instant;
import java.util.UUID;

/**
 * 任务详情查询 DTO。
 *
 * <p>相比 {@link TaskBoardView} 多出三条字段：
 * <ul>
 *   <li>{@code acceptanceCriteria} —— 验收标准全文</li>
 *   <li>{@code rejectReason} —— 最近一次驳回原因（可为 {@code null}）</li>
 *   <li>{@code knowledgeCount} —— 关联知识点数，由 M3 Deposit BC 投影维护；
 *       M2.2 阶段恒为 0</li>
 * </ul>
 *
 * <p>字段类型约定与 {@link TaskBoardView} 保持一致（全原始类型、status 用 String）。
 */
public record TaskDetailView(
        UUID taskId,
        UUID projectId,
        String projectName,
        String title,
        String status,
        int estimatedMinutes,
        String acceptanceCriteria,
        String rejectReason,
        String subModule,
        Instant dueAt,
        int knowledgeCount,
        Instant createdAt,
        Instant updatedAt
) {
}
