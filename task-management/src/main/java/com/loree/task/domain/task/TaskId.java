package com.loree.task.domain.task;

import com.loree.shared.domain.ValueObject;

import java.util.Objects;
import java.util.UUID;

/**
 * 任务唯一标识。
 *
 * <p>强类型 UUID 包装，避免与 ProjectId / KnowledgeId 等其它聚合 ID 在参数中混淆。
 */
public record TaskId(UUID value) implements ValueObject {

    public TaskId {
        Objects.requireNonNull(value, "TaskId.value 不可为 null");
    }

    public static TaskId newId() {
        return new TaskId(UUID.randomUUID());
    }

    public static TaskId of(UUID value) {
        return new TaskId(value);
    }

    public static TaskId of(String uuidString) {
        return new TaskId(UUID.fromString(uuidString));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
