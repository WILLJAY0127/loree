package com.loree.task.domain.project;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 尝试删除存在关联任务的项目时抛出。
 *
 * <p>跨聚合约束：{@code Project} 聚合不持有 Task 列表，由 Application 层通过
 * {@code TaskExistenceChecker} 端口判定。违反时抛出本异常，提示用户先处理任务。
 *
 * <p>映射错误码：{@code 40902}（HTTP 409 Conflict）。
 */
public class ProjectHasTasksException extends DomainException {

    private final UUID projectId;

    public ProjectHasTasksException(UUID projectId) {
        super("项目 %s 下仍有任务，无法删除；请先处理或迁移关联任务".formatted(projectId));
        this.projectId = projectId;
    }

    public UUID projectId() {
        return projectId;
    }
}
