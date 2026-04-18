package com.loree.task.application.query;

import com.loree.shared.cqrs.QueryHandler;
import com.loree.task.infrastructure.projection.TaskViewRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * {@link ListTasksQuery} 处理器。
 *
 * <p>读模型驱动：直接查 {@code task_board_view}，不触达聚合与事件。
 * 项目不存在 / 无任务的情况返回空列表（不抛异常）。
 */
@Component
public class ListTasksQueryHandler implements QueryHandler<ListTasksQuery, List<TaskBoardView>> {

    private final TaskViewRepository repository;

    public ListTasksQueryHandler(TaskViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<TaskBoardView> handle(ListTasksQuery query) {
        if (query.status() == null) {
            return repository.findBoardByProject(query.projectId());
        }
        return repository.findBoardByProjectAndStatus(
                query.projectId(), query.status().name());
    }
}
