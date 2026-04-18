package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

import java.util.Objects;
import java.util.UUID;

/**
 * 按 {@code knowledgeId} 查询知识点详情。
 *
 * <p>未找到抛 {@code KnowledgeNotFoundException} → Web 层 40403 / 404。
 * 归档态的知识点仍能被查询到，只是返回体 {@code isArchived = true}。
 */
public record GetKnowledgeDetailQuery(UUID knowledgeId) implements Query<KnowledgeDetailView> {

    public GetKnowledgeDetailQuery {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
    }
}
