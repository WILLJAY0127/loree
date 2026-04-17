package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/v1/projects/{projectId}/goal} 请求体。
 *
 * <p>{@code goal} 可选：传 {@code null} / 空白字符串即表示"清空目标"。
 * 命令处理器调用 {@code ProjectGoal.ofNullable} 把空白规整为 {@code null}。
 */
public record UpdateProjectGoalRequest(

        @Size(max = 500, message = "项目目标长度不可超过 500 字符")
        String goal
) {
}
