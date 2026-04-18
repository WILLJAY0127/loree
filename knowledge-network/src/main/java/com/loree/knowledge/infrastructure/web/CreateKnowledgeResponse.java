package com.loree.knowledge.infrastructure.web;

import java.util.UUID;

/**
 * {@code POST /api/v1/knowledge} 201 响应体（外层 {@code ApiResponse.data}）。
 *
 * <p>仅暴露新建的 {@code knowledgeId}，Location 头单独指向
 * {@code /api/v1/knowledge/{id}} 详情端点。
 */
public record CreateKnowledgeResponse(UUID knowledgeId) {
}
