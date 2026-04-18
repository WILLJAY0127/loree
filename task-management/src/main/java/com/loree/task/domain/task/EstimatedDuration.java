package com.loree.task.domain.task;

import com.loree.shared.domain.ValueObject;

/**
 * 任务预估时长值对象（分钟）。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>{@value #MIN_MINUTES} &le; minutes &le; {@value #MAX_MINUTES}</li>
 * </ul>
 *
 * <p>上限 120 分钟（2 小时）来自 PRD 任务切分准则：单个任务必须能在一次专注段内
 * 完成，否则应继续拆分。超出此范围说明任务粒度过粗，命令在入口即被拒绝，避免
 * 产生"永远无法 complete"的僵尸任务。
 */
public record EstimatedDuration(int minutes) implements ValueObject {

    public static final int MIN_MINUTES = 1;
    public static final int MAX_MINUTES = 120;

    public EstimatedDuration {
        if (minutes < MIN_MINUTES || minutes > MAX_MINUTES) {
            throw new IllegalArgumentException(
                    "预估时长必须在 [%d, %d] 分钟范围内（当前 %d）"
                            .formatted(MIN_MINUTES, MAX_MINUTES, minutes));
        }
    }

    public static EstimatedDuration of(int minutes) {
        return new EstimatedDuration(minutes);
    }
}
