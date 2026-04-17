package com.loree.task.domain.project;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 指定 ID 的项目不存在（或已被删除）时抛出。
 *
 * <p>读模型 {@code project_view} 在收到 {@code ProjectDeleted} 投影后会物理删除对应行，
 * 因此"查不到" 等同于"此 ID 对应的项目在系统中不存在"。
 *
 * <p>映射错误码：{@code 40404}（HTTP 404 Not Found）。
 */
public class ProjectNotFoundException extends DomainException {

    private final UUID projectId;

    public ProjectNotFoundException(UUID projectId) {
        super("项目不存在：%s".formatted(projectId));
        this.projectId = projectId;
    }

    public UUID projectId() {
        return projectId;
    }
}
