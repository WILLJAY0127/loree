package com.loree.knowledge.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * 恢复已归档知识点。仅 ARCHIVED 态可用；否则抛 {@code KnowledgeStateException}。
 */
public record RestoreKnowledgeCommand(UUID knowledgeId) implements KnowledgeCommand {

    public RestoreKnowledgeCommand {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
    }
}
