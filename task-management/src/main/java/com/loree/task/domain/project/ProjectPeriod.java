package com.loree.task.domain.project;

import com.loree.shared.domain.ValueObject;

/**
 * 项目周期描述值对象（可选字段，自由文本如 {@code "12 周"}、{@code "2026Q2"}）。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null（未设置周期时用 null 引用表达）</li>
 *   <li>去首尾空白后长度 &le; {@value #MAX_LENGTH}</li>
 * </ul>
 */
public record ProjectPeriod(String value) implements ValueObject {

    public static final int MAX_LENGTH = 100;

    public ProjectPeriod {
        if (value == null) {
            throw new IllegalArgumentException("ProjectPeriod.value 不可为 null；未设置周期时请使用 null 引用");
        }
        value = value.trim();
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "项目周期长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, value.length()));
        }
    }

    /**
     * 把可能为 null / 空白的原始字符串规整为 {@code ProjectPeriod} 或 {@code null}。
     */
    public static ProjectPeriod ofNullable(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : new ProjectPeriod(trimmed);
    }

    @Override
    public String toString() {
        return value;
    }
}
