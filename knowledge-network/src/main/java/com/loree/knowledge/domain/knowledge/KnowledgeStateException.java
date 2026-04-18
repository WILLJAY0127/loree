package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.DomainException;

/**
 * Knowledge 聚合状态违反。
 *
 * <p>Knowledge 只有 {@code ACTIVE} / {@code ARCHIVED} 两态：
 * <ul>
 *   <li>对 {@code ARCHIVED} 再调用 {@code archive / changeContent / changeTags /
 *       changePriority} —— 归档后不可编辑</li>
 *   <li>对 {@code ACTIVE} 调用 {@code restore} —— 未归档无需恢复</li>
 * </ul>
 *
 * <p>归类 {@link DomainException}，Web 层映射为 {@code 409 Conflict}，
 * 提示前端状态已陈旧需刷新。错误码 {@code KNOWLEDGE_STATE_CONFLICT}。
 */
public final class KnowledgeStateException extends DomainException {

    private final KnowledgeId knowledgeId;
    private final boolean currentlyArchived;
    private final String attemptedAction;

    public KnowledgeStateException(KnowledgeId knowledgeId,
                                   boolean currentlyArchived,
                                   String attemptedAction) {
        super("Knowledge[%s] 当前%s，不允许执行 %s".formatted(
                knowledgeId,
                currentlyArchived ? "已归档" : "活跃",
                attemptedAction));
        this.knowledgeId = knowledgeId;
        this.currentlyArchived = currentlyArchived;
        this.attemptedAction = attemptedAction;
    }

    public KnowledgeId knowledgeId() {
        return knowledgeId;
    }

    public boolean currentlyArchived() {
        return currentlyArchived;
    }

    public String attemptedAction() {
        return attemptedAction;
    }
}
