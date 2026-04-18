package com.loree.knowledge.application.query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 知识点列表条目 DTO（对齐 API 接口设计文档 §S3.3 GET /api/v1/knowledge）。
 *
 * <h3>设计权衡</h3>
 * <ul>
 *   <li>字段全部为原始 / 基础类型，不嵌套 {@code KnowledgeId} / {@code Priority} 等值对象，
 *       避免 Jackson 嵌套序列化（参考 {@code TaskBoardView} 的思路）</li>
 *   <li>{@code priority} 用 {@link String}，与 DB 列 {@code VARCHAR(10)} 对齐，
 *       避免 Jackson 枚举序列化的大小写 / 别名风险</li>
 *   <li>{@code tags} 直接用 {@code List<String>}，由 Repository 端完成 JSONB 反序列化</li>
 *   <li>{@code taskId} 可为 {@code null}（独立创建场景）—— Jackson 全局
 *       {@code Include.NON_NULL} 会省略该键</li>
 *   <li>列表视图不展示 {@code linkedIds} / {@code reviewNotes}，这两个字段只在
 *       {@link KnowledgeDetailView} 暴露</li>
 * </ul>
 */
public record KnowledgeListItem(
        UUID knowledgeId,
        UUID taskId,
        UUID projectId,
        String projectName,
        String content,
        List<String> tags,
        String priority,
        int linkCount,
        boolean isArchived,
        Instant createdAt,
        Instant updatedAt
) {
}
