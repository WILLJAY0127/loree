package com.loree.task.domain.project;

import com.loree.shared.domain.ValueObject;

import java.util.Objects;
import java.util.UUID;

/**
 * 项目唯一标识。
 *
 * <p>强类型 UUID 包装，避免与 TaskId / KnowledgeId 等其它聚合 ID 在参数中混淆。
 */
public record ProjectId(UUID value) implements ValueObject {

    public ProjectId {
        Objects.requireNonNull(value, "ProjectId.value 不可为 null");
    }

    public static ProjectId newId() {
        return new ProjectId(UUID.randomUUID());
    }

    public static ProjectId of(UUID value) {
        return new ProjectId(value);
    }

    public static ProjectId of(String uuidString) {
        return new ProjectId(UUID.fromString(uuidString));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
