package com.loree.review.domain.schedule;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

public final class ReviewAlreadyCompletedTodayException extends DomainException {

    public ReviewAlreadyCompletedTodayException(UUID knowledgeId) {
        super("knowledgeId=%s 今日已完成复习".formatted(knowledgeId));
    }
}
