package com.loree.knowledge.application.command;

import java.util.Objects;
import java.util.UUID;

/**
 * 修改知识点内容摘要。仅 ACTIVE 态可用；内容未变化时 Handler 端 no-op。
 */
public record EditKnowledgeContentCommand(
        UUID knowledgeId,
        String newContent
) implements KnowledgeCommand {

    public EditKnowledgeContentCommand {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
        Objects.requireNonNull(newContent, "newContent 不可为 null");
    }
}
