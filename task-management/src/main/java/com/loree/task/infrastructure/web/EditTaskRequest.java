package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * {@code PUT /api/v1/tasks/{taskId}} 请求体（对齐 API 接口设计文档 §S2.3）。
 *
 * <p>所有字段可选；{@code null} = 该字段不更新（{@code Partial<CreateTaskBody>} 语义）。
 *
 * <h3>校验规则</h3>
 * <ul>
 *   <li>{@code title} —— 非 {@code null} 时长度 [1, 500]；空白由聚合
 *       {@code TaskTitle.of} 拦截</li>
 *   <li>{@code estimatedMinutes} —— 非 {@code null} 时 [1, 120]</li>
 *   <li>{@code acceptanceCriteria} —— 非 {@code null} 时长度 [1, 1000]</li>
 *   <li>{@code subModule} —— ≤ 200；空白会被聚合规整为 {@code null}（清空）</li>
 *   <li>{@code dueAt} —— 非 {@code null} 时 Handler 校验 {@code > now}，否则
 *       40002</li>
 * </ul>
 *
 * <p>注意：删除字段（如清空 {@code dueAt}）不在本 PUT 范围内；当前 {@code null}
 * 一律解释为「不更新」。如需「清空」语义，后续可加 {@code clearDueAt: true} 等
 * 显式 sentinel 字段，避免 {@code null} 二义性。
 */
public record EditTaskRequest(

        @Size(min = 1, max = 500, message = "任务标题长度需在 1~500 字符之间")
        String title,

        @Min(value = 1, message = "预估时长不可小于 1 分钟")
        @Max(value = 120, message = "预估时长不可超过 120 分钟")
        Integer estimatedMinutes,

        @Size(min = 1, max = 1000, message = "验收标准长度需在 1~1000 字符之间")
        String acceptanceCriteria,

        @Size(max = 200, message = "子模块长度不可超过 200 字符")
        String subModule,

        Instant dueAt
) {
}
