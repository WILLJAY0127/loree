package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;

import java.time.Instant;
import java.util.UUID;

/**
 * Knowledge 聚合的所有领域事件。
 *
 * <h3>生命周期事件 (2)</h3>
 * <ol>
 *   <li>{@link Deposited} —— 知识点入库（任务沉淀 / 独立创建 / 追加沉淀三种场景共用）</li>
 *   <li>{@link Archived} / {@link Restored} —— 归档与恢复（软删除）</li>
 * </ol>
 *
 * <h3>编辑类细粒度事件 (3)</h3>
 * 采用"一语义一事件"（与 Task / Project 保持一致）：
 * <ul>
 *   <li>{@link ContentUpdated}    —— 内容摘要修改</li>
 *   <li>{@link TagsUpdated}       —— 标签集合整体替换（1-3 个）</li>
 *   <li>{@link PriorityChanged}   —— 含 {@code source}，M3 订阅时据此过滤循环</li>
 * </ul>
 *
 * <h3>跨 BC 订阅关系</h3>
 * <ul>
 *   <li>{@link Deposited}  —— M3 ReviewScheduling 消费（排入复习队列）</li>
 *   <li>{@link Archived}   —— M3 消费（暂停调度）</li>
 *   <li>{@link Restored}   —— M3 消费（重新纳入）</li>
 *   <li>{@link PriorityChanged} —— M3 消费（仅 {@code MANUAL}），M1 可选感知</li>
 * </ul>
 * 沉淀会话完成事件（跨 BC {@code DepositCompletedEvent}）不在 Knowledge 聚合，
 * 由 {@code DepositService} 在会话层面发出。
 *
 * <h3>注册表名约束</h3>
 * 每个事件 {@link EventType#value()} 在整个系统内必须唯一。
 */
public sealed interface KnowledgeEvent extends DomainEvent {

    KnowledgeId knowledgeId();

    @EventType("KnowledgeDeposited")
    record Deposited(
            UUID eventId,
            KnowledgeId knowledgeId,
            UUID taskId,            // 可为 null（独立创建）
            UUID projectId,
            KnowledgeContent content,
            TagSet tags,
            Priority priority,
            Instant occurredAt
    ) implements KnowledgeEvent {

        public static Deposited now(KnowledgeId knowledgeId,
                                    UUID taskId,
                                    UUID projectId,
                                    KnowledgeContent content,
                                    TagSet tags,
                                    Priority priority) {
            return new Deposited(UUID.randomUUID(), knowledgeId, taskId, projectId,
                    content, tags, priority, Instant.now());
        }
    }

    @EventType("KnowledgeContentUpdated")
    record ContentUpdated(
            UUID eventId,
            KnowledgeId knowledgeId,
            KnowledgeContent newContent,
            Instant occurredAt
    ) implements KnowledgeEvent {

        public static ContentUpdated now(KnowledgeId knowledgeId, KnowledgeContent newContent) {
            return new ContentUpdated(UUID.randomUUID(), knowledgeId, newContent, Instant.now());
        }
    }

    @EventType("KnowledgeTagsUpdated")
    record TagsUpdated(
            UUID eventId,
            KnowledgeId knowledgeId,
            TagSet newTags,
            Instant occurredAt
    ) implements KnowledgeEvent {

        public static TagsUpdated now(KnowledgeId knowledgeId, TagSet newTags) {
            return new TagsUpdated(UUID.randomUUID(), knowledgeId, newTags, Instant.now());
        }
    }

    @EventType("KnowledgePriorityChanged")
    record PriorityChanged(
            UUID eventId,
            KnowledgeId knowledgeId,
            Priority oldPriority,
            Priority newPriority,
            PriorityChangeSource source,
            Instant occurredAt
    ) implements KnowledgeEvent {

        public static PriorityChanged now(KnowledgeId knowledgeId,
                                          Priority oldPriority,
                                          Priority newPriority,
                                          PriorityChangeSource source) {
            return new PriorityChanged(UUID.randomUUID(), knowledgeId, oldPriority, newPriority,
                    source, Instant.now());
        }
    }

    @EventType("KnowledgeArchived")
    record Archived(
            UUID eventId,
            KnowledgeId knowledgeId,
            Instant occurredAt
    ) implements KnowledgeEvent {

        public static Archived now(KnowledgeId knowledgeId) {
            return new Archived(UUID.randomUUID(), knowledgeId, Instant.now());
        }
    }

    @EventType("KnowledgeRestored")
    record Restored(
            UUID eventId,
            KnowledgeId knowledgeId,
            Instant occurredAt
    ) implements KnowledgeEvent {

        public static Restored now(KnowledgeId knowledgeId) {
            return new Restored(UUID.randomUUID(), knowledgeId, Instant.now());
        }
    }
}
