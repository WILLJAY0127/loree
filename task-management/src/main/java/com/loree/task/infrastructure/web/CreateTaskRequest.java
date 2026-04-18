package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * {@code POST /api/v1/projects/{projectId}/tasks} 请求体。
 *
 * <p>字段校验优先走 Jakarta Validation（REST 边界拦截非法输入），
 * 内层值对象（{@code TaskTitle} / {@code EstimatedDuration} / {@code AcceptanceCriteria}）
 * 构造器做深防御再兜一层。
 *
 * <h3>校验规则（对齐 API 接口设计文档 §S3）</h3>
 * <ul>
 *   <li>{@code title} —— 必填、非空白、≤ 500 字符</li>
 *   <li>{@code estimatedMinutes} —— 必填、[1, 120]</li>
 *   <li>{@code acceptanceCriteria} —— 必填、非空白、≤ 1000 字符</li>
 *   <li>{@code subModule} —— 可选、≤ 200 字符；{@code null} 或空白表示"未设置"</li>
 *   <li>{@code dueAt} —— 可选；非 {@code null} 时必须严格晚于 now
 *       （该约束在 Handler 中执行，并非 Jakarta Validation 能干净表达）</li>
 * </ul>
 */
public record CreateTaskRequest(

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
