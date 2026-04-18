package com.loree.knowledge.domain.inspection;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * InspectionSession 聚合的领域事件。
 *
 * <h3>事件（1）</h3>
 * <ul>
 *   <li>{@link Completed} —— 精神完成本周巡检。payload 携带 {@code weekOf}（ISO 周一日期）
 *       便于投影器判重 / 跨周查询；{@code occurredAt} 精确到事件触发时刻。</li>
 * </ul>
 *
 * <h3>跨 BC 订阅</h3>
 * 当前仅本 BC 的 {@code InspectionStatsProjector} 消费，用于刷新
 * {@code knowledge_network_stats.last_inspection_at}。P1 统计模块可订阅追踪完成率。
 */
public sealed interface InspectionEvent extends DomainEvent {

    InspectionSessionId sessionId();

    /** 本周 ISO 周一日期（UTC）。 */
    LocalDate weekOf();

    @EventType("InspectionCompleted")
    record Completed(
            UUID eventId,
            InspectionSessionId sessionId,
            LocalDate weekOf,
            Instant occurredAt
    ) implements InspectionEvent {

        public static Completed now(InspectionSessionId sessionId, LocalDate weekOf) {
            return new Completed(UUID.randomUUID(), sessionId, weekOf, Instant.now());
        }
    }
}
