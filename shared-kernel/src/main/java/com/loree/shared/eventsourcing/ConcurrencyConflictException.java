package com.loree.shared.eventsourcing;

import com.loree.shared.domain.DomainException;

import java.util.UUID;

/**
 * 乐观锁冲突：在 Event Store 追加事件时，发现聚合的当前版本与 expectedVersion 不一致。
 *
 * <p>典型成因：两个并发命令同时修改同一聚合。上层可捕获后重试（重新加载 → 重放命令）。
 */
public final class ConcurrencyConflictException extends DomainException {

    private final String aggregateType;
    private final UUID aggregateId;
    private final int expectedVersion;
    private final int actualVersion;

    public ConcurrencyConflictException(String aggregateType,
                                        UUID aggregateId,
                                        int expectedVersion,
                                        int actualVersion) {
        super("聚合 %s[%s] 并发冲突：expected version %d, actual %d"
                .formatted(aggregateType, aggregateId, expectedVersion, actualVersion));
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.expectedVersion = expectedVersion;
        this.actualVersion = actualVersion;
    }

    public String aggregateType() { return aggregateType; }
    public UUID aggregateId() { return aggregateId; }
    public int expectedVersion() { return expectedVersion; }
    public int actualVersion() { return actualVersion; }
}
