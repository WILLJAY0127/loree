package com.loree.knowledge.domain.link;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 根据 {@code linkId} 加载 KnowledgeLink 聚合时，{@code event_store} 中无任何事件。
 *
 * <p>触发场景：
 * <ul>
 *   <li>前端传入不存在的 {@code linkId}（用户刚刚删除又重发命令、或 URL 拼错）</li>
 *   <li>投影滞后让 UI 显示了已被物理清理的 Link（当前实现不物理清理，理论上不会发生）</li>
 * </ul>
 *
 * <p>Web 层映射 {@code 404 Not Found}，错误码 {@code KNOWLEDGE_LINK_NOT_FOUND}。
 */
public final class KnowledgeLinkNotFoundException extends DomainException {

    private final UUID linkId;

    public KnowledgeLinkNotFoundException(UUID linkId) {
        super("KnowledgeLink[%s] 不存在".formatted(linkId));
        this.linkId = linkId;
    }

    public UUID linkId() {
        return linkId;
    }
}
