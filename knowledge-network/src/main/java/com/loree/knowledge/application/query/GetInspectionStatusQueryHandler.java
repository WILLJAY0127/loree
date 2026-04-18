package com.loree.knowledge.application.query;

import com.loree.knowledge.domain.inspection.InspectionWeek;
import com.loree.knowledge.infrastructure.projection.InspectionStatsRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * {@link GetInspectionStatusQuery} 处理器（Phase 3 / M2 块 E）。
 *
 * <p>周界由 {@link Clock} 推算（UTC + ISO 周一）；{@code isCompleted} 由
 * {@code last_inspection_at ≥ weekStart} 判定。
 */
@Component
public class GetInspectionStatusQueryHandler
        implements QueryHandler<GetInspectionStatusQuery, InspectionStatusView> {

    private final InspectionStatsRepository repository;
    private final Clock clock;

    public GetInspectionStatusQueryHandler(InspectionStatsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public InspectionStatusView handle(GetInspectionStatusQuery query) {
        LocalDate weekOf = InspectionWeek.currentWeekOf(clock);
        Instant weekStart = InspectionWeek.weekStart(weekOf);
        return repository.readStatus(weekOf, weekStart);
    }
}
