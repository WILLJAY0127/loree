package com.loree.task.application.query;

import com.loree.shared.cqrs.QueryHandler;
import com.loree.task.domain.project.ProjectNotFoundException;
import com.loree.task.infrastructure.projection.ProjectViewRepository;
import org.springframework.stereotype.Component;

/**
 * {@link GetProjectByIdQuery} 处理器。
 *
 * <p>行不存在时抛 {@link ProjectNotFoundException}，由全局异常处理器映射为
 * HTTP 404 + 错误码 40404。
 */
@Component
public class GetProjectByIdQueryHandler implements QueryHandler<GetProjectByIdQuery, ProjectView> {

    private final ProjectViewRepository repository;

    public GetProjectByIdQueryHandler(ProjectViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public ProjectView handle(GetProjectByIdQuery query) {
        return repository.findById(query.projectId())
                .orElseThrow(() -> new ProjectNotFoundException(query.projectId()));
    }
}
