package com.loree.review.infrastructure.projection;

import com.loree.review.domain.schedule.ReviewScheduleEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/**
 * ReviewSchedule 聚合 → 读模型投影。
 */
@Component
public class ReviewScheduleProjector {

    private final JdbcTemplate jdbc;

    public ReviewScheduleProjector(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(ReviewScheduleEvent.Created e) {
        Timestamp dep = Timestamp.from(e.depositedAt());
        jdbc.update("""
                        INSERT INTO review_schedule_view (
                            knowledge_id, status, schedule_priority, next_review_date,
                            deposited_at, tier_round, total_completions, consecutive_mastered,
                            last_completed_at, updated_at)
                        VALUES (?, 'ACTIVE', ?, ?, ?, 0, 0, 0, NULL, ?)
                        """,
                e.knowledgeId(),
                e.schedulePriority().name(),
                java.sql.Date.valueOf(e.nextReviewDate()),
                dep,
                dep);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(ReviewScheduleEvent.Archived e) {
        jdbc.update("""
                        UPDATE review_schedule_view
                           SET status = 'ARCHIVED', updated_at = ?
                         WHERE knowledge_id = ?
                        """,
                Timestamp.from(e.occurredAt()),
                e.knowledgeId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(ReviewScheduleEvent.Restored e) {
        jdbc.update("""
                        UPDATE review_schedule_view
                           SET status = 'ACTIVE',
                               schedule_priority = ?,
                               next_review_date = ?,
                               tier_round = 0,
                               consecutive_mastered = 0,
                               updated_at = ?
                         WHERE knowledge_id = ?
                        """,
                e.schedulePriority().name(),
                java.sql.Date.valueOf(e.nextReviewDate()),
                Timestamp.from(e.occurredAt()),
                e.knowledgeId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(ReviewScheduleEvent.ManualPrioritySynced e) {
        jdbc.update("""
                        UPDATE review_schedule_view
                           SET schedule_priority = ?,
                               next_review_date = ?,
                               tier_round = 0,
                               consecutive_mastered = 0,
                               updated_at = ?
                         WHERE knowledge_id = ?
                        """,
                e.newPriority().name(),
                java.sql.Date.valueOf(e.nextReviewDate()),
                Timestamp.from(e.occurredAt()),
                e.knowledgeId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(ReviewScheduleEvent.SessionCompleted e) {
        jdbc.update("""
                        UPDATE review_schedule_view
                           SET schedule_priority = ?,
                               next_review_date = ?,
                               tier_round = ?,
                               total_completions = ?,
                               consecutive_mastered = ?,
                               last_completed_at = ?,
                               updated_at = ?
                         WHERE knowledge_id = ?
                        """,
                e.schedulePriorityAfter().name(),
                java.sql.Date.valueOf(e.nextReviewDate()),
                e.tierRoundAfter(),
                e.totalCompletionsAfter(),
                e.consecutiveMasteredAfter(),
                Timestamp.from(e.completedAt()),
                Timestamp.from(e.completedAt()),
                e.knowledgeId());

        UUID recordId = UUID.randomUUID();
        jdbc.update("""
                        INSERT INTO review_history_view (
                            record_id, knowledge_id, completed_at, scheduled_date,
                            mastery, note, schedule_priority_after, next_review_date_after,
                            tier_round_after, total_completions_after)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                recordId,
                e.knowledgeId(),
                Timestamp.from(e.completedAt()),
                java.sql.Date.valueOf(e.scheduledDate()),
                e.mastery().name(),
                e.note().isBlank() ? null : e.note(),
                e.schedulePriorityAfter().name(),
                java.sql.Date.valueOf(e.nextReviewDate()),
                e.tierRoundAfter(),
                e.totalCompletionsAfter());
    }
}
