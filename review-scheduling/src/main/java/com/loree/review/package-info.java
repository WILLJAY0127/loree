/**
 * M3 复习调度限界上下文（ReviewScheduling BC）。
 *
 * <p>核心聚合：ReviewSchedule（一个知识点对应一个调度聚合）。
 * <p>核心领域服务：SchedulingEngine、DailyReviewListService、MasteryEvaluationService。
 *
 * <p>关键规则：
 * <ul>
 *   <li>间隔表硬编码：P1[1,3,7] / P2[3,7,14] / P3[7,14,30] 天</li>
 *   <li>每日推送 ≤ 10 条，P1 优先</li>
 *   <li>掌握度联动：模糊/不会 → 升 P1 + 次日推送；连续 2 次会 → 降一档</li>
 * </ul>
 *
 * <p>对外事件（跨 BC）：
 * <ul>
 *   <li>{@code PriorityAutoChangedEvent} 供 KnowledgeNetwork 消费</li>
 * </ul>
 *
 * <p>消费的事件：
 * <ul>
 *   <li>{@code KnowledgeDepositedEvent} / {@code KnowledgeArchivedEvent} / {@code KnowledgeRestoredEvent}
 *       （来自 KnowledgeNetwork）驱动调度队列增删</li>
 * </ul>
 */
package com.loree.review;
