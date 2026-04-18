/**
 * M3 复习调度限界上下文（ReviewScheduling BC）。
 *
 * <p>核心聚合：ReviewSchedule（一个知识点对应一个调度聚合）。
 * <p>核心领域逻辑：SchedulingEngine；今日列表由 Query + JDBC（{@code GetTodayReviewsQueryHandler}）实现，无独立 {@code today_review_list} 表。
 *
 * <p>关键规则：
 * <ul>
 *   <li>间隔表硬编码：P1[1,3,7] / P2[3,7,14] / P3[7,14,30] 天</li>
 *   <li>每日推送 ≤ 10 条，P1 优先</li>
 *   <li>掌握度联动：模糊/不会 → 升 P1 + 次日推送；连续 2 次会 → 降一档</li>
 * </ul>
 *
 * <p>对外集成（跨 BC，shared-kernel）：
 * <ul>
 *   <li>{@code KnowledgePriorityAutoAdjustRequested} — 作答后自动调优先级</li>
 *   <li>{@code KnowledgeReviewRecordedEvent} — 作答记录追加到知识点详情读模型</li>
 * </ul>
 *
 * <p>消费的事件：
 * <ul>
 *   <li>{@code KnowledgeDepositedEvent} / {@code KnowledgeArchivedEvent} / {@code KnowledgeRestoredEvent}
 *       （来自 KnowledgeNetwork）驱动调度队列增删</li>
 * </ul>
 *
 * <h3>模块依赖声明</h3>
 * {@code knowledge::knowledge-events} + {@code knowledge::knowledge-read-port}：与 M2 消费
 * {@code task::task-events} 对称，仅依赖 Knowledge 模块显式开放的命名接口。
 */
@org.springframework.modulith.ApplicationModule(
        allowedDependencies = {
                "knowledge::knowledge-events",
                "knowledge::knowledge-read-port"
        }
)
package com.loree.review;
