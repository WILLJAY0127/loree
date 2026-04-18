package com.loree.review.application.query;

import com.loree.review.infrastructure.jdbc.ReviewQueryJdbcRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

@Component
public class GetTodayReviewsQueryHandler implements QueryHandler<GetTodayReviewsQuery, TodayReviewListView> {

    private final ReviewQueryJdbcRepository repository;
    private final Clock clock;

    public GetTodayReviewsQueryHandler(ReviewQueryJdbcRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public TodayReviewListView handle(GetTodayReviewsQuery query) {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        return repository.findTodayReviewList(today);
    }
}
