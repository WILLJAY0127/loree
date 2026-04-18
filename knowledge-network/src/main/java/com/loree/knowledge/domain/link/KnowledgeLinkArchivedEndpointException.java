package com.loree.knowledge.domain.link;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 创建 KnowledgeLink 时，{@code fromId} 或 {@code toId} 任意一端已处于
 * {@code ARCHIVED} 状态时抛出。
 *
 * <h3>业务语义</h3>
 * 已归档的知识点意味着"暂时退出复习队列"，不应再被新关联引入网络；
 * 若确需引用，业务方应先 {@code restore} 该知识点。API 接口设计文档 §S3.2
 * 将此场景映射到错误码 {@code KNOWLEDGE_LINK_ARCHIVED_ENDPOINT (40911) / 409}。
 *
 * <p>与 {@link KnowledgeLinkSelfLoopException} 同属"创建前置校验"失败类别，
 * 异常信息给出具体违规的那一端，便于前端给用户友好提示。
 */
public final class KnowledgeLinkArchivedEndpointException extends DomainException {

    private final UUID knowledgeId;

    public KnowledgeLinkArchivedEndpointException(UUID knowledgeId) {
        super("不可关联已归档的知识点：%s".formatted(knowledgeId));
        this.knowledgeId = knowledgeId;
    }

    public UUID knowledgeId() {
        return knowledgeId;
    }
}
