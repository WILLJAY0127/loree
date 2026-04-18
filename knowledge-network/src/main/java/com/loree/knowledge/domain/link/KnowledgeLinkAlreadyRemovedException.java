package com.loree.knowledge.domain.link;

import com.loree.shared.domain.DomainException;

/**
 * 对已经 REMOVED 的 KnowledgeLink 再次 remove 时抛出。
 *
 * <p>KnowledgeLink 只有两个状态：ACTIVE / REMOVED；REMOVED 是终态不可恢复，
 * 再发 {@code remove()} 意味着上游状态陈旧。Web 层映射 {@code 409 Conflict}，
 * 错误码 {@code KNOWLEDGE_LINK_ALREADY_REMOVED}。
 */
public final class KnowledgeLinkAlreadyRemovedException extends DomainException {

    private final KnowledgeLinkId linkId;

    public KnowledgeLinkAlreadyRemovedException(KnowledgeLinkId linkId) {
        super("KnowledgeLink[%s] 已被删除，不允许重复 remove".formatted(linkId));
        this.linkId = linkId;
    }

    public KnowledgeLinkId linkId() {
        return linkId;
    }
}
