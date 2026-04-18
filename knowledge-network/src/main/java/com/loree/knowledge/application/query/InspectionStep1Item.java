package com.loree.knowledge.application.query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 巡检 Step1 行（本周新增知识点）。
 *
 * <p>对齐 API §S3.4：{@code GET /api/v1/inspections/step1}。仅返回活跃知识点，
 * 归档态在投影侧已 {@code is_archived = FALSE} 过滤。
 */
public record InspectionStep1Item(
        UUID knowledgeId,
        String content,
        List<String> tags,
        String priority,
        Instant createdAt
) {}
