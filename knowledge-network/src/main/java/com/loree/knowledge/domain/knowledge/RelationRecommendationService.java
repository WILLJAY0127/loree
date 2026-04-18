package com.loree.knowledge.domain.knowledge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 关联推荐领域服务（Phase 3 / M2 块 D3）。
 *
 * <h3>职责</h3>
 * 把“源知识点 + 候选知识点”纯数据转换为带匹配理由的 {@link RelationRecommendation} 列表。
 * 不涉及 I/O / 事务 / 聚合加载，是典型的 Domain Service（与 {@code SchedulingEngine}
 * 同性质，便于单测覆盖排序规则）。
 *
 * <h3>框架中立</h3>
 * 本类不持有任何 Spring / Jakarta / Jackson 依赖，ArchUnit 保证领域层纯净（
 * {@code app/.../ArchitectureTest#domain_should_not_depend_on_spring} 等规则）。
 * 服务无状态、线程安全，应用层用 {@code new} 创建即可，或通过 {@code @Configuration}
 * 暴露为 Bean。
 *
 * <h3>匹配规则（对齐 PRD §5.2 关联推荐 + API §S3.3）</h3>
 * <ol>
 *   <li><b>共同标签</b>（优先级最高）：源与候选的 {@code tags} 交集非空 →
 *       {@link MatchReason#COMMON_TAG}</li>
 *   <li><b>同项目</b>：无共同标签，但 {@code projectId} 相同 →
 *       {@link MatchReason#SAME_PROJECT}</li>
 *   <li><b>同任务</b>：无共同标签、{@code projectId} 不同，但 {@code taskId} 相同且非 null
 *       → {@link MatchReason#SAME_TASK}。独立创建场景下 {@code taskId} 为 null，不进入此分支</li>
 *   <li>以上皆不满足：不纳入推荐</li>
 * </ol>
 *
 * <h3>排序</h3>
 * <ol>
 *   <li>按 {@code matchReason} 优先级：COMMON_TAG &gt; SAME_PROJECT &gt; SAME_TASK</li>
 *   <li>同类别内：
 *     <ul>
 *       <li>COMMON_TAG：共同标签数量降序 → 候选 {@code updatedAt} 降序</li>
 *       <li>SAME_PROJECT / SAME_TASK：候选 {@code updatedAt} 降序</li>
 *     </ul>
 *   </li>
 *   <li>最终 tie-break：{@code knowledgeId} 升序（保证测试稳定）</li>
 * </ol>
 *
 * <h3>调用方契约</h3>
 * <ul>
 *   <li>调用方负责过滤“已归档”与“已建立活跃关联”的候选——本服务只接干净的候选集</li>
 *   <li>调用方负责应用 {@code limit} 截断——本服务返回全量排序结果</li>
 * </ul>
 */
public final class RelationRecommendationService {

    /** 领域层匹配理由。应用层 DTO 负责映射到 API 字符串常量。 */
    public enum MatchReason {
        COMMON_TAG,
        SAME_PROJECT,
        SAME_TASK
    }

    /** 源知识点的推荐上下文。 */
    public record Source(
            UUID knowledgeId,
            UUID projectId,
            UUID taskId,
            List<String> tags
    ) {
        public Source {
            Objects.requireNonNull(knowledgeId, "knowledgeId 不可为空");
            Objects.requireNonNull(projectId, "projectId 不可为空");
            tags = tags == null ? List.of() : List.copyOf(tags);
        }
    }

    /** 候选知识点快照（经过归档 / 已关联过滤后传入）。 */
    public record Candidate(
            UUID knowledgeId,
            UUID projectId,
            UUID taskId,
            String content,
            List<String> tags,
            java.time.Instant updatedAt
    ) {
        public Candidate {
            Objects.requireNonNull(knowledgeId, "candidate.knowledgeId 不可为空");
            Objects.requireNonNull(projectId, "candidate.projectId 不可为空");
            tags = tags == null ? List.of() : List.copyOf(tags);
            Objects.requireNonNull(updatedAt, "candidate.updatedAt 不可为空");
        }
    }

    /** 排序后的推荐条目（领域结果，不感知 API/Jackson）。 */
    public record RelationRecommendation(
            UUID knowledgeId,
            String content,
            List<String> tags,
            MatchReason matchReason,
            List<String> commonTags
    ) {
        public RelationRecommendation {
            Objects.requireNonNull(knowledgeId, "knowledgeId 不可为空");
            Objects.requireNonNull(matchReason, "matchReason 不可为空");
            tags = tags == null ? List.of() : List.copyOf(tags);
            commonTags = commonTags == null ? List.of() : List.copyOf(commonTags);
        }
    }

    private static final int RANK_COMMON_TAG   = 1;
    private static final int RANK_SAME_PROJECT = 2;
    private static final int RANK_SAME_TASK    = 3;
    private static final int RANK_NONE         = Integer.MAX_VALUE;

    /**
     * 根据源 + 候选集生成排序后的推荐条目列表。
     *
     * @return 空列表表示没有任何候选命中任一规则；永远不会返回 {@code null}
     */
    public List<RelationRecommendation> recommend(Source source, List<Candidate> candidates) {
        Objects.requireNonNull(source, "source 不可为空");
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }

        List<Ranked> matched = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (candidate.knowledgeId().equals(source.knowledgeId())) {
                continue;
            }
            Ranked ranked = rank(source, candidate);
            if (ranked.rank == RANK_NONE) {
                continue;
            }
            matched.add(ranked);
        }

        matched.sort(Comparator
                .comparingInt((Ranked r) -> r.rank)
                .thenComparing(Comparator.comparingInt((Ranked r) -> r.commonTags.size()).reversed())
                .thenComparing(Comparator.comparing(
                        (Ranked r) -> r.candidate.updatedAt()).reversed())
                .thenComparing(r -> r.candidate.knowledgeId()));

        List<RelationRecommendation> items = new ArrayList<>(matched.size());
        for (Ranked r : matched) {
            items.add(new RelationRecommendation(
                    r.candidate.knowledgeId(),
                    r.candidate.content(),
                    r.candidate.tags(),
                    reasonOf(r.rank),
                    r.commonTags
            ));
        }
        return items;
    }

    private static Ranked rank(Source source, Candidate candidate) {
        List<String> common = intersect(source.tags(), candidate.tags());
        if (!common.isEmpty()) {
            return new Ranked(candidate, RANK_COMMON_TAG, common);
        }
        if (candidate.projectId().equals(source.projectId())) {
            return new Ranked(candidate, RANK_SAME_PROJECT, List.of());
        }
        if (source.taskId() != null
                && candidate.taskId() != null
                && candidate.taskId().equals(source.taskId())) {
            return new Ranked(candidate, RANK_SAME_TASK, List.of());
        }
        return new Ranked(candidate, RANK_NONE, List.of());
    }

    private static MatchReason reasonOf(int rank) {
        return switch (rank) {
            case RANK_COMMON_TAG   -> MatchReason.COMMON_TAG;
            case RANK_SAME_PROJECT -> MatchReason.SAME_PROJECT;
            case RANK_SAME_TASK    -> MatchReason.SAME_TASK;
            default -> throw new IllegalStateException("未知匹配等级：" + rank);
        };
    }

    /** 保留源标签原有顺序的有序集合交集；避免测试断言时被乱序折磨。 */
    private static List<String> intersect(List<String> sourceTags, List<String> candidateTags) {
        if (sourceTags.isEmpty() || candidateTags.isEmpty()) {
            return List.of();
        }
        Set<String> candidateSet = new LinkedHashSet<>(candidateTags);
        List<String> common = new ArrayList<>();
        for (String tag : sourceTags) {
            if (candidateSet.contains(tag) && !common.contains(tag)) {
                common.add(tag);
            }
        }
        return common;
    }

    private record Ranked(Candidate candidate, int rank, List<String> commonTags) {}
}
