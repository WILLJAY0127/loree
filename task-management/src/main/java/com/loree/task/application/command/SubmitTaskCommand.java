package com.loree.task.application.command;

import java.util.UUID;

/**
 * 提交任务评审（IN_PROGRESS → PENDING_REVIEW）。
 */
public record SubmitTaskCommand(UUID taskId) implements TaskCommand {

    public SubmitTaskCommand {
        if (taskId == null) {
            throw new IllegalArgumentException("SubmitTaskCommand.taskId 不可为 null");
        }
    }
}
