package com.loree.knowledge.application.query;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 巡检状态视图（{@code GET /api/v1/inspections/current}）。
 *
 * <h3>字段</h3>
 * <ul>
 *   <li>{@code weekOf} —— 当前"周"的 ISO 周一日期（UTC）</li>
 *   <li>{@code isCompleted} —— 本周是否已完成巡检（即 {@code last_inspection_at} 是否在本周内）</li>
 *   <li>{@code lastInspectionAt} —— 最近一次巡检完成时刻；从未巡检过则为 {@code null}</li>
 * </ul>
 */
public record InspectionStatusView(
        LocalDate weekOf,
        boolean isCompleted,
        Instant lastInspectionAt
) {}
