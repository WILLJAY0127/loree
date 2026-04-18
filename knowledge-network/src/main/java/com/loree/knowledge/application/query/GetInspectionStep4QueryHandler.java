package com.loree.knowledge.application.query;

import com.loree.knowledge.domain.inspection.InspectionWeek;
import com.loree.knowledge.infrastructure.projection.InspectionStatsRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * {@link GetInspectionStep4Query} 处理器（Phase 3 / M2 块 E）。
 *
 * <p>本周增量（week_new_count / week_new_link_count）由 Query 时按 {@link Clock}
 * 推算的周起点在 SQL 侧 {@code COUNT(*)} 得到，避免投影侧维护周态状态。
 */
@Component
public class GetInspectionStep4QueryHandler
        implements QueryHandler<GetInspectionStep4Query, InspectionStep4Summary> {

    private final InspectionStatsRepository repository;
    private final Clock clock;

    public GetInspectionStep4QueryHandler(InspectionStatsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public InspectionStep4Summary handle(GetInspectionStep4Query query) {
        return repository.findStep4Summary(
                InspectionWeek.weekStart(InspectionWeek.currentWeekOf(clock)));
    }
}
