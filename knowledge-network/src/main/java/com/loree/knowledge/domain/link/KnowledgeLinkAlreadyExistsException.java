package com.loree.knowledge.domain.link;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 创建 KnowledgeLink 时，目标端点对之间已存在活跃关联时抛出。
 *
 * <h3>为什么需要</h3>
 * Link 以无向规范化方式存储（{@code fromId < toId}），同一对端点在
 * 未被删除的前提下应仅对应一条 {@code knowledge_link_view} 记录。
 * 重复创建会：
 * <ul>
 *   <li>误导投影层的 {@code stats.link_count} 累加</li>
 *   <li>让详情页 {@code linked_ids} JSONB 数组出现重复元素</li>
 * </ul>
 * 故在命令层前置拒绝。API 接口设计文档 §S3.2 映射错误码
 * {@code KNOWLEDGE_LINK_ALREADY_EXISTS (40910) / 409}。
 *
 * <p>异常携带规范化后的端点对（{@code fromId < toId}）以便 Web 层
 * 在 {@code detail} 字段返回供前端定位重复项。
 */
public final class KnowledgeLinkAlreadyExistsException extends DomainException {

    private final UUID fromId;
    private final UUID toId;

    public KnowledgeLinkAlreadyExistsException(UUID fromId, UUID toId) {
        super("知识关联已存在：%s -- %s".formatted(fromId, toId));
        this.fromId = fromId;
        this.toId = toId;
    }

    public UUID fromId() {
        return fromId;
    }

    public UUID toId() {
        return toId;
    }
}
