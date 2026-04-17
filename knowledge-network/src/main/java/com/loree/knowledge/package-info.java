/**
 * M2 知识网络限界上下文（KnowledgeNetwork BC）。
 *
 * <p>核心聚合：Knowledge、KnowledgeLink。
 * <p>核心领域服务：RelationRecommendationService、KnowledgeInspectionService、DepositService。
 *
 * <p>对外事件（跨 BC）：
 * <ul>
 *   <li>{@code KnowledgeDepositedEvent} / {@code KnowledgeArchivedEvent} /
 *       {@code KnowledgeRestoredEvent} 供 ReviewScheduling 消费</li>
 *   <li>{@code DepositCompletedEvent} 供 TaskManagement 消费</li>
 * </ul>
 *
 * <p>消费的事件：
 * <ul>
 *   <li>{@code TaskApprovedEvent}（来自 TaskManagement）开放沉淀入口</li>
 *   <li>{@code PriorityAutoChangedEvent}（来自 ReviewScheduling）回写知识点优先级</li>
 * </ul>
 */
package com.loree.knowledge;
