package com.loree.knowledge.infrastructure.web;

import java.util.UUID;

/**
 * {@code POST /api/v1/knowledge-links} 成功响应体 data 字段
 * （对齐 API 接口设计文档 §S3.2 / §S1.3）。
 *
 * <p>返回新生成的 {@code linkId}，供前端:
 * <ul>
 *   <li>后续发起 {@code DELETE /api/v1/knowledge-links/{linkId}} 时定位资源</li>
 *   <li>更新本地关联图的状态，无需刷新详情页</li>
 * </ul>
 */
public record CreateKnowledgeLinkResponse(UUID linkId) {
}
