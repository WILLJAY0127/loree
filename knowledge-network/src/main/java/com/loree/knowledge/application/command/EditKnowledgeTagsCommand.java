package com.loree.knowledge.application.command;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 整体替换知识点标签集合。仅 ACTIVE 态可用；集合相等时 Handler 端 no-op。
 *
 * <p>标签数量硬约束 [1, 3] 由 {@code TagSet} 值对象在 Handler 内构造时抛
 * {@code IllegalArgumentException}；Web 层映射 422。
 */
public record EditKnowledgeTagsCommand(
        UUID knowledgeId,
        List<String> tagNames
) implements KnowledgeCommand {

    public EditKnowledgeTagsCommand {
        Objects.requireNonNull(knowledgeId, "knowledgeId 不可为 null");
        Objects.requireNonNull(tagNames, "tagNames 不可为 null");
        tagNames = List.copyOf(tagNames);
    }
}
