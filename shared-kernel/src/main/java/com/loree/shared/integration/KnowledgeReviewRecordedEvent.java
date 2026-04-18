package com.loree.shared.integration;

import com.loree.shared.domain.DomainEvent;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * M3 → M2：一次复习作答已落库，供知识点详情页追加 {@code review_notes} 展示。
 *
 * <p>不经 event_store；消费方在 KnowledgeNetwork 内追加 JSON 数组元素。
 */
public record KnowledgeReviewRecordedEvent(
        UUID eventId,
        UUID knowledgeId,
        LocalDate reviewDate,
        String masteryLabel,
        String note,
        Instant occurredAt
) implements DomainEvent {

    public KnowledgeReviewRecordedEvent {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
        Objects.requireNonNull(reviewDate, "reviewDate 不可为 null");
        Objects.requireNonNull(masteryLabel, "masteryLabel 不可为 null");
        Objects.requireNonNull(occurredAt, "occurredAt 不可为 null");
    }

    public static KnowledgeReviewRecordedEvent now(UUID knowledgeId,
                                                     LocalDate reviewDate,
                                                     String masteryLabel,
                                                     String note) {
        String normalized = note == null ? "" : note;
        return new KnowledgeReviewRecordedEvent(
                UUID.randomUUID(), knowledgeId, reviewDate, masteryLabel,
                normalized, Instant.now());
    }
}
