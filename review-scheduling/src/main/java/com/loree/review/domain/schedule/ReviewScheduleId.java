package com.loree.review.domain.schedule;

import com.loree.shared.domain.ValueObject;

import java.util.UUID;

/**
 * 复习调度聚合标识 —— 与知识点 ID 一一对应（单用户单库场景）。
 */
public record ReviewScheduleId(UUID value) implements ValueObject {

    public ReviewScheduleId {
        if (value == null) {
            throw new IllegalArgumentException("ReviewScheduleId 不可为 null");
        }
    }

    public static ReviewScheduleId of(UUID knowledgeId) {
        return new ReviewScheduleId(knowledgeId);
    }
}
