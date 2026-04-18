package com.loree.knowledge.application.query;

import com.loree.knowledge.infrastructure.projection.KnowledgeViewRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * {@link ListTagsQuery} 处理器（Phase 3 / M2 块 D3）。
 *
 * <p>读 {@code tag_view} 读模型，不触达聚合与事件存储。
 * 空结果返回空列表，不抛异常（与 {@link ListKnowledgeQueryHandler} 风格一致）。
 */
@Component
public class ListTagsQueryHandler implements QueryHandler<ListTagsQuery, List<TagView>> {

    private final KnowledgeViewRepository repository;

    public ListTagsQueryHandler(KnowledgeViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<TagView> handle(ListTagsQuery query) {
        return repository.findTagsByUsage(query.keyword(), query.limit());
    }
}
