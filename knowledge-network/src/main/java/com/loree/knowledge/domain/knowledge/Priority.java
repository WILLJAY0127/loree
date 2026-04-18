package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.ValueObject;

/**
 * 知识点优先级（PRD K4 固定三档）。
 *
 * <h3>档位含义</h3>
 * <ul>
 *   <li>{@link #P1} —— 高危遗忘：错题 / 难点 / 新学，需短期高频复习</li>
 *   <li>{@link #P2} —— 中等掌握：理解但不熟练，常规节奏复习</li>
 *   <li>{@link #P3} —— 已较牢固：低频复习，主要用于防遗忘</li>
 * </ul>
 *
 * <p>枚举天然 immutable + 值相等，实现 {@link ValueObject} 只是语义标注，
 * 方便 ArchUnit 一类的架构检查扫描值对象分布。
 */
public enum Priority implements ValueObject {

    P1,
    P2,
    P3;

    public static Priority of(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Priority 不可为 null");
        }
        return switch (raw.trim().toUpperCase()) {
            case "P1" -> P1;
            case "P2" -> P2;
            case "P3" -> P3;
            default -> throw new IllegalArgumentException("未知 Priority：%s".formatted(raw));
        };
    }
}
