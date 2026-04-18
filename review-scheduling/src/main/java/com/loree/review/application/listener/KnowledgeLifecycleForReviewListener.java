package com.loree.review.application.listener;

import com.loree.knowledge.domain.knowledge.KnowledgeEvent;
import com.loree.knowledge.domain.knowledge.PriorityChangeSource;
import com.loree.knowledge.application.port.KnowledgePriorityLookup;
import com.loree.review.domain.schedule.ReviewSchedule;
import com.loree.review.domain.schedule.ReviewScheduleId;
import com.loree.review.domain.schedule.ReviewPriority;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * 消费 M2 Knowledge 生命周期事件，维护 ReviewSchedule 聚合（AFTER_COMMIT + REQUIRES_NEW）。
 */
@Component
public class KnowledgeLifecycleForReviewListener {

    private static final String AGGREGATE_TYPE = "ReviewSchedule";

    private final EventStore eventStore;
    private final KnowledgePriorityLookup knowledgePriorityLookup;
    private final Clock clock;

    public KnowledgeLifecycleForReviewListener(EventStore eventStore,
                                               KnowledgePriorityLookup knowledgePriorityLookup,
                                               Clock clock) {
        this.eventStore = eventStore;
        this.knowledgePriorityLookup = knowledgePriorityLookup;
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(KnowledgeEvent.Deposited e) {
        UUID kid = e.knowledgeId().value();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, kid);
        if (!history.isEmpty()) {
            return;
        }
        ReviewPriority p = ReviewPriority.of(e.priority().name());
        ReviewSchedule s = ReviewSchedule.createFromDeposit(ReviewScheduleId.of(kid), p, e.occurredAt());
        eventStore.appendEvents(AGGREGATE_TYPE, kid, 0, s.getUncommittedEvents());
        s.markEventsAsCommitted();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(KnowledgeEvent.Archived e) {
        UUID kid = e.knowledgeId().value();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, kid);
        if (history.isEmpty()) {
            return;
        }
        ReviewSchedule s = ReviewSchedule.reconstitute(ReviewScheduleId.of(kid), history);
        s.archive();
        List<DomainEvent> newEvents = s.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, kid, history.size(), newEvents);
        s.markEventsAsCommitted();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(KnowledgeEvent.Restored e) {
        UUID kid = e.knowledgeId().value();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, kid);
        String prio = knowledgePriorityLookup.findKnowledgePriority(kid).orElse("P2");
        ReviewPriority p = ReviewPriority.of(prio);
        LocalDate next = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).plusDays(1);
        if (history.isEmpty()) {
            ReviewSchedule created = ReviewSchedule.createFromDeposit(
                    ReviewScheduleId.of(kid), p, clock.instant());
            eventStore.appendEvents(AGGREGATE_TYPE, kid, 0, created.getUncommittedEvents());
            created.markEventsAsCommitted();
            return;
        }
        ReviewSchedule s = ReviewSchedule.reconstitute(ReviewScheduleId.of(kid), history);
        s.restore(p, next);
        List<DomainEvent> newEvents = s.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, kid, history.size(), newEvents);
        s.markEventsAsCommitted();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(KnowledgeEvent.PriorityChanged e) {
        if (e.source() != PriorityChangeSource.MANUAL) {
            return;
        }
        UUID kid = e.knowledgeId().value();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, kid);
        if (history.isEmpty()) {
            return;
        }
        ReviewSchedule s = ReviewSchedule.reconstitute(ReviewScheduleId.of(kid), history);
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        s.syncManualPriority(ReviewPriority.of(e.newPriority().name()), today);
        List<DomainEvent> newEvents = s.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, kid, history.size(), newEvents);
        s.markEventsAsCommitted();
    }
}
