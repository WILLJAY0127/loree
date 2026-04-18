package com.loree.task.domain.task;

import com.loree.shared.domain.ValueObject;

/**
 * 验收标准值对象。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>非 null、去首尾空白后非空</li>
 *   <li>字符长度 &le; {@value #MAX_LENGTH}</li>
 * </ul>
 *
 * <p>"任务完成必须满足的可观察结果"，是 Task 聚合的核心字段之一：
 * <ul>
 *   <li>驱动"完成态"的判定（人工核验时按此清单逐条打钩）</li>
 *   <li>驳回时的参考：评审人可依据验收标准指出哪一条未达成</li>
 * </ul>
 * 因此不允许为空。上限 1000 给 Markdown / 多条清单留足空间。
 */
public record AcceptanceCriteria(String value) implements ValueObject {

    public static final int MAX_LENGTH = 1000;

    public AcceptanceCriteria {
        if (value == null) {
            throw new IllegalArgumentException("验收标准不可为 null");
        }
        value = value.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("验收标准不可为空白");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "验收标准长度不可超过 %d（当前 %d）".formatted(MAX_LENGTH, value.length()));
        }
    }

    public static AcceptanceCriteria of(String raw) {
        return new AcceptanceCriteria(raw);
    }

    @Override
    public String toString() {
        return value;
    }
}
