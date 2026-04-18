package com.loree.knowledge.application.query;

import java.util.List;
import java.util.UUID;

/**
 * 详情页中"关联的知识点"单条记录 DTO。
 *
 * <p>由 {@code knowledge_link_view} 读出：端点的 {@code content} / {@code tags} 在 link_view
 * 中已冗余存储（由 M2 Block C2 的 projector 维护），避免再次 JOIN 回 list_view。
 * {@code linkId} 让前端可以直接发起"删除关联"命令而无需额外的端点换边查询。
 */
public record LinkedKnowledgeView(
        UUID knowledgeId,
        String content,
        List<String> tags,
        UUID linkId
) {
}
