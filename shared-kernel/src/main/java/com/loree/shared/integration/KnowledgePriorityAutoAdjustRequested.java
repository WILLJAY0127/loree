package com.loree.shared.integration;

import com.loree.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * M3 → M2：请求将知识点优先级自动调整为指定档位（掌握度联动）。
 *
 * <p>不经 event_store；由 {@code ApplicationEventPublisher} 在 ReviewSchedule 事务提交后投递，
 * KnowledgeNetwork 侧 {@code @TransactionalEventListener(AFTER_COMMIT)} 消费并调用
 * {@code EditKnowledgePriorityCommandHandler}（{@code source = AUTO}）。
 */
public record KnowledgePriorityAutoAdjustRequested(
        UUID eventId,
        UUID knowledgeId,
        String newPriority,
        Instant occurredAt
) implements DomainEvent {

    public KnowledgePriorityAutoAdjustRequested {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
        Objects.requireNonNull(newPriority, "newPriority 不可为 null");
        if (!newPriority.equals("P1") && !newPriority.equals("P2") && !newPriority.equals("P3")) {
            throw new IllegalArgumentException("newPriority 必须为 P1 / P2 / P3：" + newPriority);
        }
    }

    public static KnowledgePriorityAutoAdjustRequested now(UUID knowledgeId, String newPriority) {
        return new KnowledgePriorityAutoAdjustRequested(
                UUID.randomUUID(), knowledgeId, newPriority, Instant.now());
    }
}
