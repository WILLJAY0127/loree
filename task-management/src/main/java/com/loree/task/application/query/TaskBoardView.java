package com.loree.task.application.query;

import java.time.Instant;
import java.util.UUID;

/**
 * 任务看板条目查询 DTO（对齐 API 接口设计文档 §S2.4 GET /api/v1/tasks 响应字段集）。
 *
 * <h3>字段集合调整说明</h3>
 * <p>spec 列表响应包含 {@code acceptanceCriteria} / {@code rejectReason}，本 DTO 据此
 * 加入。{@code subModule} / {@code dueAt} 不在 spec 列表字段集内（仅详情有），故从
 * 列表 DTO 移除——避免向前端额外传输看板用不到的字段，也避免误用。需要这两个字段时
 * 走 {@link TaskDetailView}（{@code GET /api/v1/tasks/{taskId}}）。
 *
 * <h3>设计权衡</h3>
 * <ul>
 *   <li>字段全部为原始类型，不嵌套 {@code TaskId} / {@code TaskTitle} 等值对象，
 *       理由同 {@link ProjectView}（避免 Jackson 嵌套序列化 + 查询侧解耦聚合）</li>
 *   <li>{@code status} 用 {@link String}，与 DB 列 {@code VARCHAR(50)} 对齐</li>
 *   <li>{@code rejectReason} 仅在 REJECTED 态非 null；其它状态可能因历史驳回保留旧值</li>
 * </ul>
 */
public record TaskBoardView(
        UUID taskId,
        UUID projectId,
        String projectName,
        String title,
        String status,
        int estimatedMinutes,
        String acceptanceCriteria,
        String rejectReason,
        boolean isCarriedOver,
        Instant createdAt,
        Instant updatedAt
) {
}
