package com.loree.task.application.query;

import com.loree.shared.cqrs.Query;

import java.util.Objects;
import java.util.UUID;

/**
 * 查询单个任务详情。
 *
 * <p>任务不存在时由 {@code GetTaskDetailQueryHandler} 抛
 * {@code TaskNotFoundException}，映射为 HTTP 404 / 40402。
 */
public record GetTaskDetailQuery(UUID taskId) implements Query<TaskDetailView> {

    public GetTaskDetailQuery {
        Objects.requireNonNull(taskId, "GetTaskDetailQuery.taskId 不可为 null");
    }
}
