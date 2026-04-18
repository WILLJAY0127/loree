package com.loree.knowledge.application.command;

import com.loree.knowledge.application.port.ProjectExistenceChecker;
import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.knowledge.domain.knowledge.KnowledgeContent;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.TagSet;
import com.loree.knowledge.domain.knowledge.UnknownProjectException;
import com.loree.shared.eventsourcing.EventStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link CreateKnowledgeCommand} 命令处理器 —— "独立创建"场景。
 *
 * <h3>流程</h3>
 * <ol>
 *   <li>通过 {@link ProjectExistenceChecker} 校验 {@code projectId} 存在，
 *       否则抛 {@link UnknownProjectException}</li>
 *   <li>生成新 {@link KnowledgeId}，调用 {@link Knowledge#deposit} 工厂
 *       （taskId 固定为 null —— 独立创建不关联任务）</li>
 *   <li>{@code TagSet.of(tagNames)} 构造时会做 1-3 个硬约束 + 去重</li>
 *   <li>{@link EventStore#appendEvents} 以 {@code expectedVersion = 0} 追加</li>
 *   <li>AFTER_COMMIT 投影器写 {@code knowledge_list_view / knowledge_detail_view /
 *       tag_view}，更新 {@code knowledge_network_stats.active_count}</li>
 * </ol>
 *
 * <h3>为什么不实现 CommandHandler 接口</h3>
 * 与 {@code CreateTaskCommandHandler} 一致：共享内核 {@code CommandHandler} 返回
 * void，而本 Handler 需返回 {@link KnowledgeId} 供 Web 层写 201 Location。
 */
@Component
public class CreateKnowledgeCommandHandler {

    private static final String AGGREGATE_TYPE = "Knowledge";
    private static final int INITIAL_VERSION = 0;

    private final EventStore eventStore;
    private final ProjectExistenceChecker projectChecker;

    public CreateKnowledgeCommandHandler(EventStore eventStore,
                                         ProjectExistenceChecker projectChecker) {
        this.eventStore = eventStore;
        this.projectChecker = projectChecker;
    }

    @Transactional
    public KnowledgeId handle(CreateKnowledgeCommand command) {
        if (!projectChecker.exists(command.projectId())) {
            throw new UnknownProjectException(command.projectId());
        }

        KnowledgeId id = KnowledgeId.newId();
        Knowledge knowledge = Knowledge.deposit(
                id,
                null,                           // 独立创建 → taskId = null
                command.projectId(),
                KnowledgeContent.of(command.content()),
                TagSet.of(command.tagNames()),
                command.priority()
        );

        eventStore.appendEvents(
                AGGREGATE_TYPE,
                id.value(),
                INITIAL_VERSION,
                knowledge.getUncommittedEvents()
        );
        knowledge.markEventsAsCommitted();

        return id;
    }
}
