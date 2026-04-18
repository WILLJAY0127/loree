package com.loree.task.infrastructure.web;

import java.util.UUID;

/**
 * {@code POST /api/v1/projects/{projectId}/tasks} 响应体。
 *
 * <p>仅回传新建 {@code taskId}；详细字段由前端按需访问
 * {@code GET /api/v1/tasks/{taskId}} 获取。
 */
public record CreateTaskResponse(UUID taskId) {
}
