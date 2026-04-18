package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code POST /api/v1/tasks/{taskId}/reject} 请求体。
 *
 * <p>{@code reason} 必填；内层 {@code RejectReason} 值对象再兜一层深度校验。
 */
public record RejectTaskRequest(

        @NotBlank(message = "驳回原因不可为空白")
        @Size(max = 500, message = "驳回原因长度不可超过 500 字符")
        String reason
) {
}
