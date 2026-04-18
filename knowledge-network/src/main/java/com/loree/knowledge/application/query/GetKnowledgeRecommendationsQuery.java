package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

import java.util.List;
import java.util.UUID;

/**
 * 查询指定知识点的关联推荐（对齐 API 接口设计文档 §S3.3
 * GET /api/v1/knowledge/{knowledgeId}/recommendations）。
 *
 * <p>由 {@code @MIND} 角色调用；若 {@code knowledgeId} 不存在，Handler 抛
 * {@link com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException} 映射为 40403。
 *
 * @param knowledgeId 源知识点 ID
 * @param limit       返回推荐上限；防止 N×M 量级在大网络下撑爆响应
 */
public record GetKnowledgeRecommendationsQuery(
        UUID knowledgeId,
        int limit
) implements Query<List<RecommendationItem>> {

    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 50;

    public GetKnowledgeRecommendationsQuery {
        if (knowledgeId == null) {
            throw new IllegalArgumentException("knowledgeId 不可为空");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("limit 必须 > 0，当前 " + limit);
        }
        if (limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit 不可超过 " + MAX_LIMIT + "，当前 " + limit);
        }
    }
}
