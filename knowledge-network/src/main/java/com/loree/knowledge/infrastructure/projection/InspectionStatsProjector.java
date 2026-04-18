package com.loree.knowledge.infrastructure.projection;

import com.loree.knowledge.domain.inspection.InspectionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * {@link InspectionEvent} → {@code knowledge_network_stats.last_inspection_at} 投影器
 * （Phase 3 / M2 块 E）。
 *
 * <h3>职责边界</h3>
 * {@code knowledge_network_stats} 的其他字段：
 * <ul>
 *   <li>{@code active_count / archived_count} —— {@link KnowledgeViewProjector}（C1）维护</li>
 *   <li>{@code link_count / orphan_count} —— {@link KnowledgeLinkViewProjector}（C2）维护</li>
 *   <li>{@code week_new_count / week_new_link_count} —— 由 Query Handler 按时间窗口动态聚合，
 *       不做持久化投影，避免跨周滚动重置的复杂性</li>
 * </ul>
 * 本 Projector 只负责 {@code last_inspection_at}，职责与其他投影器严格不重叠。
 *
 * <h3>时机</h3>
 * AFTER_COMMIT 监听 {@link InspectionEvent.Completed}；时间戳直接取事件 {@code occurredAt}，
 * 避免"事件持久化时间"与"实际完成时间"不一致。
 */
@Component
class InspectionStatsProjector {

    private static final Logger log = LoggerFactory.getLogger(InspectionStatsProjector.class);

    private final InspectionStatsRepository repo;

    InspectionStatsProjector(InspectionStatsRepository repo) {
        this.repo = repo;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(InspectionEvent event) {
        if (event instanceof InspectionEvent.Completed e) {
            int rows = repo.updateLastInspectionAt(e.occurredAt());
            if (rows == 0) {
                log.warn("InspectionCompleted 投影跳过：knowledge_network_stats 单行 id=1 缺失");
            }
        }
    }
}
