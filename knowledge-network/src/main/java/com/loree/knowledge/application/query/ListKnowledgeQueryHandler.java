package com.loree.knowledge.application.query;

import com.loree.knowledge.infrastructure.projection.KnowledgeViewRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

/**
 * {@link ListKnowledgeQuery} 处理器。
 *
 * <p>读模型驱动：直接查 {@code knowledge_list_view}，不触达聚合与事件。
 * 项目不存在 / 空结果返回零长 content 列表，不抛异常（参考 {@code ListTasksQueryHandler}）。
 *
 * <p>{@code isArchived} 默认值在本处填充为 {@code false}（对齐 API 文档默认行为）；
 * 传 {@code null} 的语义是"前端未显式指定归档过滤 → 只看活跃"。若前端确实希望
 * 同时看活跃与归档，应显式传两次查询或扩展一个 {@code BOTH} 枚举。
 */
@Component
public class ListKnowledgeQueryHandler
        implements QueryHandler<ListKnowledgeQuery, KnowledgePageView<KnowledgeListItem>> {

    private final KnowledgeViewRepository repository;

    public ListKnowledgeQueryHandler(KnowledgeViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public KnowledgePageView<KnowledgeListItem> handle(ListKnowledgeQuery query) {
        Boolean isArchived = query.isArchived() == null ? Boolean.FALSE : query.isArchived();
        return repository.findKnowledgeList(
                query.projectId(),
                query.taskId(),
                query.priority(),
                query.tag(),
                isArchived,
                query.page(),
                query.size()
        );
    }
}
