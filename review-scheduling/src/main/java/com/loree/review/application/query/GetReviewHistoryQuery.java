package com.loree.review.application.query;

import com.loree.shared.cqrs.Query;

import java.time.LocalDate;
import java.util.UUID;

public record GetReviewHistoryQuery(
        UUID knowledgeId,
        LocalDate startDate,
        LocalDate endDate,
        int page,
        int size
) implements Query<ReviewHistoryPageView> {

    public GetReviewHistoryQuery {
        if (page < 0) {
            throw new IllegalArgumentException("page 不可为负");
        }
        if (size <= 0 || size > 100) {
            throw new IllegalArgumentException("size 须在 1~100 之间");
        }
    }
}
