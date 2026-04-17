package com.loree.infra.eventsourcing;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.ConcurrencyConflictException;
import com.loree.shared.eventsourcing.EventStore;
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

    public PostgresEventStore(JdbcTemplate jdbc, EventSerializer serializer) {
        this.jdbc = jdbc;
        this.serializer = serializer;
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
            int actualVersion = queryCurrentVersion(aggregateType, aggregateId);
            throw new ConcurrencyConflictException(
                    aggregateType, aggregateId, expectedVersion, actualVersion);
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
