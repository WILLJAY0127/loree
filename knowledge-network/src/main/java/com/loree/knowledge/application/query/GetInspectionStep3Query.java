package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

import java.util.List;

/**
 * 巡检 Step3 查询（孤岛知识点，对齐 API §S3.4 {@code GET /api/v1/inspections/step3}）。
 *
 * <p>无参：活跃知识点中 {@code link_count = 0} 的行，按 {@code created_at ASC} 排序
 * （最老未关联的优先浮出）。
 */
public record GetInspectionStep3Query() implements Query<List<InspectionStep3Item>> {}
