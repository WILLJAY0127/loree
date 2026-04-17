package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/v1/projects/{projectId}/period} 请求体。
 *
 * <p>{@code period} 可选：传 {@code null} / 空白字符串即表示"清空周期"。
 */
public record UpdateProjectPeriodRequest(

        @Size(max = 100, message = "项目周期长度不可超过 100 字符")
        String period
) {
}
