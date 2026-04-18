package com.loree.review.application.query;

import java.util.List;

public record ReviewHistoryPageView(
        List<ReviewHistoryItemView> content,
        int page,
        int size,
        long totalElements
) {

    public static ReviewHistoryPageView of(List<ReviewHistoryItemView> content,
                                           int page,
                                           int size,
                                           long totalElements) {
        return new ReviewHistoryPageView(content, page, size, totalElements);
    }
}
