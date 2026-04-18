package com.loree.knowledge.application.query;

import com.loree.shared.cqrs.Query;

/**
 * 巡检 Step4 查询（本周 + 整体网络健康摘要，对齐 API §S3.4
 * {@code GET /api/v1/inspections/step4}）。
 *
 * <p>无参：week_new_count / week_new_link_count 按 Query 时计算；其他整体统计读
 * {@code knowledge_network_stats} 投影。
 */
public record GetInspectionStep4Query() implements Query<InspectionStep4Summary> {}
