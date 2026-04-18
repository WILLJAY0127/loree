package com.loree.review.domain.schedule;

import com.loree.shared.domain.DomainException;

import java.time.LocalDate;
import java.util.UUID;

public final class ReviewNotYetDueException extends DomainException {

    public ReviewNotYetDueException(UUID knowledgeId, LocalDate nextReviewDate, LocalDate today) {
        super("knowledgeId=%s 尚未到复习日：nextReviewDate=%s，today=%s".formatted(
                knowledgeId, nextReviewDate, today));
    }
}
