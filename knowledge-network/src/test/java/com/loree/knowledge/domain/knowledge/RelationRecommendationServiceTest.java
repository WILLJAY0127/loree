package com.loree.knowledge.domain.knowledge;

import com.loree.knowledge.domain.knowledge.RelationRecommendationService.Candidate;
import com.loree.knowledge.domain.knowledge.RelationRecommendationService.MatchReason;
import com.loree.knowledge.domain.knowledge.RelationRecommendationService.RelationRecommendation;
import com.loree.knowledge.domain.knowledge.RelationRecommendationService.Source;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link RelationRecommendationService} 纯领域单元测试。
 *
 * <p>不加载 Spring 上下文；也不依赖应用层 DTO（ArchUnit 保证领域层不得依赖
 * {@code ..application..}）。覆盖：
 * <ul>
 *   <li>三种匹配理由（COMMON_TAG / SAME_PROJECT / SAME_TASK）各自命中 + 归属</li>
 *   <li>优先级：共同标签 &gt; 同项目 &gt; 同任务</li>
 *   <li>同类别内二次排序：共同标签数量降序 → updatedAt 降序</li>
 *   <li>自身必被过滤；空候选、无命中都返回空列表</li>
 *   <li>空 tag 源依然能按 SAME_PROJECT / SAME_TASK 路径推出候选</li>
 * </ul>
 */
class RelationRecommendationServiceTest {

    private static final UUID PROJECT_A = UUID.randomUUID();
    private static final UUID PROJECT_B = UUID.randomUUID();
    private static final UUID TASK_A = UUID.randomUUID();
    private static final UUID TASK_B = UUID.randomUUID();

    private final RelationRecommendationService service = new RelationRecommendationService();

    @Nested
    @DisplayName("构造期参数校验")
    class Construction {

