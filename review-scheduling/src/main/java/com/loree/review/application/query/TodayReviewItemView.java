package com.loree.review.application.query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TodayReviewItemView(
        UUID scheduleId,
        UUID knowledgeId,
        String projectName,
        String content,
        List<String> tags,
        String priority,
        int round,
        boolean isCompleted,
        String mastery,
        Instant completedAt
) {
}
