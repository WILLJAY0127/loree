package com.loree.knowledge.application.query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 知识点详情查询 DTO（对齐 API 接口设计文档 §S3.3 GET /api/v1/knowledge/{id}）。
 *
 * <p>相比 {@link KnowledgeListItem} 多出三条字段：
 * <ul>
 *   <li>{@code linkedKnowledge} —— 关联知识点列表（内容 + 标签 + linkId），由 link_view 投影</li>
 *   <li>{@code reviewNotes} —— 复习笔记历史，M3 ReviewScheduling 经 {@code KnowledgeReviewRecordedEvent} 回写</li>
 *   <li>{@code archivedAt} —— 归档时间（{@code isArchived=false} 时为 null）</li>
 * </ul>
 *
 * <p>详情页不展示 {@code linkCount}（前端可由 {@code linkedKnowledge.size()} 得出），
 * 避免数据冗余带来的不一致风险。
 */
public record KnowledgeDetailView(
        UUID knowledgeId,
        UUID taskId,
        UUID projectId,
        String projectName,
        String content,
        List<String> tags,
        String priority,
        boolean isArchived,
        List<LinkedKnowledgeView> linkedKnowledge,
        List<KnowledgeReviewNoteItem> reviewNotes,
        Instant createdAt,
        Instant updatedAt,
        Instant archivedAt
) {
}
