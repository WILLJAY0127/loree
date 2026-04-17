package com.loree.infra.eventsourcing;

import com.loree.LoreeApplication;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.ConcurrencyConflictException;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.testsupport.TestAggregateEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * PostgresEventStore 端到端集成冒烟测试。
 *
 * <p>依赖真实 PostgreSQL（loree_test 库）。每个测试前 TRUNCATE event_store 保持幂等。
 *
 * <h3>覆盖场景</h3>
 * <ol>
 *   <li>单事件 append → load 往返，字段相等</li>
 *   <li>同一事务写入多条事件 → 按 version 顺序读回</li>
 *   <li>相同 (aggregate_type, aggregate_id, version) 重复写入 → 抛 ConcurrencyConflictException</li>
 * </ol>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class PostgresEventStoreIntegrationTest {

    private static final String AGGREGATE_TYPE = "TestAggregate";

    @Autowired
    private EventStore eventStore;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanEventStore() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
    }

    @Test
    @DisplayName("append 单个事件后 loadEvents 应还原相同对象")
    void should_roundtrip_single_event() {
        UUID aggregateId = UUID.randomUUID();
        TestAggregateEvent.Created created = TestAggregateEvent.Created.now(aggregateId, "第一只鹿");

        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0, List.of(created));

        List<DomainEvent> loaded = eventStore.loadEvents(AGGREGATE_TYPE, aggregateId);

        assertThat(loaded).hasSize(1);
        assertThat(loaded.get(0)).isInstanceOf(TestAggregateEvent.Created.class);
        TestAggregateEvent.Created reloaded = (TestAggregateEvent.Created) loaded.get(0);
        assertThat(reloaded.eventId()).isEqualTo(created.eventId());
        assertThat(reloaded.aggregateId()).isEqualTo(created.aggregateId());
        assertThat(reloaded.name()).isEqualTo(created.name());
        assertThat(reloaded.occurredAt()).isEqualTo(created.occurredAt());
    }

    @Test
    @DisplayName("同一事务内追加多条事件按 version 顺序读回")
    void should_load_events_in_version_order() {
        UUID aggregateId = UUID.randomUUID();
        TestAggregateEvent.Created created = TestAggregateEvent.Created.now(aggregateId, "原名");
        TestAggregateEvent.Renamed renamed1 = TestAggregateEvent.Renamed.now(aggregateId, "改名一");
        TestAggregateEvent.Renamed renamed2 = TestAggregateEvent.Renamed.now(aggregateId, "改名二");

        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0,
                List.of(created, renamed1, renamed2));

        List<DomainEvent> loaded = eventStore.loadEvents(AGGREGATE_TYPE, aggregateId);

        assertThat(loaded).hasSize(3);
        assertThat(loaded.get(0)).isInstanceOf(TestAggregateEvent.Created.class);
        assertThat(loaded.get(1)).isInstanceOf(TestAggregateEvent.Renamed.class);
        assertThat(loaded.get(2)).isInstanceOf(TestAggregateEvent.Renamed.class);
        assertThat(((TestAggregateEvent.Renamed) loaded.get(1)).newName()).isEqualTo("改名一");
        assertThat(((TestAggregateEvent.Renamed) loaded.get(2)).newName()).isEqualTo("改名二");
    }

    @Test
    @DisplayName("并发写入相同版本号应抛 ConcurrencyConflictException")
    void should_throw_concurrency_conflict_on_duplicate_version() {
        UUID aggregateId = UUID.randomUUID();
        TestAggregateEvent.Created first = TestAggregateEvent.Created.now(aggregateId, "先到");

        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0, List.of(first));

        TestAggregateEvent.Created conflictingSecond = TestAggregateEvent.Created.now(aggregateId, "后到");

        assertThatThrownBy(() ->
                eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0, List.of(conflictingSecond)))
                .isInstanceOf(ConcurrencyConflictException.class)
                .hasMessageContaining(AGGREGATE_TYPE)
                .hasMessageContaining(aggregateId.toString());
    }

    @Test
    @DisplayName("appendEvents 传入空列表应静默成功（幂等）")
    void should_noop_on_empty_event_list() {
        UUID aggregateId = UUID.randomUUID();
        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0, List.of());
        assertThat(eventStore.loadEvents(AGGREGATE_TYPE, aggregateId)).isEmpty();
    }
}
