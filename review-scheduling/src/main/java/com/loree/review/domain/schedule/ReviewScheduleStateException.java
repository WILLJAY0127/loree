package com.loree.review.domain.schedule;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

public final class ReviewScheduleStateException extends DomainException {

    public ReviewScheduleStateException(UUID knowledgeId, String action) {
        super("knowledgeId=%s 不允许操作：%s".formatted(knowledgeId, action));
    }
}
