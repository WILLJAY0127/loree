package com.loree.task.domain.task;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 指定 ID 的任务不存在（或从未创建）时抛出。
 *
 * <p>检测途径：{@link AbstractTaskModifyCommandHandler} 加载事件流为空即视为不存在。
 * M2.2 阶段任务无"删除"概念（只会推进到 DONE 终态），因此"查不到事件" =
 * "任务从未被创建"。
 *
 * <p>映射错误码：{@code 40402}（HTTP 404 Not Found）。
 */
public class TaskNotFoundException extends DomainException {

    private final UUID taskId;

    public TaskNotFoundException(UUID taskId) {
        super("任务不存在：%s".formatted(taskId));
        this.taskId = taskId;
    }

    public UUID taskId() {
        return taskId;
    }
}
