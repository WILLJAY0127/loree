package com.loree.infra.eventsourcing;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.ConcurrencyConflictException;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * PostgreSQL 实现的事件存储。
 *
 * <h3>并发控制</h3>
 * 利用表级唯一约束 {@code uq_aggregate_version (aggregate_type, aggregate_id, version)} 实现乐观锁：
 * <ul>
 *   <li>同一聚合两个并发命令同时读取相同版本 N，各自生成 version=N+1 的事件</li>
 *   <li>第一个 INSERT 成功，第二个触发 unique constraint violation</li>
 *   <li>Spring JDBC 把唯一约束冲突翻译成 {@link DuplicateKeyException}，本类再翻译为 {@link ConcurrencyConflictException}</li>
 * </ul>
 *
 * <h3>事务边界</h3>
 * {@link #appendEvents} 标注 {@code @Transactional} 确保同一聚合的多个事件原子写入。
 *
 * <h3>事件发布（Commit 3 新增）</h3>
 * 写入 event_store 成功后，按插入顺序把事件转发到 Spring {@link ApplicationEventPublisher}。
 * 下游监听器应使用 {@code @TransactionalEventListener(phase = AFTER_COMMIT)} 接收，
 * 这样：
 * <ul>
 *   <li>读模型投影器只在事务真正提交后才更新，避免写库失败但投影已发生的不一致</li>
 *   <li>若 appendEvents 抛 {@link ConcurrencyConflictException} 或其它异常，
 *       事务回滚，监听器不会收到事件</li>
 * </ul>
 * Spring Modulith 的 event_publication 表在升级为 {@code @ApplicationModuleListener}
 * 后可提供重启时重试，本阶段暂不启用。
 */
@Repository
public class PostgresEventStore implements EventStore {

    private static final String SQL_INSERT = """
        INSERT INTO event_store
            (event_id, aggregate_type, aggregate_id, version,
             event_type, payload, metadata, created_at)
        VALUES (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?)
        """;

    private static final String SQL_LOAD_BY_AGGREGATE = """
        SELECT event_type, payload
        FROM event_store
        WHERE aggregate_type = ? AND aggregate_id = ?
        ORDER BY version ASC
        """;

    private static final String SQL_LOAD_BY_TYPE_SINCE = """
        SELECT event_type, payload
        FROM event_store
        WHERE aggregate_type = ? AND created_at > ?
        ORDER BY created_at ASC, version ASC
        """;

    private static final String EMPTY_METADATA_JSON = "{}";

    private final JdbcTemplate jdbc;
    private final EventSerializer serializer;
    private final ApplicationEventPublisher eventPublisher;

    public PostgresEventStore(JdbcTemplate jdbc,
                              EventSerializer serializer,
                              ApplicationEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.serializer = serializer;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public void appendEvents(String aggregateType,
                             UUID aggregateId,
                             int expectedVersion,
                             List<? extends DomainEvent> events) {
        if (events.isEmpty()) {
            return;
        }

        // 预检版本：绝大多数冲突在此捕获，错误信息能给出 actualVersion
        int currentVersion = queryCurrentVersion(aggregateType, aggregateId);
        if (currentVersion != expectedVersion) {
            throw new ConcurrencyConflictException(
                    aggregateType, aggregateId, expectedVersion, currentVersion);
        }

        int nextVersion = expectedVersion + 1;
        try {
            for (DomainEvent event : events) {
                jdbc.update(SQL_INSERT,
                        event.eventId(),
                        aggregateType,
                        aggregateId,
                        nextVersion,
                        serializer.nameOf(event),
                        serializer.serialize(event),
                        EMPTY_METADATA_JSON,
                        Timestamp.from(event.occurredAt())
                );
                nextVersion++;
            }
        } catch (DuplicateKeyException ex) {
            // 极端竞态：我们预检到了相同的 currentVersion，但在 SELECT → INSERT 之间别人先写入了。
            // 此时 PG 事务已进入 aborted（25P02），不能再查 MAX(version)，因此 actualVersion 用 -1 表示未知。
            // 事务会在异常抛出后自动回滚，下一次调用可重新预检。
            throw new ConcurrencyConflictException(
                    aggregateType, aggregateId, expectedVersion, -1);
        }

        // 发布到 Spring 事件总线；@TransactionalEventListener(AFTER_COMMIT) 监听器
        // 会在外层事务提交后拿到事件。在此异常回滚场景中，事件不会投递。
        for (DomainEvent event : events) {
            eventPublisher.publishEvent(event);
        }
    }

    @Override
    public List<DomainEvent> loadEvents(String aggregateType, UUID aggregateId) {
        return jdbc.query(SQL_LOAD_BY_AGGREGATE,
                (rs, rowNum) -> serializer.deserialize(
                        rs.getString("event_type"),
                        rs.getString("payload")),
                aggregateType, aggregateId);
    }

    @Override
    public List<DomainEvent> loadEventsSince(String aggregateType, Instant since) {
        return jdbc.query(SQL_LOAD_BY_TYPE_SINCE,
                (rs, rowNum) -> serializer.deserialize(
                        rs.getString("event_type"),
                        rs.getString("payload")),
                aggregateType, Timestamp.from(since));
    }

    private int queryCurrentVersion(String aggregateType, UUID aggregateId) {
        Integer v = jdbc.queryForObject("""
                SELECT COALESCE(MAX(version), 0)
                FROM event_store
                WHERE aggregate_type = ? AND aggregate_id = ?
                """,
                Integer.class, aggregateType, aggregateId);
        return v == null ? 0 : v;
    }
}
