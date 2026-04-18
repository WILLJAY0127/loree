package com.loree.task.application.command;

import java.util.UUID;

/**
 * 开始任务（TODO → IN_PROGRESS）。
 */
public record StartTaskCommand(UUID taskId) implements TaskCommand {

    public StartTaskCommand {
        if (taskId == null) {
            throw new IllegalArgumentException("StartTaskCommand.taskId 不可为 null");
        }
    }
}
