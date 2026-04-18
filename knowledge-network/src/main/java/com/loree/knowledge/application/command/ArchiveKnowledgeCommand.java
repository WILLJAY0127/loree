package com.loree.knowledge.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * 归档知识点（软删除）。仅 ACTIVE 态可用；否则抛 {@code KnowledgeStateException}。
 *
 * <p>归档后：
 * <ul>
 *   <li>列表 / 详情默认不显示，需开启"显示归档"过滤器</li>
 *   <li>M3 订阅 {@code KnowledgeArchived} 暂停该知识点的复习调度</li>
 *   <li>归档态下任何编辑类命令均被拒绝（409）</li>
 * </ul>
 */
public record ArchiveKnowledgeCommand(UUID knowledgeId) implements KnowledgeCommand {

    public ArchiveKnowledgeCommand {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
    }
}
