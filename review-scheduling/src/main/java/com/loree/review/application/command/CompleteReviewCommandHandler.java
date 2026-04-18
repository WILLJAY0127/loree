package com.loree.review.application.command;

import com.loree.review.domain.schedule.Mastery;
import com.loree.review.domain.schedule.ReviewNote;
import com.loree.review.domain.schedule.ReviewSchedule;
import com.loree.review.domain.schedule.ReviewScheduleEvent;
import com.loree.review.domain.schedule.ReviewScheduleId;
import com.loree.review.domain.schedule.ReviewScheduleNotFoundException;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.shared.integration.KnowledgePriorityAutoAdjustRequested;
import com.loree.shared.integration.KnowledgeReviewRecordedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Component
public class CompleteReviewCommandHandler {

    private static final String AGGREGATE_TYPE = "ReviewSchedule";

    private final EventStore eventStore;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    public CompleteReviewCommandHandler(EventStore eventStore,
                                        ApplicationEventPublisher publisher,
                                        Clock clock) {
        this.eventStore = eventStore;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional
    public CompleteReviewResult handle(CompleteReviewCommand command) {
        UUID kid = command.scheduleId();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, kid);
        if (history.isEmpty()) {
            throw new ReviewScheduleNotFoundException(kid);
        }

        ReviewSchedule schedule = ReviewSchedule.reconstitute(ReviewScheduleId.of(kid), history);
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        Mastery mastery = Mastery.fromApiLabel(command.mastery());
        ReviewNote note = ReviewNote.ofNullable(command.note());
        schedule.complete(mastery, note, today, clock.instant());

        List<DomainEvent> newEvents = schedule.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            throw new IllegalStateException("complete 未产生事件");
        }
        ReviewScheduleEvent.SessionCompleted completed =
                (ReviewScheduleEvent.SessionCompleted) newEvents.getFirst();
        eventStore.appendEvents(AGGREGATE_TYPE, kid, history.size(), newEvents);
        schedule.markEventsAsCommitted();

        if (completed.m2OldPriority() != null && completed.m2NewPriority() != null) {
            publisher.publishEvent(KnowledgePriorityAutoAdjustRequested.now(
                    kid, completed.m2NewPriority()));
        }
        publisher.publishEvent(KnowledgeReviewRecordedEvent.now(
                kid,
                LocalDate.ofInstant(completed.completedAt(), ZoneOffset.UTC),
                completed.mastery().apiLabel(),
                completed.note().isBlank() ? null : completed.note()));

        boolean changed = completed.m2OldPriority() != null;
        return new CompleteReviewResult(
                changed,
                changed ? completed.m2OldPriority() : null,
                changed ? completed.m2NewPriority() : null,
                completed.nextReviewDate());
    }
}
