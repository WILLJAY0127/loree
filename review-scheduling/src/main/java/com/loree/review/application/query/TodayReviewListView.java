package com.loree.review.application.query;

import java.time.LocalDate;
import java.util.List;

public record TodayReviewListView(
        LocalDate date,
        long totalCount,
        long completedCount,
        List<TodayReviewItemView> items
) {
}
