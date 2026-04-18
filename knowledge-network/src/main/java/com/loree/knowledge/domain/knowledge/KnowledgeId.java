package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.ValueObject;

import java.util.Objects;
import java.util.UUID;

/**
 * 知识点唯一标识。
 *
 * <p>强类型 UUID 包装，避免与 TaskId / ProjectId / KnowledgeLinkId 等其它
 * 聚合 ID 在参数中混淆。
 */
public record KnowledgeId(UUID value) implements ValueObject {

    public KnowledgeId {
        Objects.requireNonNull(value, "KnowledgeId.value 不可为 null");
    }

    public static KnowledgeId newId() {
        return new KnowledgeId(UUID.randomUUID());
    }

    public static KnowledgeId of(UUID value) {
        return new KnowledgeId(value);
    }

    public static KnowledgeId of(String uuidString) {
        return new KnowledgeId(UUID.fromString(uuidString));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
