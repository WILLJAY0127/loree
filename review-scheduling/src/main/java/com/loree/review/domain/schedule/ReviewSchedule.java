package com.loree.review.domain.schedule;

import com.loree.shared.domain.AggregateRoot;
import com.loree.shared.domain.DomainEvent;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 复习调度聚合根 —— 与知识点 1:1（聚合 ID = knowledgeId）。
 */
public final class ReviewSchedule extends AggregateRoot<ReviewScheduleId> {

    private ScheduleStatus status;
    private ReviewPriority schedulePriority;
    private LocalDate nextReviewDate;
    private Instant depositedAt;
    private int tierRound;
    private int totalCompletions;
    private int consecutiveMastered;
    private Instant lastCompletedAt;

    private ReviewSchedule(ReviewScheduleId id) {
        super(id);
    }

    public static ReviewSchedule createFromDeposit(ReviewScheduleId id,
                                                   ReviewPriority priority,
                                                   Instant depositedAt) {
        ReviewSchedule s = new ReviewSchedule(id);
        LocalDate firstDue = SchedulingEngine.firstDueDateUtc(depositedAt);
        s.raiseEvent(ReviewScheduleEvent.Created.now(id.value(), priority, depositedAt, firstDue));
        return s;
    }

    public static ReviewSchedule reconstitute(ReviewScheduleId id, List<? extends DomainEvent> history) {
        ReviewSchedule s = new ReviewSchedule(id);
        s.replayEvents(history);
        return s;
    }

    public void archive() {
        requireActive("archive");
        raiseEvent(ReviewScheduleEvent.Archived.now(id().value()));
    }

    public void restore(ReviewPriority priority, LocalDate nextReviewDate) {
        requireArchived("restore");
        raiseEvent(ReviewScheduleEvent.Restored.now(id().value(), priority, nextReviewDate));
    }

    /**
     * 精神手动调整知识点优先级后，由 M2 事件同步复习侧档位与排期。
     */
    public void syncManualPriority(ReviewPriority newPriority, LocalDate today) {
        requireActive("syncManualPriority");
        if (newPriority == schedulePriority) {
            return;
        }
        LocalDate next;
        if (newPriority.moreUrgentThan(schedulePriority)) {
            LocalDate urgent = today.plusDays(1);
            next = nextReviewDate.isBefore(urgent) ? nextReviewDate : urgent;
        } else if (newPriority.lessUrgentThan(schedulePriority)) {
            LocalDate relaxed = today.plusDays(7);
            next = nextReviewDate.isAfter(relaxed) ? nextReviewDate : relaxed;
        } else {
            next = nextReviewDate;
        }
        raiseEvent(ReviewScheduleEvent.ManualPrioritySynced.now(id().value(), newPriority, next));
    }

    /**
     * 身体完成一次复习作答。
     */
    public void complete(Mastery mastery, ReviewNote note, LocalDate today, Instant completedAt) {
        requireActive("complete");
        if (lastCompletedAt != null) {
            LocalDate lastDay = LocalDate.ofInstant(lastCompletedAt, ZoneOffset.UTC);
            if (lastDay.equals(today)) {
                throw new ReviewAlreadyCompletedTodayException(id().value());
            }
        }
        if (nextReviewDate.isAfter(today)) {
            throw new ReviewNotYetDueException(id().value(), nextReviewDate, today);
        }

        ReviewPriority prio = schedulePriority;
        LocalDate nextDate;
        ReviewPriority newPrio;
        int newConsecutive;
        int newTierRound;
        String m2Old = null;
        String m2New = null;

        if (mastery == Mastery.HAZY || mastery == Mastery.NO) {
            newPrio = ReviewPriority.P1;
            newConsecutive = 0;
            newTierRound = 0;
            nextDate = today.plusDays(1);
            if (prio != ReviewPriority.P1) {
                m2Old = prio.name();
                m2New = ReviewPriority.P1.name();
            }
        } else {
            int c = consecutiveMastered + 1;
            if (c >= 2 && prio != ReviewPriority.P3) {
                newPrio = prio.downgrade();
                newConsecutive = 0;
                newTierRound = 0;
                nextDate = today.plusDays(SchedulingEngine.gapDaysAfterYesReview(newPrio, 0));
                m2Old = prio.name();
                m2New = newPrio.name();
            } else if (c >= 2) {
                newPrio = ReviewPriority.P3;
                newConsecutive = 0;
                newTierRound = tierRound + 1;
                nextDate = today.plusDays(SchedulingEngine.gapDaysAfterYesReview(ReviewPriority.P3, tierRound));
            } else {
                newPrio = prio;
                newConsecutive = c;
                newTierRound = tierRound + 1;
                nextDate = today.plusDays(SchedulingEngine.gapDaysAfterYesReview(prio, tierRound));
            }
        }

        int newTotal = totalCompletions + 1;
        LocalDate scheduledDate = this.nextReviewDate;

        raiseEvent(ReviewScheduleEvent.SessionCompleted.now(
                id().value(),
                mastery,
                note.value(),
                completedAt,
                scheduledDate,
                newPrio,
                nextDate,
                newTierRound,
                newTotal,
                newConsecutive,
                m2Old,
                m2New));
    }

    private void requireActive(String action) {
        if (status != ScheduleStatus.ACTIVE) {
            throw new ReviewScheduleStateException(id().value(), action);
        }
    }

    private void requireArchived(String action) {
        if (status != ScheduleStatus.ARCHIVED) {
            throw new ReviewScheduleStateException(id().value(), action);
        }
    }

    @Override
    protected void applyEvent(DomainEvent event) {
        switch ((ReviewScheduleEvent) event) {
            case ReviewScheduleEvent.Created e -> applyCreated(e);
            case ReviewScheduleEvent.Archived e -> applyArchived(e);
            case ReviewScheduleEvent.Restored e -> applyRestored(e);
            case ReviewScheduleEvent.ManualPrioritySynced e -> applyManual(e);
            case ReviewScheduleEvent.SessionCompleted e -> applySession(e);
        }
    }

    private void applyCreated(ReviewScheduleEvent.Created e) {
        this.status = ScheduleStatus.ACTIVE;
        this.schedulePriority = e.schedulePriority();
        this.depositedAt = e.depositedAt();
        this.nextReviewDate = e.nextReviewDate();
        this.tierRound = 0;
        this.totalCompletions = 0;
        this.consecutiveMastered = 0;
        this.lastCompletedAt = null;
    }

    private void applyArchived(ReviewScheduleEvent.Archived e) {
        this.status = ScheduleStatus.ARCHIVED;
    }

    private void applyRestored(ReviewScheduleEvent.Restored e) {
        this.status = ScheduleStatus.ACTIVE;
        this.schedulePriority = e.schedulePriority();
        this.nextReviewDate = e.nextReviewDate();
        this.tierRound = 0;
        this.consecutiveMastered = 0;
    }

    private void applyManual(ReviewScheduleEvent.ManualPrioritySynced e) {
        this.schedulePriority = e.newPriority();
        this.nextReviewDate = e.nextReviewDate();
        this.tierRound = 0;
        this.consecutiveMastered = 0;
    }

    private void applySession(ReviewScheduleEvent.SessionCompleted e) {
        this.schedulePriority = e.schedulePriorityAfter();
        this.nextReviewDate = e.nextReviewDate();
        this.tierRound = e.tierRoundAfter();
        this.totalCompletions = e.totalCompletionsAfter();
        this.consecutiveMastered = e.consecutiveMasteredAfter();
        this.lastCompletedAt = e.completedAt();
    }
}
