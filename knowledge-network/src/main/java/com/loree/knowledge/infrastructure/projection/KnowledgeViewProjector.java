package com.loree.knowledge.infrastructure.projection;

import com.loree.knowledge.domain.knowledge.KnowledgeEvent;
import com.loree.knowledge.domain.knowledge.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Knowledge 聚合事件到 4 张读模型表的投影器（Phase 3 / M2 块 C1）。
 *
 * <h3>触发时机</h3>
 * 订阅 {@link KnowledgeEvent}，在 Write Side 事务 <b>AFTER_COMMIT</b> 后执行，
 * 与 M1 的 {@code TaskViewProjector} / {@code ProjectViewProjector} 同构。
 *
 * <h3>事件分支</h3>
 * <ul>
 *   <li>{@link KnowledgeEvent.Deposited} —— 插入 list+detail 行、每个 tag UPSERT 到 tag_view、
 *       stats.active_count +1。独立创建场景的 {@code taskId} 为 null，直接透传。</li>
 *   <li>{@link KnowledgeEvent.ContentUpdated} —— 刷 list+detail 的 content + updated_at</li>
 *   <li>{@link KnowledgeEvent.TagsUpdated} —— 刷 list+detail 的 tags + updated_at；
 *       同时 diff 出 added / removed 集合，added 走 UPSERT +1，removed 走 -1</li>
 *   <li>{@link KnowledgeEvent.PriorityChanged} —— 刷 list+detail 的 priority + updated_at</li>
 *   <li>{@link KnowledgeEvent.Archived} —— 刷 list+detail 为 is_archived=true；
 *       stats.active_count -1、archived_count +1；tag_view 按"归档不递减"不动</li>
 *   <li>{@link KnowledgeEvent.Restored} —— 反向刷 is_archived=false、archived_at=NULL；
 *       stats.active_count +1、archived_count -1</li>
 * </ul>
 *
 * <h3>C1 范围外</h3>
 * <ul>
 *   <li>{@code list_view.link_count} / {@code detail_view.linked_ids} / stats.link_count /
 *       stats.orphan_count → 留给 C2 {@code KnowledgeLinkViewProjector}</li>
 *   <li>{@code stats.week_new_count / week_new_link_count / last_inspection_at} →
 *       留给 M3 Inspection 定时任务批量重算</li>
 *   <li>{@code project_view.name} 变更时对 list/detail 的 {@code project_name} 冗余刷新 →
 *       M1 侧 ProjectRenamed 事件落地后补</li>
 * </ul>
 *
 * <h3>陈旧 / 错序事件防御</h3>
 * 若目标行不存在（理论上命令链已拦截非法 projectId / knowledgeId），投影记 WARN 后跳过，
 * 不抛异常阻塞事件流；这与 {@code TaskViewProjector} 的风格保持一致。
 */
