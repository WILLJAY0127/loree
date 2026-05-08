package com.loree.task.application.query;

import com.loree.infra.web.PageView;
import com.loree.shared.cqrs.QueryHandler;
import com.loree.task.infrastructure.projection.TaskViewRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * {@link ListTasksPagedQuery} 处理器：把过滤 + 分页参数转交 Repository。
 *
 * <p>业务逻辑很薄：参数透传 + 把 count + page 拼成 {@link PageView}。
 */
@Component
public class ListTasksPagedQueryHandler implements QueryHandler<ListTasksPagedQuery, PageView<TaskBoardView>> {

    private final TaskViewRepository repository;

    public ListTasksPagedQueryHandler(TaskViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public PageView<TaskBoardView> handle(ListTasksPagedQuery query) {
        long total = repository.countBoardFiltered(
                query.projectId(), query.statuses(), query.isCarriedOver());
        if (total == 0) {
            return PageView.of(List.of(), query.page(), query.size(), 0);
        }
        List<TaskBoardView> rows = repository.findBoardFilteredPaged(
                query.projectId(),
                query.statuses(),
                query.isCarriedOver(),
                query.page(),
                query.size(),
                query.sortField(),
                query.sortDesc());
        return PageView.of(rows, query.page(), query.size(), total);
    }
}
