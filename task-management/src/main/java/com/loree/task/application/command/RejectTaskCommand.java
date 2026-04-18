package com.loree.task.application.command;

import java.util.UUID;

/**
 * 评审驳回（PENDING_REVIEW → REJECTED）。
 *
 * <p>{@code reason} 承载原始字符串，由 {@code RejectTaskCommandHandler} 在执行阶段
 * 包装为 {@code RejectReason} 值对象（触发深度校验：非空、≤ 500 字符）。
 */
public record RejectTaskCommand(UUID taskId, String reason) implements TaskCommand {

    public RejectTaskCommand {
        if (taskId == null) {
            throw new IllegalArgumentException("RejectTaskCommand.taskId 不可为 null");
        }
        if (reason == null) {
            throw new IllegalArgumentException("RejectTaskCommand.reason 不可为 null");
        }
    }
}
