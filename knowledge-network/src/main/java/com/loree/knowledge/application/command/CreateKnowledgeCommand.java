package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Priority;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 独立创建知识点（PRD K2 / API §S3.2 POST /api/v1/knowledge）。
 *
 * <p>"独立创建"场景：不关联任务、由精神即时"想到就沉"产生；聚合事件
 * {@code KnowledgeDeposited.taskId} 落为 null。追加沉淀（已完成任务再沉）
 * 将由 {@code AppendKnowledgeCommand} 处理；批量任务沉淀走 {@code DepositService}。
 *
 * <p>Handler 返回新创建的 {@code KnowledgeId}，供 Web 层写 201 Location 头。
 */
public record CreateKnowledgeCommand(
        UUID projectId,
        String content,
        List<String> tagNames,
        Priority priority
) {

    public CreateKnowledgeCommand {
        Objects.requireNonNull(projectId, "projectId 不可为 null");
        Objects.requireNonNull(content, "content 不可为 null");
        Objects.requireNonNull(tagNames, "tagNames 不可为 null");
        Objects.requireNonNull(priority, "priority 不可为 null");
        tagNames = List.copyOf(tagNames);
    }
}
