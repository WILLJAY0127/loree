package com.loree.knowledge.application.query;

import com.loree.knowledge.domain.knowledge.RelationRecommendationService.MatchReason;
import com.loree.knowledge.domain.knowledge.RelationRecommendationService.RelationRecommendation;

import java.util.List;
import java.util.UUID;

/**
 * 关联推荐条目 DTO（对齐 API 接口设计文档 §S3.3 GET /api/v1/knowledge/{id}/recommendations）。
 *
 * <h3>匹配原因 {@code matchReason}</h3>
 * <ul>
 *   <li>{@code COMMON_TAG} —— 与源知识点存在共同标签；{@code commonTags} 非空</li>
 *   <li>{@code SAME_PROJECT} —— 无共同标签但同项目；{@code commonTags} 为空数组</li>
 *   <li>{@code SAME_TASK} —— 无共同标签、跨项目，但同任务；{@code commonTags} 为空数组</li>
 * </ul>
 *
 * <p>匹配优先级：{@code COMMON_TAG > SAME_PROJECT > SAME_TASK}；同优先级内按共同标签
 * 数量（或创建时间）降序。排序策略在 {@code RelationRecommendationService} 中实现。
 *
 * <p>推荐列表的候选必须是：
 * <ul>
 *   <li>非源自身</li>
 *   <li>非归档态（{@code is_archived=false}）</li>
 *   <li>尚未与源建立活跃关联（{@code knowledge_link_view} 中无该对记录）</li>
 * </ul>
 */
public record RecommendationItem(
        UUID knowledgeId,
        String content,
        List<String> tags,
        String matchReason,
        List<String> commonTags
) {
    public static final String REASON_COMMON_TAG = "COMMON_TAG";
    public static final String REASON_SAME_PROJECT = "SAME_PROJECT";
    public static final String REASON_SAME_TASK = "SAME_TASK";

    /** 领域结果 → API DTO 映射。领域枚举与 API 字符串的转换集中在此，便于维护。 */
    public static RecommendationItem from(RelationRecommendation rec) {
        return new RecommendationItem(
                rec.knowledgeId(),
                rec.content(),
                rec.tags(),
                reasonToApi(rec.matchReason()),
                rec.commonTags()
        );
    }

    private static String reasonToApi(MatchReason reason) {
        return switch (reason) {
            case COMMON_TAG   -> REASON_COMMON_TAG;
            case SAME_PROJECT -> REASON_SAME_PROJECT;
            case SAME_TASK    -> REASON_SAME_TASK;
        };
    }
}
