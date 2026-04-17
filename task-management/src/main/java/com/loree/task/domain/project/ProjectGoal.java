package com.loree.task.domain.project;

import com.loree.shared.domain.ValueObject;

/**
 * 项目目标描述值对象（可选字段）。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null（用 {@code null} 表示"未设置目标"时，使用方应以引用 null 表达，
 *       不要构造一个空 ProjectGoal 实例）</li>
 *   <li>去首尾空白后长度 &le; {@value #MAX_LENGTH}</li>
 * </ul>
 *
 * <p>约定：空串通过 {@link #ofNullable(String)} 被规整为 {@code null}，降低下游判空歧义。
 */
public record ProjectGoal(String value) implements ValueObject {

    public static final int MAX_LENGTH = 500;

    public ProjectGoal {
        if (value == null) {
            throw new IllegalArgumentException("ProjectGoal.value 不可为 null；未设置目标时请使用 null 引用");
        }
        value = value.trim();
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "项目目标长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, value.length()));
        }
    }

    /**
     * 把可能为 null / 空白的原始字符串规整为 {@code ProjectGoal} 或 {@code null}。
     * 供 Controller / 反序列化层入口使用。
     */
    public static ProjectGoal ofNullable(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : new ProjectGoal(trimmed);
    }

    @Override
    public String toString() {
        return value;
    }
}
