package com.loree.task.domain.task;

import com.loree.shared.domain.DomainException;

import java.time.Instant;

/**
 * 任务截止时间不可早于当前时刻时抛出。
 *
 * <p>该约束由命令入口（{@code CreateTaskCommand} / {@code ChangeDueAtCommand}）执行，
 * 聚合层不做校验——事件重放时历史 dueAt 可能在过去，聚合不应拒绝回放。
 *
 * <p>虽然继承自 {@link DomainException}，但在 HTTP 映射层被视为"参数错误"而非业务冲突，
 * 映射为 {@code 40002 / 400 Bad Request}（详见 {@code TaskExceptionHandler}）。
 */
public class DueAtInPastException extends DomainException {

    private final Instant requestedDueAt;

    public DueAtInPastException(Instant requestedDueAt) {
        super("截止时间必须晚于当前时刻：%s".formatted(requestedDueAt));
        this.requestedDueAt = requestedDueAt;
    }

    public Instant requestedDueAt() {
        return requestedDueAt;
    }
}
