/**
 * M1 任务管理限界上下文（TaskManagement BC）。
 *
 * <p>核心聚合：Task、Project。
 * <p>关键状态机：TODO → IN_PROGRESS → PENDING_REVIEW →
 * (PASSED_PENDING_KNOWLEDGE → DONE) | (REJECTED → IN_PROGRESS)。
 *
 * <p>对外事件（跨 BC）：
 * <ul>
 *   <li>{@code TaskApprovedEvent} 供 KnowledgeNetwork 消费，开启沉淀入口</li>
 * </ul>
 *
 * <p>消费的事件：
 * <ul>
 *   <li>{@code DepositCompletedEvent}（来自 KnowledgeNetwork）触发 TaskCompletedEvent</li>
 * </ul>
 */
package com.loree.task;
