package com.loree.knowledge.application.command;

import com.loree.knowledge.application.port.KnowledgeExistenceChecker;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.knowledge.domain.link.KnowledgeLink;
import com.loree.knowledge.domain.link.KnowledgeLinkId;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link CreateKnowledgeLinkCommand} 命令处理器。
 *
 * <h3>流程</h3>
 * <ol>
 *   <li>校验两端 Knowledge 均存在（{@link KnowledgeExistenceChecker}），否则
 *       抛 {@link KnowledgeNotFoundException}（哪端不存在就报哪端）</li>
 *   <li>生成新 {@link KnowledgeLinkId}；聚合工厂 {@link KnowledgeLink#create}
 *       内部做 自环拦截 + UUID 自然序规范化</li>
 *   <li>{@link EventStore#appendEvents} 以 {@code expectedVersion = 0} 追加</li>
 *   <li>AFTER_COMMIT 投影器（Block C）会写 {@code knowledge_link_view}，
 *       更新 {@code knowledge_network_stats.link_count}</li>
 * </ol>
 *
 * <h3>为什么不实现 CommandHandler 接口</h3>
 * 与 {@code CreateKnowledgeCommandHandler} 一致：需要返回 {@link KnowledgeLinkId}
 * 供 Web 层生成 201 Location，而共享内核 {@code CommandHandler.handle} 返回 void。
 */
@Component
public class CreateKnowledgeLinkCommandHandler {

    private static final String AGGREGATE_TYPE = "KnowledgeLink";
    private static final int INITIAL_VERSION = 0;

    private final EventStore eventStore;
    private final KnowledgeExistenceChecker knowledgeChecker;

    public CreateKnowledgeLinkCommandHandler(EventStore eventStore,
                                             KnowledgeExistenceChecker knowledgeChecker) {
        this.eventStore = eventStore;
        this.knowledgeChecker = knowledgeChecker;
    }

    @Transactional
    public KnowledgeLinkId handle(CreateKnowledgeLinkCommand command) {
        if (!knowledgeChecker.exists(command.fromId())) {
            throw new KnowledgeNotFoundException(command.fromId());
        }
        if (!knowledgeChecker.exists(command.toId())) {
            throw new KnowledgeNotFoundException(command.toId());
        }

        KnowledgeLinkId id = KnowledgeLinkId.newId();
        KnowledgeLink link = KnowledgeLink.create(
                id,
                KnowledgeId.of(command.fromId()),
                KnowledgeId.of(command.toId())
        );

        eventStore.appendEvents(
                AGGREGATE_TYPE,
                id.value(),
                INITIAL_VERSION,
                link.getUncommittedEvents()
        );
        link.markEventsAsCommitted();

        return id;
    }
}
