package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.inspection.InspectionSession;
import com.loree.knowledge.domain.inspection.InspectionSessionId;
import com.loree.knowledge.domain.inspection.InspectionWeek;
import com.loree.shared.cqrs.CommandHandler;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * {@link CompleteInspectionCommand} 处理器。
 *
 * <h3>流程</h3>
 * <ol>
 *   <li>计算当前 {@code weekOf}（UTC 周一）；</li>
 *   <li>加载单例聚合 {@link InspectionSessionId#SINGLETON} 的事件流；</li>
 *   <li>调用 {@link InspectionSession#complete}，同一周重复触发 no-op；</li>
 *   <li>若产生新事件，以 {@code expectedVersion=history.size()} 写入事件存储，
 *       AFTER_COMMIT 由 {@code InspectionStatsProjector} 刷新 {@code last_inspection_at}。</li>
 * </ol>
 *
 * <h3>Clock 注入</h3>
 * 通过 {@link Clock} 而非 {@code LocalDate.now()} 获取"当前周"，集成测试可 override
 * 为定点 Clock 模拟"跨周"边界。Spring Boot 自带 {@code @Bean Clock.systemUTC()} 注入。
 */
@Component
public class CompleteInspectionCommandHandler implements CommandHandler<CompleteInspectionCommand> {

    private static final String AGGREGATE_TYPE = "InspectionSession";

    private final EventStore eventStore;
    private final Clock clock;

    public CompleteInspectionCommandHandler(EventStore eventStore, Clock clock) {
        this.eventStore = eventStore;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void handle(CompleteInspectionCommand command) {
        LocalDate weekOf = InspectionWeek.currentWeekOf(clock);

        List<DomainEvent> history = eventStore.loadEvents(
                AGGREGATE_TYPE, InspectionSessionId.SINGLETON.value());
        InspectionSession session = history.isEmpty()
                ? InspectionSession.emptySingleton()
                : InspectionSession.reconstitute(history);

        boolean produced = session.complete(weekOf);
        if (!produced) {
            return;
        }
        eventStore.appendEvents(
                AGGREGATE_TYPE,
                InspectionSessionId.SINGLETON.value(),
                history.size(),
                session.getUncommittedEvents());
        session.markEventsAsCommitted();
    }
}
