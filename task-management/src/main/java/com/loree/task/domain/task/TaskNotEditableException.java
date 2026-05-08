package com.loree.task.domain.task;

import com.loree.shared.domain.DomainException;

/**
 * 任务非 {@link TaskStatus#TODO} 状态，编辑被拒绝。
 *
 * <p>API 接口设计文档 §S2.3 规定：{@code PUT /api/v1/tasks/{taskId}} 仅在
 * {@link TaskStatus#TODO} 状态下允许；其他状态下编辑会改变已被启动 / 评审
 * 中的任务上下文，可能让审核记录失真。
 *
 * <p>该异常在应用层 {@code EditTaskCommandHandler} 中按"当前任务状态"显式抛出，
 * 不与聚合内 {@link IllegalStateTransitionException}（40903，状态机转移非法）
 * 混用：前者是"使用规则"，后者是"聚合不变量"，错误码与排查路径都不同。
 *
 * <p>映射为 HTTP {@code 409} + 错误码 {@code 40904}（见
 * {@code ErrorCode#TASK_NOT_EDITABLE}）。
 */
public final class TaskNotEditableException extends DomainException {

    private final TaskId taskId;
    private final TaskStatus currentStatus;

    public TaskNotEditableException(TaskId taskId, TaskStatus currentStatus) {
        super("任务 %s 当前状态 %s，仅 TODO 态允许编辑".formatted(taskId, currentStatus));
        this.taskId = taskId;
        this.currentStatus = currentStatus;
    }

    public TaskId taskId() {
        return taskId;
    }

    public TaskStatus currentStatus() {
        return currentStatus;
    }
}
