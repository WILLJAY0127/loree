package com.loree.task.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * 重命名项目命令。
 *
 * <p>name 深度校验（非空白、长度）由 {@code ProjectName} 构造器在 Handler 转换时执行。
 */
public record RenameProjectCommand(UUID projectId, String newName) implements ProjectCommand {

    public RenameProjectCommand {
        Objects.requireNonNull(projectId, "projectId 不可为 null");
        if (newName == null) {
            throw new IllegalArgumentException("newName 不可为 null");
        }
    }
}
