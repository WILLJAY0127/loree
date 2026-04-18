package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 五个知识点修改命令（EditContent / EditTags / EditPriority / Archive / Restore）
 * 的通用模板，与 {@code AbstractTaskModifyCommandHandler} 同构。
 *
 * <h3>统一流程</h3>
 * <ol>
 *   <li>{@link EventStore#loadEvents} 读取聚合历史事件</li>
 *   <li>若无任何事件 → 抛 {@link KnowledgeNotFoundException}</li>
 *   <li>{@link Knowledge#reconstitute} 重建聚合当前状态</li>
 *   <li>{@link #executeCommand} 调用聚合命令方法；归档态违规会抛
 *       {@code KnowledgeStateException}，同值 no-op 不产生事件</li>
 *   <li>若产生新事件，以 {@code expectedVersion = history.size()} 追加，
 *       触发乐观锁校验 + AFTER_COMMIT 投影；否则静默返回（等同幂等）</li>
 * </ol>
 *
 * <h3>事务语义</h3>
 * {@code handle} 非 final，方便 Spring CGLIB 代理织入 {@link Transactional}；
 * 子类无需自行叠加 @Transactional，继承即可。
 *
 * @param <C> 具体 Knowledge 修改命令类型
 */
public abstract class AbstractKnowledgeModifyCommandHandler<C extends KnowledgeCommand> {

    protected static final String AGGREGATE_TYPE = "Knowledge";

    protected final EventStore eventStore;

    protected AbstractKnowledgeModifyCommandHandler(EventStore eventStore) {
        this.eventStore = eventStore;
    }

    @Transactional
    public void handle(C command) {
        UUID aggregateId = command.knowledgeId();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, aggregateId);
        if (history.isEmpty()) {
            throw new KnowledgeNotFoundException(aggregateId);
        }

        Knowledge knowledge = Knowledge.reconstitute(KnowledgeId.of(aggregateId), history);
        executeCommand(knowledge, command);

        List<DomainEvent> newEvents = knowledge.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, history.size(), newEvents);
        knowledge.markEventsAsCommitted();
    }

    /**
     * 子类实现的业务入口：调用聚合对应的命令方法。
     */
    protected abstract void executeCommand(Knowledge knowledge, C command);
}
