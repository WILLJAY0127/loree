package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/v1/projects/{projectId}/name} 请求体。
 *
 * <p>重命名操作：{@code name} 必填，不允许将项目名清空。
 */
public record UpdateProjectNameRequest(

        @NotBlank(message = "项目名称不可为空白")
        @Size(max = 200, message = "项目名称长度不可超过 200 字符")
        String name
) {
}
