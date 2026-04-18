package com.loree.knowledge.domain.link;

import com.loree.shared.domain.ValueObject;

import java.util.Objects;
import java.util.UUID;

/**
 * 知识关联唯一标识。
 *
 * <p>强类型 UUID 包装，与 {@code KnowledgeId} 区隔，避免在跨聚合方法参数中混用。
 */
public record KnowledgeLinkId(UUID value) implements ValueObject {

    public KnowledgeLinkId {
        Objects.requireNonNull(value, "KnowledgeLinkId.value 不可为 null");
    }

    public static KnowledgeLinkId newId() {
        return new KnowledgeLinkId(UUID.randomUUID());
    }

    public static KnowledgeLinkId of(UUID value) {
        return new KnowledgeLinkId(value);
    }

    public static KnowledgeLinkId of(String uuidString) {
        return new KnowledgeLinkId(UUID.fromString(uuidString));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
