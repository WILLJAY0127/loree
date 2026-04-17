package com.loree.shared.eventsourcing;

import com.loree.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 事件存储端口（Hexagonal Port）。
 *
 * <p>本接口定义所有聚合共用的事件写入 / 读取能力。具体实现位于
 * {@code infrastructure-common} 模块的 {@code PostgresEventStore}。
 *
 * <h3>设计约束</h3>
 * <ul>
 *   <li>事件追加必须是原子操作（同一聚合的多个事件要么全部落盘，要么全部回滚）</li>
 *   <li>必须使用 {@code expectedVersion} 进行乐观锁校验，防止并发覆盖</li>
 *   <li>按 {@code version ASC} 读取，保证事件重建顺序</li>
 * </ul>
 */
public interface EventStore {

    /**
     * 追加聚合的新事件流，带乐观锁校验。
     *
     * @param aggregateType   聚合类型（如 {@code "Task"}、{@code "Knowledge"}）
     * @param aggregateId     聚合 ID
     * @param expectedVersion 客户端读取到的当前版本（第一次创建时传 0）
     * @param events          待追加的新事件列表（按发生顺序）
     * @throws ConcurrencyConflictException 若 DB 中实际版本与 expectedVersion 不一致
     */
    void appendEvents(String aggregateType,
                      UUID aggregateId,
                      int expectedVersion,
                      List<? extends DomainEvent> events);

    /**
     * 加载某聚合的完整事件流，用于聚合重建。
     */
    List<DomainEvent> loadEvents(String aggregateType, UUID aggregateId);

    /**
     * 加载某类聚合从指定时间点之后的所有事件，用于投影器重放。
     */
    List<DomainEvent> loadEventsSince(String aggregateType, Instant since);
}
