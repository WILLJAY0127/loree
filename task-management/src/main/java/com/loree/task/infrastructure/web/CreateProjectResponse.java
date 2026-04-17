package com.loree.task.infrastructure.web;

import java.util.UUID;

/**
 * {@code POST /api/v1/projects} 成功响应体（{@code data} 字段）。
 *
 * <p>最小回传：仅项目 ID。前端拿到后可立即发起 {@code GET /api/v1/projects/{id}}
 * 获取完整视图，或由前端自行拼装卡片显示。
 */
public record CreateProjectResponse(UUID projectId) {
}
