package com.loree.review.application.command;

import java.time.LocalDate;

/**
 * POST /api/v1/reviews/{scheduleId}/complete 响应 data 区。
 */
public record CompleteReviewResult(
        boolean priorityChanged,
        String oldPriority,
        String newPriority,
        LocalDate nextReviewDate
) {
}
