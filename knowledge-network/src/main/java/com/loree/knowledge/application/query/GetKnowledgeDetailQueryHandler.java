package com.loree.knowledge.application.query;

import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.knowledge.infrastructure.projection.KnowledgeViewRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

/**
 * {@link GetKnowledgeDetailQuery} 处理器。
 *
 * <p>两步读：
 * <ol>
 *   <li>查 {@code knowledge_detail_view}；行不存在 → 抛 {@link KnowledgeNotFoundException}
 *       （Web 层映射 40403 / 404）</li>
 *   <li>查 {@code knowledge_link_view} 取所有以该知识点为端点的链接，翻转端点后填入
 *       {@code linkedKnowledge}；无关联时返回空列表</li>
 * </ol>
 *
 * <p>{@code reviewNotes} 由 M3 ReviewScheduling 回写到 {@code knowledge_detail_view.review_notes}，
 * Phase 3 / M2 阶段一律返回空列表（占位字段）。
 */
@Component
public class GetKnowledgeDetailQueryHandler
        implements QueryHandler<GetKnowledgeDetailQuery, KnowledgeDetailView> {

    private final KnowledgeViewRepository repository;

    public GetKnowledgeDetailQueryHandler(KnowledgeViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public KnowledgeDetailView handle(GetKnowledgeDetailQuery query) {
        return repository.findKnowledgeDetail(query.knowledgeId())
                .orElseThrow(() -> new KnowledgeNotFoundException(query.knowledgeId()));
    }
}
