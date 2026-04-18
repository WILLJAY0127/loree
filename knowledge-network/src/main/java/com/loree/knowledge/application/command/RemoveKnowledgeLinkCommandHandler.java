package com.loree.knowledge.application.command;

import com.loree.knowledge.domain.link.KnowledgeLink;
import com.loree.knowledge.domain.link.KnowledgeLinkId;
import com.loree.knowledge.domain.link.KnowledgeLinkNotFoundException;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * {@link RemoveKnowledgeLinkCommand} 命令处理器。
 *
 * <h3>流程</h3>
 * <ol>
 *   <li>从 {@link EventStore} 加载该 Link 的事件流</li>
 *   <li>若无事件 → 抛 {@link KnowledgeLinkNotFoundException}</li>
 *   <li>{@link KnowledgeLink#reconstitute} 重建聚合</li>
 *   <li>{@code link.remove()}：REMOVED 终态时抛
 *       {@link com.loree.knowledge.domain.link.KnowledgeLinkAlreadyRemovedException}</li>
 *   <li>追加事件（乐观锁 {@code expectedVersion = history.size()}），
 *       AFTER_COMMIT 投影器（Block C）会把 {@code knowledge_link_view} 对应行标记
 *       {@code status='REMOVED'}，并递减 {@code link_count}</li>
 * </ol>
 *
 * <p>本 Handler 不继承抽象基类：仅 1 个修改命令，且 {@code KnowledgeLink} 无
 * "knowledgeId" 这样的统一聚合键语义，抽象化收益不足。
 */
@Component
public class RemoveKnowledgeLinkCommandHandler {

    private static final String AGGREGATE_TYPE = "KnowledgeLink";

    private final EventStore eventStore;

    public RemoveKnowledgeLinkCommandHandler(EventStore eventStore) {
        this.eventStore = eventStore;
    }

    @Transactional
    public void handle(RemoveKnowledgeLinkCommand command) {
        UUID linkId = command.linkId();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, linkId);
        if (history.isEmpty()) {
            throw new KnowledgeLinkNotFoundException(linkId);
        }

        KnowledgeLink link = KnowledgeLink.reconstitute(KnowledgeLinkId.of(linkId), history);
        link.remove();

        List<DomainEvent> newEvents = link.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, linkId, history.size(), newEvents);
        link.markEventsAsCommitted();
    }
}