        @Test
        @DisplayName("Source 缺 knowledgeId → NPE")
        void source_rejects_null_knowledgeId() {
            assertThatThrownBy(() -> new Source(null, PROJECT_A, null, List.of()))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Source 缺 projectId → NPE")
        void source_rejects_null_projectId() {
            assertThatThrownBy(() -> new Source(UUID.randomUUID(), null, null, List.of()))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("Source.tags=null 视作空列表")
        void source_null_tags_treated_as_empty() {
            Source s = new Source(UUID.randomUUID(), PROJECT_A, null, null);
            assertThat(s.tags()).isEmpty();
        }
    }

    @Nested
    @DisplayName("基础匹配分支")
    class Matching {

        @Test
        @DisplayName("共同标签命中 → COMMON_TAG + commonTags")
        void common_tag_hit() {
            Source src = source(List.of("递归", "函数式"));
            Candidate c = candidateWithTags(List.of("递归", "Python"), PROJECT_B, TASK_B);

            List<RelationRecommendation> result = service.recommend(src, List.of(c));

            assertThat(result).hasSize(1);
            RelationRecommendation item = result.get(0);
            assertThat(item.matchReason()).isEqualTo(MatchReason.COMMON_TAG);
            assertThat(item.commonTags()).containsExactly("递归");
        }

        @Test
        @DisplayName("同项目无共同标签 → SAME_PROJECT + commonTags=[]")
        void same_project_hit() {
            Source src = source(List.of("递归"));
            Candidate c = candidateWithTags(List.of("民法"), PROJECT_A, TASK_B);

            List<RelationRecommendation> result = service.recommend(src, List.of(c));

            assertThat(result).hasSize(1);
            assertThat(result.get(0).matchReason()).isEqualTo(MatchReason.SAME_PROJECT);
            assertThat(result.get(0).commonTags()).isEmpty();
        }

        @Test
        @DisplayName("跨项目跨标签但同任务 → SAME_TASK + commonTags=[]")
        void same_task_hit() {
            Source src = new Source(UUID.randomUUID(), PROJECT_A, TASK_A, List.of("递归"));
            Candidate c = candidateAll(UUID.randomUUID(), PROJECT_B, TASK_A, List.of("民法"),
                    Instant.parse("2026-04-10T00:00:00Z"));

            List<RelationRecommendation> result = service.recommend(src, List.of(c));

            assertThat(result).hasSize(1);
            assertThat(result.get(0).matchReason()).isEqualTo(MatchReason.SAME_TASK);
        }

        @Test
        @DisplayName("源 taskId=null 时 SAME_TASK 分支失效")
        void null_source_task_disables_same_task() {
            Source src = new Source(UUID.randomUUID(), PROJECT_A, null, List.of("递归"));
            Candidate c = candidateAll(UUID.randomUUID(), PROJECT_B, TASK_A, List.of("民法"),
                    Instant.parse("2026-04-10T00:00:00Z"));

            List<RelationRecommendation> result = service.recommend(src, List.of(c));

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("三条件都不命中 → 不纳入推荐")
        void no_hit_returns_empty() {
            Source src = new Source(UUID.randomUUID(), PROJECT_A, TASK_A, List.of("递归"));
            Candidate c = candidateAll(UUID.randomUUID(), PROJECT_B, TASK_B, List.of("民法"),
                    Instant.parse("2026-04-10T00:00:00Z"));

            assertThat(service.recommend(src, List.of(c))).isEmpty();
        }

        @Test
        @DisplayName("自身必被过滤")
        void self_filtered_out() {
            UUID selfId = UUID.randomUUID();
            Source src = new Source(selfId, PROJECT_A, TASK_A, List.of("递归"));
            Candidate self = candidateAll(selfId, PROJECT_A, TASK_A, List.of("递归"),
                    Instant.parse("2026-04-10T00:00:00Z"));

            assertThat(service.recommend(src, List.of(self))).isEmpty();
        }
    }

    @Nested
    @DisplayName("排序与优先级")
    class Ordering {

        @Test
        @DisplayName("COMMON_TAG 先于 SAME_PROJECT 先于 SAME_TASK")
        void reason_priority_order() {
            Source src = new Source(UUID.randomUUID(), PROJECT_A, TASK_A, List.of("递归", "函数式"));

            Candidate commonTag = candidateAll(UUID.randomUUID(), PROJECT_B, TASK_B,
                    List.of("递归"), Instant.parse("2026-04-10T00:00:00Z"));
            Candidate sameProject = candidateAll(UUID.randomUUID(), PROJECT_A, TASK_B,
                    List.of("民法"), Instant.parse("2026-04-11T00:00:00Z"));
            Candidate sameTask = candidateAll(UUID.randomUUID(), PROJECT_B, TASK_A,
                    List.of("民法"), Instant.parse("2026-04-12T00:00:00Z"));

            List<RelationRecommendation> result = service.recommend(
                    src, List.of(sameTask, sameProject, commonTag));

            assertThat(result).extracting(RelationRecommendation::matchReason)
                    .containsExactly(
                            MatchReason.COMMON_TAG,
                            MatchReason.SAME_PROJECT,
                            MatchReason.SAME_TASK);
        }

        @Test
        @DisplayName("同为 COMMON_TAG：共同标签数量降序")
        void common_tag_count_desc() {
            Source src = new Source(UUID.randomUUID(), PROJECT_A, null,
                    List.of("递归", "函数式", "Python"));

            Candidate single = candidateAll(UUID.randomUUID(), PROJECT_B, null,
                    List.of("递归"), Instant.parse("2026-04-15T00:00:00Z"));
            Candidate triple = candidateAll(UUID.randomUUID(), PROJECT_B, null,
                    List.of("递归", "函数式", "Python"), Instant.parse("2026-04-10T00:00:00Z"));
            Candidate pair = candidateAll(UUID.randomUUID(), PROJECT_B, null,
                    List.of("递归", "函数式"), Instant.parse("2026-04-12T00:00:00Z"));

            List<RelationRecommendation> result = service.recommend(src, List.of(single, triple, pair));

            assertThat(result).extracting(i -> i.commonTags().size())
                    .containsExactly(3, 2, 1);
        }

        @Test
        @DisplayName("同为 COMMON_TAG + 相同共同标签数：updatedAt 降序")
        void common_tag_updated_at_desc() {
            Source src = new Source(UUID.randomUUID(), PROJECT_A, null, List.of("递归"));

            Candidate older = candidateAll(UUID.randomUUID(), PROJECT_B, null,
                    List.of("递归"), Instant.parse("2026-04-01T00:00:00Z"));
            Candidate newer = candidateAll(UUID.randomUUID(), PROJECT_B, null,
                    List.of("递归"), Instant.parse("2026-04-15T00:00:00Z"));

            List<RelationRecommendation> result = service.recommend(src, List.of(older, newer));

            assertThat(result.get(0).knowledgeId()).isEqualTo(newer.knowledgeId());
            assertThat(result.get(1).knowledgeId()).isEqualTo(older.knowledgeId());
        }
    }

    @Nested
    @DisplayName("边界条件")
    class Edge {

        @Test
        @DisplayName("空候选 → 空结果")
        void empty_candidates() {
            Source src = source(List.of("递归"));
            assertThat(service.recommend(src, List.of())).isEmpty();
            assertThat(service.recommend(src, null)).isEmpty();
        }

        @Test
        @DisplayName("源无标签 → COMMON_TAG 不命中，SAME_PROJECT/SAME_TASK 仍可触发")
        void empty_source_tags() {
            Source src = new Source(UUID.randomUUID(), PROJECT_A, TASK_A, List.of());
            Candidate sameProject = candidateAll(UUID.randomUUID(), PROJECT_A, TASK_B,
                    List.of("递归"), Instant.parse("2026-04-10T00:00:00Z"));
            Candidate sameTask = candidateAll(UUID.randomUUID(), PROJECT_B, TASK_A,
                    List.of("民法"), Instant.parse("2026-04-11T00:00:00Z"));

            List<RelationRecommendation> result = service.recommend(src, List.of(sameTask, sameProject));

            assertThat(result).extracting(RelationRecommendation::matchReason)
                    .containsExactly(
                            MatchReason.SAME_PROJECT,
                            MatchReason.SAME_TASK);
            assertThat(result).allMatch(i -> i.commonTags().isEmpty());
        }

        @Test
        @DisplayName("共同标签保留源顺序，不受候选顺序影响")
        void common_tags_preserve_source_order() {
            Source src = source(List.of("递归", "函数式", "Python"));
            Candidate c = candidateWithTags(
                    List.of("Python", "递归", "函数式"), PROJECT_B, TASK_B);

            List<RelationRecommendation> result = service.recommend(src, List.of(c));

            assertThat(result.get(0).commonTags())
                    .containsExactly("递归", "函数式", "Python");
        }
    }

    // ================================================================== helpers

    private static Source source(List<String> tags) {
        return new Source(UUID.randomUUID(), PROJECT_A, TASK_A, tags);
    }

    private static Candidate candidateWithTags(List<String> tags, UUID projectId, UUID taskId) {
        return candidateAll(UUID.randomUUID(), projectId, taskId, tags,
                Instant.parse("2026-04-10T00:00:00Z"));
    }

    private static Candidate candidateAll(UUID id, UUID projectId, UUID taskId,
                                          List<String> tags, Instant updatedAt) {
        return new Candidate(id, projectId, taskId, "content-" + id, tags, updatedAt);
    }
}
