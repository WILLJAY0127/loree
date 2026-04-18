package com.loree.review.domain.schedule;

import com.loree.shared.domain.ValueObject;

/**
 * 复习笔记（≤ 200 字，PRD R6）。
 */
public record ReviewNote(String value) implements ValueObject {

    public static final int MAX_LENGTH = 200;

    public ReviewNote {
        if (value == null) {
            throw new IllegalArgumentException("ReviewNote 不可为 null，请用 ReviewNote.empty()");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("复习笔记最长 " + MAX_LENGTH + " 字");
        }
    }

    public static ReviewNote empty() {
        return new ReviewNote("");
    }

    public static ReviewNote ofNullable(String raw) {
        if (raw == null || raw.isBlank()) {
            return empty();
        }
        return new ReviewNote(raw.trim());
    }

    public boolean isEmpty() {
        return value.isEmpty();
    }
}
