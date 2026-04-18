package com.loree.review.application.query;

import com.loree.shared.cqrs.Query;

public record GetTodayReviewsQuery() implements Query<TodayReviewListView> {
}
