package com.loree.task.domain.project;

import com.loree.shared.domain.DomainException;

/**
 * 试图在已被删除的项目上执行修改操作时抛出。
 *
 * <p>正常流程下上层命令处理器会先从读模型判定项目存在并返回 {@code 404}，本异常是"深防御"：
 * 万一命令处理器用事件流重建到删除状态仍然尝试修改，聚合会在这里兜底拒绝。
 */
public final class ProjectDeletedException extends DomainException {

    private final ProjectId projectId;

    public ProjectDeletedException(ProjectId projectId) {
        super("项目 %s 已被删除，不可再进行修改".formatted(projectId));
        this.projectId = projectId;
    }

    public ProjectId projectId() {
        return projectId;
    }
}
