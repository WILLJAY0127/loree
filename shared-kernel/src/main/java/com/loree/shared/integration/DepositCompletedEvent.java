package com.loree.shared.integration;

import com.loree.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * 跨限界上下文事件：沉淀流程完成（Knowledge BC → Task BC）。
 *
 * <h3>为什么放在 {@code shared-kernel.integration} 包</h3>
 * <ul>
 *   <li>发布方 M2（KnowledgeNetwork）{@code DepositService.completeDeposit} 产生本事件</li>
 *   <li>消费方 M1（TaskManagement）{@code DepositCompletedListener} 订阅触发 {@code Task.complete}</li>
 *   <li>若本事件类放在 M2 包，则 M1 需反向依赖 M2；而 M2 监听 M1 的 {@code TaskEvent.Approved}
 *       已经建立了 M2 → M1 的单向依赖，再加上反向依赖会成环</li>
 *   <li>因此所有"双向跨 BC 契约事件"统一放 {@code shared-kernel.integration}，
 *       作为 M1 / M2 / 未来 M3 共享的"中立协议表"</li>
 * </ul>
 *
 * <h3>不经过 event_store</h3>
 * 本事件不是任何聚合的状态变更快照，只是"流程编排通知"，因此：
 * <ul>
 *   <li>不带 {@code @EventType} 注解（{@code EventTypeRegistry} 不会注册它）</li>
 *   <li>{@code DepositService} 直接通过 {@code ApplicationEventPublisher.publishEvent}
 *       发布，Spring 的同步 {@code @TransactionalEventListener(AFTER_COMMIT)} 消费</li>
 *   <li>若后续需要失败重试 / 进程重启恢复，可升级为
 *       {@code @ApplicationModuleListener} + Spring Modulith event_publication 表</li>
 * </ul>
 *
 * @param taskId         会话对应的任务 ID
 * @param knowledgeCount 本次会话沉淀的知识点数（可为 0，表示精神确认"无新知识"）
 * @param occurredAt     会话关闭时刻
 */
public record DepositCompletedEvent(
        UUID eventId,
        UUID taskId,
        int knowledgeCount,
        Instant occurredAt
) implements DomainEvent {

    public DepositCompletedEvent {
        if (taskId == null) {
            throw new IllegalArgumentException("taskId 不可为 null");
        }
        if (knowledgeCount < 0) {
            throw new IllegalArgumentException("knowledgeCount 不可为负：" + knowledgeCount);
        }
    }

    public static DepositCompletedEvent now(UUID taskId, int knowledgeCount) {
        return new DepositCompletedEvent(UUID.randomUUID(), taskId, knowledgeCount, Instant.now());
    }
}
