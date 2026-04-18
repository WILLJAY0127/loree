package com.loree.knowledge.application.query;

import com.loree.knowledge.infrastructure.projection.InspectionStatsRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * {@link GetInspectionStep3Query} 处理器（Phase 3 / M2 块 E）。
 *
 * <p>不依赖周界：取当前所有 {@code is_archived = FALSE} 且 {@code link_count = 0}
 * 的知识点；按 {@code created_at ASC} 排序。
 */
@Component
public class GetInspectionStep3QueryHandler
        implements QueryHandler<GetInspectionStep3Query, List<InspectionStep3Item>> {

    private final InspectionStatsRepository repository;

    public GetInspectionStep3QueryHandler(InspectionStatsRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<InspectionStep3Item> handle(GetInspectionStep3Query query) {
        return repository.findStep3Orphans();
    }
}
