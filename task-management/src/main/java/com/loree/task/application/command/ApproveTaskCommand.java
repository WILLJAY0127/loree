package com.loree.task.application.command;

import java.util.UUID;

/**
 * 评审通过（PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE）。
 *
 * <p>"通过"并不立即进入 DONE —— 必须等知识点沉淀完成才由 M3 的 Deposit BC
 * 触发最终 DONE 转移。
 */
public record ApproveTaskCommand(UUID taskId) implements TaskCommand {

    public ApproveTaskCommand {
        if (taskId == null) {
            throw new IllegalArgumentException("ApproveTaskCommand.taskId 不可为 null");
        }
    }
}
