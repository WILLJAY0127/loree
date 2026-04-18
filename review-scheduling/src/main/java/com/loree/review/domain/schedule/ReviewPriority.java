package com.loree.review.domain.schedule;

import com.loree.shared.domain.ValueObject;

/**
 * 复习间隔表档位（与 M2 {@code Priority} 三档一一对应）。
 */
public enum ReviewPriority implements ValueObject {
    P1,
    P2,
    P3;

    public static ReviewPriority of(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("ReviewPriority 不可为 null");
        }
        return switch (raw.trim().toUpperCase()) {
            case "P1" -> P1;
            case "P2" -> P2;
            case "P3" -> P3;
            default -> throw new IllegalArgumentException("未知 ReviewPriority：" + raw);
        };
    }

    public ReviewPriority downgrade() {
        return switch (this) {
            case P1 -> P2;
            case P2 -> P3;
            case P3 -> P3;
        };
    }

    /** 更紧急（P1 最急） */
    public boolean moreUrgentThan(ReviewPriority other) {
        return this.ordinal() < other.ordinal();
    }

    public boolean lessUrgentThan(ReviewPriority other) {
        return this.ordinal() > other.ordinal();
    }
}