@Component
class KnowledgeViewProjector {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeViewProjector.class);

    private final KnowledgeViewRepository repo;

    KnowledgeViewProjector(KnowledgeViewRepository repo) {
        this.repo = repo;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(KnowledgeEvent event) {
        switch (event) {
            case KnowledgeEvent.Deposited e -> onDeposited(e);
            case KnowledgeEvent.ContentUpdated e -> onContentUpdated(e);
            case KnowledgeEvent.TagsUpdated e -> onTagsUpdated(e);
            case KnowledgeEvent.PriorityChanged e -> onPriorityChanged(e);
            case KnowledgeEvent.Archived e -> onArchived(e);
            case KnowledgeEvent.Restored e -> onRestored(e);
        }
    }

    // ===================================================================== 事件分支

    private void onDeposited(KnowledgeEvent.Deposited e) {
        UUID knowledgeId = e.knowledgeId().value();

        Optional<String> projectName = repo.findProjectName(e.projectId());
        if (projectName.isEmpty()) {
            log.warn("KnowledgeDeposited 投影跳过：project_id={} 在 project_view 不存在，knowledge_id={}",
                    e.projectId(), knowledgeId);
            return;
        }

        List<String> tagNames = tagNamesOf(e);
        int rows = repo.insertViews(
                knowledgeId,
                e.taskId(), // 允许 null
                e.projectId(),
                projectName.get(),
                e.content().value(),
                tagNames,
                e.priority().name(),
                e.occurredAt());
        if (rows == 0) {
            log.warn("KnowledgeDeposited 投影到 list/detail 被忽略：knowledge_id={} 已存在（事件可能被重放）",
                    knowledgeId);
            return;
        }

        for (String tagName : tagNames) {
            repo.upsertTag(tagName, e.occurredAt());
        }

        int statsRows = repo.bumpStatsOnDeposit(e.occurredAt());
        if (statsRows == 0) {
            log.warn("KnowledgeDeposited 更新 network_stats 失败：单行 id=1 缺失，knowledge_id={}",
                    knowledgeId);
        }
    }

    private void onContentUpdated(KnowledgeEvent.ContentUpdated e) {
        UUID id = e.knowledgeId().value();
        int rows = repo.updateContent(id, e.newContent().value(), e.occurredAt());
        warnIfMissed(rows, "KnowledgeContentUpdated", id);
    }

    private void onTagsUpdated(KnowledgeEvent.TagsUpdated e) {
        UUID id = e.knowledgeId().value();

        // 读旧 tags 做 diff，决定 tag_view 上要 +1 / -1 的标签。
        // 若 list_view 行不存在（漏投），跳过整个分支。
        Optional<List<String>> before = repo.findCurrentTags(id);
        if (before.isEmpty()) {
            log.warn("KnowledgeTagsUpdated 投影跳过：knowledge_id={} 在 list_view 不存在", id);
            return;
        }

        List<String> newTags = tagNamesOf(e);

        int rows = repo.updateTags(id, newTags, e.occurredAt());
        if (rows == 0) {
            // list_view 存在但 UPDATE 未命中，理论上不会发生；保底 warn
            log.warn("KnowledgeTagsUpdated 投影到 list/detail 全部未命中：knowledge_id={}", id);
            return;
        }

        Set<String> oldSet = new HashSet<>(before.get());
        Set<String> newSet = new HashSet<>(newTags);

        for (String name : newTags) {
            if (!oldSet.contains(name)) {
                repo.upsertTag(name, e.occurredAt());
            }
        }
        for (String name : before.get()) {
            if (!newSet.contains(name)) {
                repo.decrementTag(name);
            }
        }
    }

    private void onPriorityChanged(KnowledgeEvent.PriorityChanged e) {
        UUID id = e.knowledgeId().value();
        int rows = repo.updatePriority(id, e.newPriority().name(), e.occurredAt());
        warnIfMissed(rows, "KnowledgePriorityChanged", id);
    }

    private void onArchived(KnowledgeEvent.Archived e) {
        UUID id = e.knowledgeId().value();
        int rows = repo.archive(id, e.occurredAt());
        if (rows == 0) {
            log.warn("KnowledgeArchived 投影跳过：knowledge_id={} 在读模型不存在", id);
            return;
        }
        int statsRows = repo.bumpStatsOnArchive(e.occurredAt());
        if (statsRows == 0) {
            log.warn("KnowledgeArchived 更新 network_stats 失败：单行 id=1 缺失，knowledge_id={}", id);
        }
    }

    private void onRestored(KnowledgeEvent.Restored e) {
        UUID id = e.knowledgeId().value();
        int rows = repo.restore(id, e.occurredAt());
        if (rows == 0) {
            log.warn("KnowledgeRestored 投影跳过：knowledge_id={} 在读模型不存在", id);
            return;
        }
        int statsRows = repo.bumpStatsOnRestore(e.occurredAt());
        if (statsRows == 0) {
            log.warn("KnowledgeRestored 更新 network_stats 失败：单行 id=1 缺失，knowledge_id={}", id);
        }
    }

    // ===================================================================== 私有工具

    private void warnIfMissed(int affectedRows, String eventLabel, UUID knowledgeId) {
        if (affectedRows == 0) {
            log.warn("{} 投影跳过：knowledge_id={} 在读模型不存在", eventLabel, knowledgeId);
        }
    }

    private static List<String> tagNamesOf(KnowledgeEvent.Deposited e) {
        return toNames(e.tags().tags());
    }

    private static List<String> tagNamesOf(KnowledgeEvent.TagsUpdated e) {
        return toNames(e.newTags().tags());
    }

    private static List<String> toNames(List<Tag> tags) {
        List<String> names = new ArrayList<>(tags.size());
        for (Tag t : tags) {
            names.add(t.name());
        }
        return names;
    }
}
