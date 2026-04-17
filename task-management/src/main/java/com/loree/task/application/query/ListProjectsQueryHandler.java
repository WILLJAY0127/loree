package com.loree.task.application.query;

import com.loree.shared.cqrs.QueryHandler;
import com.loree.task.infrastructure.projection.ProjectViewRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * {@link ListProjectsQuery} 处理器：直接读 {@code project_view} 投影表。
 *
 * <p>纯读操作，不加 {@code @Transactional}；JDBC 连接池 + PG 默认隔离级别
 * （READ COMMITTED）足够保证"读到已提交的投影结果"。
 */
@Component
public class ListProjectsQueryHandler implements QueryHandler<ListProjectsQuery, List<ProjectView>> {

    private final ProjectViewRepository repository;

    public ListProjectsQueryHandler(ProjectViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<ProjectView> handle(ListProjectsQuery query) {
        return repository.findAll();
    }
}
