package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * {@code POST /api/v1/tasks} 请求体（spec 对齐版本，projectId 移到 body）。
 *
 * <p>与遗留 {@link CreateTaskRequest} 区别仅在于：本类显式要求 {@code projectId}
 * 字段，对齐 API 接口设计文档 §S2.3。命名带 {@code V2} 后缀以保留向后兼容路径
 * {@code POST /api/v1/projects/{projectId}/tasks} 的请求体不变。
 *
 * <h3>校验规则</h3>
 * <ul>
 *   <li>{@code projectId} —— 必填；存在性由 {@code CreateTaskCommandHandler} 校验</li>
 *   <li>其余字段与 {@link CreateTaskRequest} 完全一致</li>
 * </ul>
 */
public record CreateTaskV2Request(

        @NotNull(message = "projectId 不可为 null")
        UUID projectId,

        @NotBlank(message = "任务标题不可为空白")
        @Size(max = 500, message = "任务标题长度不可超过 500 字符")
        String title,

        @NotNull(message = "预估时长不可为空")
        @Min(value = 1, message = "预估时长不可小于 1 分钟")
        @Max(value = 120, message = "预估时长不可超过 120 分钟")
        Integer estimatedMinutes,

        @NotBlank(message = "验收标准不可为空白")
        @Size(max = 1000, message = "验收标准长度不可超过 1000 字符")
        String acceptanceCriteria,

        @Size(max = 200, message = "子模块长度不可超过 200 字符")
        String subModule,

        Instant dueAt
) {
}
