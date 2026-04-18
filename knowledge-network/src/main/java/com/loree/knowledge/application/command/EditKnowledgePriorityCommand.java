package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.knowledge.domain.knowledge.PriorityChangeSource;

import java.util.Objects;
import java.util.UUID;

/**
 * 调整知识点优先级。仅 ACTIVE 态可用；同值 no-op。
 *
 * <p>{@link #source()} 由调用者指定：
 * <ul>
 *   <li>{@link PriorityChangeSource#MANUAL} —— Web / CLI 手动入口</li>
 *   <li>{@link PriorityChangeSource#AUTO}   —— M3 复习联动回写（防循环专用）</li>
 * </ul>
 */
public record EditKnowledgePriorityCommand(
        UUID knowledgeId,
        Priority newPriority,
        PriorityChangeSource source
) implements KnowledgeCommand {

    public EditKnowledgePriorityCommand {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
        Objects.requireNonNull(newPriority, "newPriority 不可为 null");
        Objects.requireNonNull(source, "source 不可为 null");
    }

    /** Web 入口便捷工厂：source = MANUAL。 */
    public static EditKnowledgePriorityCommand manual(UUID knowledgeId, Priority newPriority) {
        return new EditKnowledgePriorityCommand(knowledgeId, newPriority, PriorityChangeSource.MANUAL);
    }
}
