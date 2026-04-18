package com.loree.knowledge.application.command;

import com.loree.knowledge.application.port.KnowledgeExistenceChecker;
import com.loree.knowledge.application.port.KnowledgeLinkExistenceChecker;
import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.knowledge.domain.link.KnowledgeLink;
import com.loree.knowledge.domain.link.KnowledgeLinkAlreadyExistsException;
import com.loree.knowledge.domain.link.KnowledgeLinkArchivedEndpointException;
import com.loree.knowledge.domain.link.KnowledgeLinkId;
import com.loree.knowledge.domain.link.KnowledgeLinkSelfLoopException;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * {@link CreateKnowledgeLinkCommand} 命令处理器。
 *
 * <h3>前置校验顺序（块 D2 增强）</h3>
 * <ol>
 *   <li>自环拒绝：{@code fromId == toId} → {@link KnowledgeLinkSelfLoopException} (40912)</li>
 *   <li>两端存在性：{@link KnowledgeExistenceChecker#exists} 失败 →
 *       {@link KnowledgeNotFoundException} (40403)</li>
 *   <li>两端非归档：从 {@link EventStore} 重建 {@link Knowledge} 聚合，若任一端
 *       处于 {@code ARCHIVED} → {@link KnowledgeLinkArchivedEndpointException} (40911)</li>
 *   <li>端点对唯一：{@link KnowledgeLinkExistenceChecker#activeLinkExists} 命中 →
 *       {@link KnowledgeLinkAlreadyExistsException} (40910)</li>
 *   <li>生成新 {@link KnowledgeLinkId}；聚合工厂内做最后一道守卫（自环、规范化）</li>
 *   <li>追加事件；AFTER_COMMIT 投影器写 {@code knowledge_link_view} / {@code stats}</li>
 * </ol>
 *
 * <h3>为什么归档检查采用聚合重建而非读模型</h3>
 * <ul>
 *   <li>命令侧保持"只读事件源"原则，与存在性校验保持一致</li>
 *   <li>{@code knowledge_list_view.is_archived} 依赖投影时序；聚合重建是
 *       "源头真相"，消除投影滞后的可能假阴性（active 误判为 archived）</li>
 *   <li>Link 创建是低频用户动作，两次事件流重建的性能开销可忽略</li>
 * </ul>
 *
 * <h3>为什么判重检查反而采用读模型</h3>
 * "同一端点对不可重复" 是集合级不变量，需要跨 Link 聚合查询。事件源侧
 * 需要遍历所有 Link 聚合流才能判断，远不如一次读模型 EXISTS 高效；
 * {@code knowledge_link_view} 本身就是"活跃 Link 集合"的实时视图。
 */
@Component
public class CreateKnowledgeLinkCommandHandler {

    private static final String AGGREGATE_KNOWLEDGE = "Knowledge";
    private static final String AGGREGATE_LINK = "KnowledgeLink";
    private static final int INITIAL_VERSION = 0;

    private final EventStore eventStore;
    private final KnowledgeExistenceChecker knowledgeChecker;
    private final KnowledgeLinkExistenceChecker linkChecker;

    public CreateKnowledgeLinkCommandHandler(EventStore eventStore,
                                             KnowledgeExistenceChecker knowledgeChecker,
                                             KnowledgeLinkExistenceChecker linkChecker) {
        this.eventStore = eventStore;
        this.knowledgeChecker = knowledgeChecker;
        this.linkChecker = linkChecker;
    }

    @Transactional
    public KnowledgeLinkId handle(CreateKnowledgeLinkCommand command) {
        UUID fromId = command.fromId();
        UUID toId = command.toId();

        if (fromId.equals(toId)) {
            throw new KnowledgeLinkSelfLoopException(fromId);
        }

        if (!knowledgeChecker.exists(fromId)) {
            throw new KnowledgeNotFoundException(fromId);
        }
        if (!knowledgeChecker.exists(toId)) {
            throw new KnowledgeNotFoundException(toId);
        }

        ensureNotArchived(fromId);
        ensureNotArchived(toId);

        if (linkChecker.activeLinkExists(fromId, toId)) {
            UUID smaller = fromId.compareTo(toId) <= 0 ? fromId : toId;
            UUID larger = fromId.compareTo(toId) <= 0 ? toId : fromId;
            throw new KnowledgeLinkAlreadyExistsException(smaller, larger);
        }

        KnowledgeLinkId id = KnowledgeLinkId.newId();
        KnowledgeLink link = KnowledgeLink.create(
                id,
                KnowledgeId.of(fromId),
                KnowledgeId.of(toId)
        );

        eventStore.appendEvents(
                AGGREGATE_LINK,
                id.value(),
                INITIAL_VERSION,
                link.getUncommittedEvents()
        );
        link.markEventsAsCommitted();

        return id;
    }

    private void ensureNotArchived(UUID knowledgeId) {
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_KNOWLEDGE, knowledgeId);
        Knowledge knowledge = Knowledge.reconstitute(KnowledgeId.of(knowledgeId), history);
        if (knowledge.isArchived()) {
            throw new KnowledgeLinkArchivedEndpointException(knowledgeId);
        }
    }
}
