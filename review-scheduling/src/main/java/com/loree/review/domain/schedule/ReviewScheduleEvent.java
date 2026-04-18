package com.loree.review.domain.schedule;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * ReviewSchedule 聚合的领域事件。
 */
public sealed interface ReviewScheduleEvent extends DomainEvent {

    UUID knowledgeId();

    @EventType("ReviewScheduleCreated")
    record Created(
            UUID eventId,
            UUID knowledgeId,
            ReviewPriority schedulePriority,
            Instant depositedAt,
            LocalDate nextReviewDate,
            Instant occurredAt
    ) implements ReviewScheduleEvent {

        public static Created now(UUID knowledgeId,
                                  ReviewPriority schedulePriority,
                                  Instant depositedAt,
                                  LocalDate nextReviewDate) {
            Instant at = depositedAt;
            return new Created(UUID.randomUUID(), knowledgeId, schedulePriority,
                    depositedAt, nextReviewDate, at);
        }
    }

    @EventType("ReviewScheduleArchived")
    record Archived(
            UUID eventId,
            UUID knowledgeId,
            Instant occurredAt
    ) implements ReviewScheduleEvent {

        public static Archived now(UUID knowledgeId) {
            Instant at = Instant.now();
            return new Archived(UUID.randomUUID(), knowledgeId, at);
        }
    }

    @EventType("ReviewScheduleRestored")
    record Restored(
            UUID eventId,
            UUID knowledgeId,
            ReviewPriority schedulePriority,
            LocalDate nextReviewDate,
            Instant occurredAt
    ) implements ReviewScheduleEvent {

        public static Restored now(UUID knowledgeId,
                                   ReviewPriority schedulePriority,
                                   LocalDate nextReviewDate) {
            Instant at = Instant.now();
            return new Restored(UUID.randomUUID(), knowledgeId, schedulePriority, nextReviewDate, at);
        }
    }

    @EventType("ReviewScheduleManualPrioritySynced")
    record ManualPrioritySynced(
            UUID eventId,
            UUID knowledgeId,
            ReviewPriority newPriority,
            LocalDate nextReviewDate,
            Instant occurredAt
    ) implements ReviewScheduleEvent {

        public static ManualPrioritySynced now(UUID knowledgeId,
                                               ReviewPriority newPriority,
                                               LocalDate nextReviewDate) {
            Instant at = Instant.now();
            return new ManualPrioritySynced(UUID.randomUUID(), knowledgeId, newPriority, nextReviewDate, at);
        }
    }

    /**
     * 一次复习作答完成。
     *
     * @param m2OldPriority 若需回写 M2 优先级，则为旧档；否则 null
     * @param m2NewPriority 若需回写 M2 优先级，则为新档；否则 null
     */
    @EventType("ReviewSessionCompleted")
    record SessionCompleted(
            UUID eventId,
            UUID knowledgeId,
            Mastery mastery,
            String note,
            Instant completedAt,
            LocalDate scheduledDate,
            ReviewPriority schedulePriorityAfter,
            LocalDate nextReviewDate,
            int tierRoundAfter,
            int totalCompletionsAfter,
            int consecutiveMasteredAfter,
            String m2OldPriority,
            String m2NewPriority
    ) implements ReviewScheduleEvent {

        public static SessionCompleted now(
                UUID knowledgeId,
                Mastery mastery,
                String note,
                Instant completedAt,
                LocalDate scheduledDate,
                ReviewPriority schedulePriorityAfter,
                LocalDate nextReviewDate,
                int tierRoundAfter,
                int totalCompletionsAfter,
                int consecutiveMasteredAfter,
                String m2OldPriority,
                String m2NewPriority) {
            return new SessionCompleted(
                    UUID.randomUUID(),
                    knowledgeId,
                    mastery,
                    note == null ? "" : note,
                    completedAt,
                    scheduledDate,
                    schedulePriorityAfter,
                    nextReviewDate,
                    tierRoundAfter,
                    totalCompletionsAfter,
                    consecutiveMasteredAfter,
                    m2OldPriority,
                    m2NewPriority);
        }

        @Override
        public Instant occurredAt() {
            return completedAt;
        }
    }
}
