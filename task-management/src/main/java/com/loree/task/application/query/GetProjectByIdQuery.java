package com.loree.task.application.query;

import com.loree.shared.cqrs.Query;

import java.util.Objects;
import java.util.UUID;

/**
 * 按 ID 查询单个项目。
 *
 * <p>使用原始 UUID 而非 {@code ProjectId}：Query 是应用边界输入，贴近 HTTP / RPC
 * 协议层的原始类型更自然；Handler 内部若需转 VO 再做。
 */
public record GetProjectByIdQuery(UUID projectId) implements Query<ProjectView> {

    public GetProjectByIdQuery {
        Objects.requireNonNull(projectId, "GetProjectByIdQuery.projectId 不可为 null");
    }
}
