package com.loree.testsupport;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;

import java.time.Instant;
import java.util.UUID;

/**
 * 集成测试专用的事件类型。
 *
 * <p>仅供 {@code PostgresEventStoreIntegrationTest} 使用，验证 EventStore 端到端流程。
 * 非业务事件，放在 {@code com.loree.testsupport} 包，被 EventTypeRegistry 自动扫描。
 *
 * <p>Jackson 2.12+ 原生支持 Java record 反序列化（无需 @JsonCreator / @JsonProperty）。
 */
public sealed interface TestAggregateEvent extends DomainEvent {

    @EventType("TestAggregate.Created")
    record Created(
            UUID eventId,
            UUID aggregateId,
            String name,
            Instant occurredAt
    ) implements TestAggregateEvent {
        public static Created now(UUID aggregateId, String name) {
            return new Created(UUID.randomUUID(), aggregateId, name, Instant.now());
        }
    }

    @EventType("TestAggregate.Renamed")
    record Renamed(
            UUID eventId,
            UUID aggregateId,
            String newName,
            Instant occurredAt
    ) implements TestAggregateEvent {
        public static Renamed now(UUID aggregateId, String newName) {
            return new Renamed(UUID.randomUUID(), aggregateId, newName, Instant.now());
        }
    }
}
