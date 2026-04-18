package com.loree.review.domain.schedule;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

public final class ReviewScheduleNotFoundException extends DomainException {

    public ReviewScheduleNotFoundException(UUID knowledgeId) {
        super("未找到复习调度：knowledgeId=" + knowledgeId);
    }
}
