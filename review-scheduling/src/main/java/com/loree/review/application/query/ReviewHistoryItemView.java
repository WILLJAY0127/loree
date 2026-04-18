package com.loree.review.application.query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ReviewHistoryItemView(
        UUID recordId,
        UUID knowledgeId,
        Instant completedAt,
        LocalDate scheduledDate,
        String mastery,
        String note
) {
}
