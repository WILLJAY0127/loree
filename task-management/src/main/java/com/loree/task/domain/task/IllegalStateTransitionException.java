package com.loree.task.domain.task;

import com.loree.shared.domain.DomainException;

/**
 * 非法的任务状态转移。
 *
 * <p>当命令方法（{@code start / submit / approve / reject / restart / complete}）在
 * 错误的源状态被调用时抛出。例如：
 * <ul>
 *   <li>对 {@code DONE} 任务再调用 {@code start}</li>
 *   <li>对 {@code PENDING_REVIEW} 任务调用 {@code restart}（应先走 reject）</li>
 * </ul>
 *
 * <p>这是"聚合不变量被违反"而非"请求非法"，所以归类为 {@link DomainException}：
 * 全局异常处理器会映射为 {@code 409 Conflict}，提示前端状态机已陈旧需刷新。
 */
public final class IllegalStateTransitionException extends DomainException {

    private final TaskId taskId;
    private final TaskStatus currentStatus;
    private final String attemptedAction;

    public IllegalStateTransitionException(TaskId taskId,
                                           TaskStatus currentStatus,
                                           String attemptedAction) {
        super("任务 %s 当前状态 %s，不允许执行 %s".formatted(taskId, currentStatus, attemptedAction));
        this.taskId = taskId;
        this.currentStatus = currentStatus;
        this.attemptedAction = attemptedAction;
    }

    public TaskId taskId() {
        return taskId;
    }

    public TaskStatus currentStatus() {
        return currentStatus;
    }

    public String attemptedAction() {
        return attemptedAction;
    }
}
