package com.loree.review.application.query;

import com.loree.review.infrastructure.jdbc.ReviewQueryJdbcRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

@Component
public class GetReviewHistoryQueryHandler implements QueryHandler<GetReviewHistoryQuery, ReviewHistoryPageView> {

    private final ReviewQueryJdbcRepository repository;

    public GetReviewHistoryQueryHandler(ReviewQueryJdbcRepository repository) {
        this.repository = repository;
    }

    @Override
    public ReviewHistoryPageView handle(GetReviewHistoryQuery query) {
        return repository.findHistory(
                query.knowledgeId(),
                query.startDate(),
                query.endDate(),
                query.page(),
                query.size());
    }
}
