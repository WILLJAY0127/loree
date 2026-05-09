package com.loree.review.application.query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 复习历史一条记录视图（{@code GET /api/v1/reviews/history}）。
 *
 * <h3>字段</h3>
 * <ul>
 *   <li>{@code recordId} —— 历史记录 UUID（投影侧 {@code review_history_view.record_id}）</li>
 *   <li>{@code knowledgeId} —— 关联知识点 ID</li>
 *   <li>{@code scheduledDate} —— 该次复习的「应复习日」</li>
 *   <li>{@code completedAt} —— 实际完成时刻（UTC）</li>
 *   <li>{@code mastery} —— 掌握度中文标签（会 / 模糊 / 不会）</li>
 *   <li>{@code note} —— 复习备注，可空</li>
 *   <li>{@code round} —— 这一次复习是该知识点累计的第几次完成
 *       （取自 {@code total_completions_after}），与 spec §S4.2 一致</li>
 *   <li>{@code priorityBefore} —— 本次复习开始前的复习优先级；首次复习无前序记录时为 {@code null}。
 *       由 SQL 层 {@code LAG(schedule_priority_after) OVER (PARTITION BY knowledge_id ORDER BY completed_at)}
 *       推算，避免污染领域事件 schema</li>
 *   <li>{@code priorityAfter} —— 本次复习作答后的复习优先级（取自 {@code schedule_priority_after}）</li>
 * </ul>
 *
 * <p>字段声明顺序与 API 接口设计文档 §S4.2 示例 JSON 顺序一致，
 * 便于阅读 Jackson 默认序列化结果。
 */
public record ReviewHistoryItemView(
        UUID recordId,
        UUID knowledgeId,
        LocalDate scheduledDate,
        Instant completedAt,
        String mastery,
        String note,
        int round,
        String priorityBefore,
        String priorityAfter
) {
}
