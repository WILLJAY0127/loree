package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 指定 KnowledgeId 查询不到时抛出。
 *
 * <p>由 Web 层的异常处理器映射为 {@code 404 Not Found}，错误码
 * {@code KNOWLEDGE_NOT_FOUND}，便于前端区分"真的不存在"与"暂时被归档
 * 仍可 restore"两种情况（归档本身不会抛本异常，仍能查到）。
 */
public final class KnowledgeNotFoundException extends DomainException {

    private final UUID knowledgeId;

    public KnowledgeNotFoundException(UUID knowledgeId) {
        super("Knowledge[%s] 不存在".formatted(knowledgeId));
        this.knowledgeId = knowledgeId;
    }

    public KnowledgeNotFoundException(KnowledgeId knowledgeId) {
        this(knowledgeId.value());
    }

    public UUID knowledgeId() {
        return knowledgeId;
    }
}
