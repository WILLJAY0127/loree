package com.loree.shared.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * 领域事件接口。
 *
 * <p>所有业务领域中发生的、具有业务意义的事实应实现此接口。事件一经发生不可变更，
 * 序列化后进入 Event Store，由投影器或跨限界上下文监听器消费。
 *
 * <p>具体事件实现推荐使用 {@code sealed interface + record} 模式，例如：
 * <pre>{@code
 * public sealed interface TaskEvent extends DomainEvent {
 *     record Created(UUID taskId, ...) implements TaskEvent { ... }
 *     record Approved(UUID taskId, Instant occurredAt) implements TaskEvent { ... }
 * }
 * }</pre>
 */
public interface DomainEvent {

    /**
     * 事件唯一标识，用于幂等消费与跨模块去重。
     */
    UUID eventId();

    /**
     * 事件发生时刻（业务时间，不等同于落库时间）。
     */
    Instant occurredAt();
}
