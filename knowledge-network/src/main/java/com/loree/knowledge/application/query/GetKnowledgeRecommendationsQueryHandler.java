package com.loree.knowledge.application.query;

import com.loree.knowledge.domain.knowledge.KnowledgeNotFoundException;
import com.loree.knowledge.domain.knowledge.RelationRecommendationService;
import com.loree.knowledge.domain.knowledge.RelationRecommendationService.RelationRecommendation;
import com.loree.knowledge.infrastructure.projection.KnowledgeViewRepository;
import com.loree.shared.cqrs.QueryHandler;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link GetKnowledgeRecommendationsQuery} 处理器（Phase 3 / M2 块 D3）。
 *
 * <h3>流程</h3>
 * <ol>
 *   <li>{@code findRecommendationSource(knowledgeId)} 读源上下文；不存在 →
 *       抛 {@link KnowledgeNotFoundException}（Web 层映射 40403）</li>
 *   <li>{@code findRecommendationCandidates(source, limit*5)} 粗过滤候选集</li>
 *   <li>领域服务 {@link RelationRecommendationService#recommend} 排序 + 归属 matchReason</li>
 *   <li>领域结果 {@link RelationRecommendation} → {@link RecommendationItem} 映射后应用 {@code limit} 截断</li>
 * </ol>
 *
 * <h3>粗过滤倍率</h3>
 * SQL 层按 {@code updated_at DESC} 取 {@code limit × 5}，为领域服务的“共同标签数量降序”
 * 等二次排序留一定空间。上限 {@code GetKnowledgeRecommendationsQuery.MAX_LIMIT} = 50，
 * 粗过滤最多扫 250 行，对 JSONB 索引 + idx_knowledge_list_tags GIN 影响可控。
 *
 * <h3>领域服务装配</h3>
 * 领域服务是无状态、框架中立的（ArchUnit 禁止 {@code ..domain..} 依赖 Spring），
 * 应用层处理器内部直接 {@code new} 即可，无需额外 {@code @Configuration}。
 */
@Component
public class GetKnowledgeRecommendationsQueryHandler
        implements QueryHandler<GetKnowledgeRecommendationsQuery, List<RecommendationItem>> {

    private static final int SQL_OVERSCAN_MULTIPLIER = 5;

    private final KnowledgeViewRepository repository;
    private final RelationRecommendationService recommender = new RelationRecommendationService();

    public GetKnowledgeRecommendationsQueryHandler(KnowledgeViewRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<RecommendationItem> handle(GetKnowledgeRecommendationsQuery query) {
        RelationRecommendationService.Source source = repository
                .findRecommendationSource(query.knowledgeId())
                .orElseThrow(() -> new KnowledgeNotFoundException(query.knowledgeId()));

        int sqlLimit = Math.min(query.limit() * SQL_OVERSCAN_MULTIPLIER,
                GetKnowledgeRecommendationsQuery.MAX_LIMIT * SQL_OVERSCAN_MULTIPLIER);

        List<RelationRecommendationService.Candidate> candidates =
                repository.findRecommendationCandidates(source, sqlLimit);

        List<RelationRecommendation> ranked = recommender.recommend(source, candidates);

        int effectiveLimit = Math.min(ranked.size(), query.limit());
        List<RecommendationItem> items = new ArrayList<>(effectiveLimit);
        for (int i = 0; i < effectiveLimit; i++) {
            items.add(RecommendationItem.from(ranked.get(i)));
        }
        return List.copyOf(items);
    }
}
