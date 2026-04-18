package com.loree.knowledge.domain.link;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 试图在同一知识点上创建自环关联（{@code fromId == toId}）时抛出。
 *
 * <h3>触发场景</h3>
 * <ul>
 *   <li>前端 UI 未过滤掉"知识点自己" → 用户点了自关联</li>
 *   <li>调试脚本 / 导入脚本批量创建关联时漏去重</li>
 * </ul>
 *
 * <p>Web 层映射 {@code 409 Conflict}，错误码
 * {@code KNOWLEDGE_LINK_SELF_LOOP (40912)}。与 API 接口设计文档 §S3.2 对齐。
 *
 * <p>领域层的 {@link KnowledgeLink#create} 同样会对自环做硬性守卫（抛
 * {@link IllegalArgumentException}），本异常用于应用层"前置校验"路径，
 * 使 HTTP 回包携带稳定错误码而非兜底 50000。
 */
public final class KnowledgeLinkSelfLoopException extends DomainException {

    private final UUID knowledgeId;

    public KnowledgeLinkSelfLoopException(UUID knowledgeId) {
        super("不可自关联：fromId 与 toId 均为 %s".formatted(knowledgeId));
        this.knowledgeId = knowledgeId;
    }

    public UUID knowledgeId() {
        return knowledgeId;
    }
}
