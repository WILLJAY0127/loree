package com.loree.knowledge.application.query;

import java.util.List;
import java.util.UUID;

/**
 * 巡检 Step3 行（孤岛知识点）。
 *
 * <p>对齐 API §S3.4：{@code GET /api/v1/inspections/step3}。
 *
 * <h3>{@code reason} 枚举</h3>
 * <ul>
 *   <li>{@link #REASON_NO_LINKS} —— 无任何关联（link_count=0）</li>
 *   <li>{@link #REASON_NO_TAGS} —— 无标签（理论上不应出现，因沉淀强制 1-3 个标签）</li>
 * </ul>
 * 当同时满足两种（无标签 + 无关联）时，优先报 {@code NO_TAGS}——更严重的结构性问题。
 */
public record InspectionStep3Item(
        UUID knowledgeId,
        String content,
        List<String> tags,
        String priority,
        int linkCount,
        String reason
) {
    public static final String REASON_NO_LINKS = "NO_LINKS";
    public static final String REASON_NO_TAGS = "NO_TAGS";
}
