package com.loree.review.application.command;

import java.util.Objects;
import java.util.UUID;

public record CompleteReviewCommand(
        UUID scheduleId,
        String mastery,
        String note
) {

    public CompleteReviewCommand {
        Objects.requireNonNull(scheduleId, "scheduleId 不可为 null");
        Objects.requireNonNull(mastery, "mastery 不可为 null");
    }
}
