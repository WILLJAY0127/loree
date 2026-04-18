package com.loree.task.application.query;

import java.time.Instant;
import java.util.UUID;

/**
 * 任务看板条目查询 DTO。
 *
 * <h3>设计权衡</h3>
 * <ul>
 *   <li>字段全部为原始类型，不嵌套 {@code TaskId} / {@code TaskTitle} 等值对象，
 *       理由同 {@link ProjectView}（避免 Jackson 嵌套序列化 + 查询侧解耦聚合）</li>
 *   <li>{@code status} 用 {@link String}，与 DB 列 {@code VARCHAR(50)} 对齐，
 *       避免 Jackson 枚举序列化的大小写 / 别名风险</li>
 *   <li>看板视角不展示 {@code acceptanceCriteria} / {@code rejectReason}，
 *       这两个字段只在详情 {@link TaskDetailView} 暴露</li>
 *   <li>{@code subModule} / {@code dueAt} 可为 {@code null} —— Jackson 全局
 *       {@code Include.NON_NULL} 会省略对应键</li>
 * </ul>
 */
public record TaskBoardView(
        UUID taskId,
        UUID projectId,
        String projectName,
        String title,
        String status,
        int estimatedMinutes,
        String subModule,
        Instant dueAt,
        boolean isCarriedOver,
        Instant createdAt,
        Instant updatedAt
) {
}
