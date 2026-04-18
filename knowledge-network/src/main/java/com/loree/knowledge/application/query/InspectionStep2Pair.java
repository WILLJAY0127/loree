package com.loree.knowledge.application.query;

import java.util.List;
import java.util.UUID;

/**
 * 巡检 Step2 行（关联推荐对）。
 *
 * <p>对齐 API §S3.4：{@code GET /api/v1/inspections/step2}。{@code alreadyLinked}
 * 始终为 {@code false}——SQL 侧已过滤已关联对；字段保留是为响应 schema 与文档对齐。
 *
 * <p>对 (A,B) 保持 {@code A.id < B.id} 的对称去重顺序；{@code commonTags} 为二者
 * 标签的有序交集。
 */
public record InspectionStep2Pair(
        UUID fromId,
        String fromContent,
        UUID toId,
        String toContent,
        List<String> commonTags,
        boolean alreadyLinked
) {}
