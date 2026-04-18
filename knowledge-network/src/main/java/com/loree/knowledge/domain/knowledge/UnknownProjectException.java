package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 创建知识点时指定的 {@code projectId} 在 {@code project_view} 中不存在。
 *
 * <p>M2 不重复 M1 已有的 "PROJECT_NOT_FOUND"（40401）错误码语义：
 * Web 层映射该异常时仍使用 {@code PROJECT_NOT_FOUND → 404}。命名
 * 刻意避开与 M1 的 {@code ProjectNotFoundException} 同名，避免潜在的
 * import 混淆；两者语义等价但属各自 BC。
 */
public final class UnknownProjectException extends DomainException {

    private final UUID projectId;

    public UnknownProjectException(UUID projectId) {
        super("项目 %s 不存在或已删除，无法关联知识点".formatted(projectId));
        this.projectId = projectId;
    }

    public UUID projectId() {
        return projectId;
    }
}
