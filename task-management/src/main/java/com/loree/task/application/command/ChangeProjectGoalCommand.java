package com.loree.task.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * 修改项目目标命令。
 *
 * <p>{@code newGoal} 语义：
 * <ul>
 *   <li>{@code null} 或空白字符串 → 清空目标（Handler 用 {@code ProjectGoal.ofNullable} 规整）</li>
 *   <li>非空值 → 设置 / 替换目标</li>
 * </ul>
 */
public record ChangeProjectGoalCommand(UUID projectId, String newGoal) implements ProjectCommand {

    public ChangeProjectGoalCommand {
        Objects.requireNonNull(projectId, "projectId 不可为 null");
    }
}
