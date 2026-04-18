package com.loree.review.domain.schedule;

import com.loree.shared.domain.ValueObject;

/**
 * 身体自评掌握度（PRD R5）。
 */
public enum Mastery implements ValueObject {
    /** 会 */
    YES,
    /** 模糊 */
    HAZY,
    /** 不会 */
    NO;

    public static Mastery fromApiLabel(String label) {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("mastery 不可为空");
        }
        return switch (label.trim()) {
            case "会" -> YES;
            case "模糊" -> HAZY;
            case "不会" -> NO;
            default -> throw new IllegalArgumentException("未知 mastery：" + label);
        };
    }

    public String apiLabel() {
        return switch (this) {
            case YES -> "会";
            case HAZY -> "模糊";
            case NO -> "不会";
        };
    }
}
