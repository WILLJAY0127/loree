package com.loree.knowledge.application.query;

import com.loree.knowledge.domain.inspection.InspectionWeek;
import com.loree.knowledge.infrastructure.projection.InspectionStatsRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;

/**
 * {@link GetInspectionStep2Query} 处理器（Phase 3 / M2 块 E）。
 *
 * <p>仅返回本周新增知识点与任意活跃知识点之间的、<b>尚未建立关联</b>的共同标签推荐对；
 * 已关联的对在 SQL 侧就被剔除。
 */
@Component
public class GetInspectionStep2QueryHandler
        implements QueryHandler<GetInspectionStep2Query, List<InspectionStep2Pair>> {

    private final InspectionStatsRepository repository;
    private final Clock clock;

    public GetInspectionStep2QueryHandler(InspectionStatsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public List<InspectionStep2Pair> handle(GetInspectionStep2Query query) {
        return repository.findStep2Pairs(
                InspectionWeek.weekStart(InspectionWeek.currentWeekOf(clock)));
    }
}
