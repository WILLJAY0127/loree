package com.loree.task.application.query;

import com.loree.shared.cqrs.QueryHandler;
import com.loree.task.domain.task.TaskNotFoundException;
import com.loree.task.infrastructure.projection.TaskViewRepository;
import org.springframework.stereotype.Component;

/**
 * {@link GetTaskDetailQuery} 处理器。
 *
 * <p>行不存在时抛 {@link TaskNotFoundException}，由
 * {@code TaskExceptionHandler} 映射为 HTTP 404 + 错误码 40402。
 */
@Component
public class GetTaskDetailQueryHandler implements QueryHandler<GetTaskDetailQuery, TaskDetailView> {

    private final TaskViewRepository repository;

    public GetTaskDetailQueryHandler(TaskViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public TaskDetailView handle(GetTaskDetailQuery query) {
        return repository.findDetailById(query.taskId())
                .orElseThrow(() -> new TaskNotFoundException(query.taskId()));
    }
}
