package com.loree.task.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * 删除项目命令。
 *
 * <p>Handler 在调用 {@code Project.delete()} 前会通过 {@code TaskExistenceChecker}
 * 检查项目下是否还有任务，有则抛 {@code ProjectHasTasksException}。
 */
public record DeleteProjectCommand(UUID projectId) implements ProjectCommand {

    public DeleteProjectCommand {
        Objects.requireNonNull(projectId, "projectId 不可为 null");
    }
}
