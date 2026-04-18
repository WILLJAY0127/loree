package com.loree.knowledge.application.query;

import com.loree.knowledge.domain.inspection.InspectionWeek;
import com.loree.knowledge.infrastructure.projection.InspectionStatsRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

/**
 * {@link GetInspectionStep1Query} 处理器（Phase 3 / M2 块 E）。
 *
 * <p>周起点由 {@link Clock} 推算为当前 ISO 周一 UTC 0 点；投影侧已过滤归档态。
 */
@Component
public class GetInspectionStep1QueryHandler
        implements QueryHandler<GetInspectionStep1Query, List<InspectionStep1Item>> {

    private final InspectionStatsRepository repository;
    private final Clock clock;

    public GetInspectionStep1QueryHandler(InspectionStatsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public List<InspectionStep1Item> handle(GetInspectionStep1Query query) {
        return repository.findStep1NewThisWeek(
                InspectionWeek.weekStart(InspectionWeek.currentWeekOf(clock)));
    }
}
