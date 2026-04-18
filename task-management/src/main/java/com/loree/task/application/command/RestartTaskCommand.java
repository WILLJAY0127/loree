package com.loree.task.application.command;

import java.util.UUID;

/**
 * 重新开始任务（REJECTED → IN_PROGRESS）。
 *
 * <p>聚合不会清空 {@code lastRejectReason}，保留历史驳回痕迹便于审计。
 */
public record RestartTaskCommand(UUID taskId) implements TaskCommand {

    public RestartTaskCommand {
        if (taskId == null) {
            throw new IllegalArgumentException("RestartTaskCommand.taskId 不可为 null");
        }
    }
}
