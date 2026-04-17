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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link PostgresEventStore} 事件发布通道集成测试。
 *
 * <p>验证 Commit 3 新增的"事务成功提交后把事件转发到 Spring {@code ApplicationEventPublisher}"
 * 通道正确工作，并满足以下语义：
 * <ol>
 *   <li>appendEvents 成功 → 监听器按插入顺序收到事件</li>
 *   <li>appendEvents 抛并发冲突 / 其它异常 → 事务回滚 → 监听器不会收到任何事件</li>
 *   <li>监听器在 @Transactional 方法返回前已同步触发（AFTER_COMMIT 回调同步执行）</li>
 * </ol>
 *
 * <p>引入一个测试专用 {@link TestEventRecorder} 作为 {@code @TransactionalEventListener(AFTER_COMMIT)}
 * 监听器，收集收到的事件以便断言。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
@Import(EventStorePublishingIntegrationTest.TestConfig.class)
class EventStorePublishingIntegrationTest {

    private static final String AGGREGATE_TYPE = "TestAggregate";

    @Autowired
    private EventStore eventStore;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestEventRecorder recorder;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        recorder.clear();
    }

    @Test
    @DisplayName("appendEvents 成功后，AFTER_COMMIT 监听器同步收到事件")
    void listener_receives_event_after_commit() {
        UUID aggregateId = UUID.randomUUID();
        TestAggregateEvent.Created created = TestAggregateEvent.Created.now(aggregateId, "测试");

        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0, List.of(created));

        assertThat(recorder.received())
                .singleElement()
                .isEqualTo(created);
    }

    @Test
    @DisplayName("多条事件按插入列表顺序投递给监听器")
    void listener_receives_events_in_order() {
        UUID aggregateId = UUID.randomUUID();
        TestAggregateEvent.Created created = TestAggregateEvent.Created.now(aggregateId, "原");
        TestAggregateEvent.Renamed renamed1 = TestAggregateEvent.Renamed.now(aggregateId, "一");
        TestAggregateEvent.Renamed renamed2 = TestAggregateEvent.Renamed.now(aggregateId, "二");

        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0,
                List.of(created, renamed1, renamed2));

        assertThat(recorder.received())
                .containsExactly(created, renamed1, renamed2);
    }

    @Test
    @DisplayName("并发冲突导致事务回滚 —— 监听器不会收到任何事件")
    void listener_not_invoked_on_concurrency_conflict() {
        UUID aggregateId = UUID.randomUUID();
        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0,
                List.of(TestAggregateEvent.Created.now(aggregateId, "先")));
        assertThat(recorder.received()).hasSize(1);
        recorder.clear();

        assertThatThrownBy(() -> eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0,
                List.of(TestAggregateEvent.Created.now(aggregateId, "冲突"))))
                .isInstanceOf(ConcurrencyConflictException.class);

        assertThat(recorder.received()).isEmpty();
    }

    @Test
    @DisplayName("空事件列表不投递任何事件给监听器")
    void empty_events_list_publishes_nothing() {
        UUID aggregateId = UUID.randomUUID();
        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, 0, List.of());

        assertThat(recorder.received()).isEmpty();
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        TestEventRecorder testEventRecorder() {
            return new TestEventRecorder();
        }
    }

    /**
     * 测试专用领域事件收集器。
     *
     * <p>使用 CopyOnWriteArrayList 以备未来并发测试；当前同步语义下也无害。
     */
    static class TestEventRecorder {

        private final List<DomainEvent> received = new CopyOnWriteArrayList<>();

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void on(DomainEvent event) {
            received.add(event);
        }

        public List<DomainEvent> received() {
            return List.copyOf(received);
        }

        public void clear() {
            received.clear();
        }
    }
}
