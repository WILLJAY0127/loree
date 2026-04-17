package com.loree.shared.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 聚合根基类（Event-Sourced）。
 *
 * <p>子类通过实现 {@link #applyEvent(DomainEvent)} 定义事件到状态的映射。命令方法
 * 应先执行业务规则校验，然后调用 {@link #raiseEvent(DomainEvent)} 产生新事件。
 *
 * <h3>生命周期</h3>
 * <ol>
 *   <li>命令执行：{@code raiseEvent} → 追加到未提交事件列表 + 应用状态变更 + 版本 +1</li>
 *   <li>持久化：命令处理器读取 {@link #getUncommittedEvents()} 写入 EventStore</li>
 *   <li>事件发布后：调用 {@link #markEventsAsCommitted()} 清空未提交事件</li>
 *   <li>聚合重建：从 EventStore 加载历史事件后调用 {@link #replayEvents(List)}</li>
 * </ol>
 *
 * @param <ID> 聚合标识的强类型（通常是 record 包装的 UUID）
 */
public abstract class AggregateRoot<ID> {

    private final ID id;
    private int version = 0;
    private final List<DomainEvent> uncommittedEvents = new ArrayList<>();

    protected AggregateRoot(ID id) {
        this.id = Objects.requireNonNull(id, "聚合根 ID 不可为空");
    }

    public ID id() {
        return id;
    }

    /**
     * 聚合当前版本号（从 0 开始，每应用一个事件 +1）。
     * 用于 Event Store 的乐观锁校验：
     * {@code expectedVersion} 应等于持久化前该聚合已有事件数。
     */
    public int version() {
        return version;
    }

    /**
     * 产生新事件：加入未提交列表 + 应用状态变更 + 版本递增。
     */
    protected final void raiseEvent(DomainEvent event) {
        Objects.requireNonNull(event, "领域事件不可为 null");
        applyEvent(event);
        uncommittedEvents.add(event);
        version++;
    }

    /**
     * 事件应用规则：纯状态变更，不得包含 I/O 或副作用。
     *
     * <p>实现建议使用 Java 21 {@code switch pattern matching}：
     * <pre>{@code
     * switch (event) {
     *   case TaskEvent.Created e -> { this.status = TODO; ... }
     *   case TaskEvent.Approved e -> this.status = PASSED_PENDING_KNOWLEDGE;
     *   default -> throw new IllegalStateException("unknown event: " + event);
     * }
     * }</pre>
     */
    protected abstract void applyEvent(DomainEvent event);

    /**
     * 从历史事件流重放，还原聚合最新状态。不会产生新的未提交事件。
     */
    public final void replayEvents(List<? extends DomainEvent> history) {
        Objects.requireNonNull(history, "历史事件流不可为 null");
        for (DomainEvent event : history) {
            applyEvent(event);
            version++;
        }
    }

    public final List<DomainEvent> getUncommittedEvents() {
        return Collections.unmodifiableList(uncommittedEvents);
    }

    public final void markEventsAsCommitted() {
        uncommittedEvents.clear();
    }
}
