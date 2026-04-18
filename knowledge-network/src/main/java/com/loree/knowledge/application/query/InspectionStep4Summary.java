package com.loree.knowledge.application.query;

/**
 * 巡检 Step4 摘要（本周统计与整体网络状态）。
 *
 * <p>对齐 API §S3.4：{@code GET /api/v1/inspections/step4}。
 *
 * <h3>字段语义</h3>
 * <ul>
 *   <li>{@code activeCount / archivedCount / linkCount / orphanCount} —— 来自
 *       {@code knowledge_network_stats} 投影</li>
 *   <li>{@code weekNewCount} —— 本周新增活跃知识点数（Query 时计算，不走投影）</li>
 *   <li>{@code weekNewLinkCount} —— 本周新增关联数（Query 时计算，不走投影）</li>
 * </ul>
 *
 * <p>{@code last_inspection_at} 在 {@link InspectionStatusView} 中暴露，这里不重复。
 */
public record InspectionStep4Summary(
        long activeCount,
        long archivedCount,
        long linkCount,
        long orphanCount,
        long weekNewCount,
        long weekNewLinkCount
) {}
