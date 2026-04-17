package com.loree.task.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * 修改项目周期命令。
 *
 * <p>{@code newPeriod} 语义与 {@link ChangeProjectGoalCommand#newGoal} 一致：
 * {@code null} / 空白 → 清空；非空 → 设置。
 */
public record ChangeProjectPeriodCommand(UUID projectId, String newPeriod) implements ProjectCommand {

    public ChangeProjectPeriodCommand {
        Objects.requireNonNull(projectId, "projectId 不可为 null");
    }
}
