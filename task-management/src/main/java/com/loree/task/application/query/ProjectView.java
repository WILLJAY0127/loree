package com.loree.task.application.query;

import java.time.Instant;
import java.util.UUID;

/**
 * 项目卡片查询 DTO。
 *
 * <h3>设计权衡</h3>
 * 字段全部为原始类型（UUID / String / int / Instant），不嵌套 {@code ProjectId} /
 * {@code ProjectName} 等值对象：
 * <ul>
 *   <li>避免 record VO 默认 Jackson 序列化生成 {@code {"value": "..."}} 嵌套</li>
 *   <li>查询侧 DTO 与聚合字段解耦：后期增字段不强制动聚合</li>
 *   <li>goal / period 可为 {@code null} 表达"未设置"；Controller 序列化时按
 *       JacksonConfig 全局策略 {@code Include.NON_NULL} 直接省略键</li>
 * </ul>
 *
 * <p>{@code taskCount} / {@code doneCount} 在 M2.1 阶段始终为 0，等 M2.2 Task 事件
 * 接入读模型后由任务投影维护。
 */
public record ProjectView(
        UUID projectId,
        String name,
        String goal,
        String period,
        int taskCount,
        int doneCount,
        Instant createdAt,
        Instant updatedAt
) {
}
