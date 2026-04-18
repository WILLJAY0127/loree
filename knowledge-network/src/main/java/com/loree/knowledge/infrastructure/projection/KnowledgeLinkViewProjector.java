package com.loree.knowledge.infrastructure.projection;

import com.loree.knowledge.domain.knowledge.KnowledgeEvent;
import com.loree.knowledge.domain.knowledge.Tag;
import com.loree.knowledge.domain.link.KnowledgeLinkEvent;
import com.loree.knowledge.infrastructure.projection.KnowledgeLinkViewRepository.EndpointSnapshot;
import com.loree.knowledge.infrastructure.projection.KnowledgeLinkViewRepository.ListSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * KnowledgeLink 事件投影 + Knowledge 内容/状态级联到 link_view + orphan_count 维护
 * （Phase 3 / M2 块 C2）。
 *
 * <h3>订阅两类事件</h3>
 * <ul>
 *   <li>{@link KnowledgeLinkEvent.Created / Removed} —— 主投影：
 *       写 {@code knowledge_link_view}、联动 list.link_count / detail.linked_ids /
 *       stats.link_count、按需调整 stats.orphan_count</li>
 *   <li>{@link KnowledgeEvent.ContentUpdated / TagsUpdated} —— 级联副本：
 *       刷 {@code knowledge_link_view.from_content / to_content / from_tags / to_tags}
 *       （Link 事件 payload 不冗余可变字段，投影器保证最终一致）</li>
 *   <li>{@link KnowledgeEvent.Deposited / Archived / Restored} —— orphan_count 单侧维护：
 *       新沉淀 +1；归档且曾为孤岛 -1；恢复且当前孤岛 +1。
 *       C1 的 {@link KnowledgeViewProjector} 不管 orphan_count，由本 Projector 统一兜底，
 *       职责边界：link_count 相关即属本类</li>
 * </ul>
 *
 * <h3>orphan_count 的定义与转换</h3>
 * <pre>
 *   orphan_count = count(knowledge_list_view WHERE is_archived=false AND link_count=0)
 * </pre>
 * <ul>
 *   <li>Deposited(active, link_count=0) → +1</li>
 *   <li>LinkCreated：每个端点若"创建前 link_count=0 且 active" → -1（首次脱孤）</li>
 *   <li>LinkRemoved：每个端点若"删除后 link_count=0 且 active" → +1（变回孤岛）</li>
 *   <li>Archived：若归档前 link_count=0（即正处于孤岛态） → -1（归档不再计孤岛）</li>
 *   <li>Restored：若恢复后 link_count=0 → +1</li>
 * </ul>
 *
 * <h3>与归档级联清理的协作</h3>
 * {@code KnowledgeArchivedLinkCleaner} 监听 Archived 后会调用 RemoveLink 命令链移除所有
 * 关联。每次移除触发本类的 onLinkRemoved；此时 X 已 is_archived=true，故 X 侧不计 orphan，
 * 只会影响对端 Y 的 orphan_count。结果等价于"Archive 时把 X 从孤岛池拿走、把对端 Y 放入孤岛"。
 *
 * <h3>陈旧事件防御</h3>
 * 与 C1 一致：行未命中记 WARN，不抛异常阻塞事件流。
 */
@Component
class KnowledgeLinkViewProjector {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeLinkViewProjector.class);

    private final KnowledgeLinkViewRepository linkRepo;

    KnowledgeLinkViewProjector(KnowledgeLinkViewRepository linkRepo) {
        this.linkRepo = linkRepo;
    }

    // ==================================================================== Link 主投影

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onLink(KnowledgeLinkEvent event) {
        switch (event) {
            case KnowledgeLinkEvent.Created e -> onLinkCreated(e);
            case KnowledgeLinkEvent.Removed e -> onLinkRemoved(e);
        }
    }

    private void onLinkCreated(KnowledgeLinkEvent.Created e) {
        UUID linkId = e.linkId().value();
        UUID fromId = e.fromId().value();
        UUID toId = e.toId().value();

        Optional<EndpointSnapshot> from = linkRepo.readEndpointSnapshot(fromId);
        Optional<EndpointSnapshot> to = linkRepo.readEndpointSnapshot(toId);
        if (from.isEmpty() || to.isEmpty()) {
            log.warn("KnowledgeLinkCreated 投影跳过：端点在 list_view 不存在，link_id={}, from={}, to={}",
                    linkId, fromId, toId);
            return;
        }

        // 读端点"加边前"的 list 快照，决定 orphan 转换
        ListSnapshot fromBefore = readSnapshotOr(fromId);
        ListSnapshot toBefore = readSnapshotOr(toId);

        int insertRows = linkRepo.insertLink(linkId, fromId, toId,
                from.get().content(), to.get().content(),
                from.get().tags(), to.get().tags(),
                e.occurredAt());
        if (insertRows == 0) {
            log.warn("KnowledgeLinkCreated 插入 link_view 被忽略：link_id={} 已存在（事件可能被重放）",
                    linkId);
            return;
        }

        // list.link_count +1 双侧
        warnIfMissed(linkRepo.incListLinkCount(fromId, e.occurredAt()),
                "KnowledgeLinkCreated/from_list", fromId);
        warnIfMissed(linkRepo.incListLinkCount(toId, e.occurredAt()),
                "KnowledgeLinkCreated/to_list", toId);

        // detail.linked_ids 双侧各自追加对方 ID
        warnIfMissed(linkRepo.detailAddLinked(fromId, toId, e.occurredAt()),
                "KnowledgeLinkCreated/from_detail", fromId);
        warnIfMissed(linkRepo.detailAddLinked(toId, fromId, e.occurredAt()),
                "KnowledgeLinkCreated/to_detail", toId);

        // stats.link_count +1
        linkRepo.bumpStatsLinkCount(+1, e.occurredAt());

        // orphan 转换：端点若"加边前"为活跃且 link_count=0，则脱孤 -1
        int orphanDelta = 0;
        if (fromBefore != null && !fromBefore.isArchived() && fromBefore.linkCount() == 0) {
            orphanDelta--;
        }
        if (toBefore != null && !toBefore.isArchived() && toBefore.linkCount() == 0) {
            orphanDelta--;
        }
        if (orphanDelta != 0) {
            linkRepo.bumpStatsOrphanCount(orphanDelta, e.occurredAt());
        }
    }

    private void onLinkRemoved(KnowledgeLinkEvent.Removed e) {
        UUID linkId = e.linkId().value();
        UUID fromId = e.fromId().value();
        UUID toId = e.toId().value();

        int deletedRows = linkRepo.deleteLink(linkId);
        if (deletedRows == 0) {
            log.warn("KnowledgeLinkRemoved 跳过 link_view 删除：link_id={} 已不存在", linkId);
            // 继续走联动刷新，但若 link_view 已缺失，list.link_count / detail.linked_ids 也大概率不需要动
            return;
        }

        // list.link_count -1 双侧
        warnIfMissed(linkRepo.decListLinkCount(fromId, e.occurredAt()),
                "KnowledgeLinkRemoved/from_list", fromId);
        warnIfMissed(linkRepo.decListLinkCount(toId, e.occurredAt()),
                "KnowledgeLinkRemoved/to_list", toId);

        // detail.linked_ids 双侧互除
        warnIfMissed(linkRepo.detailRemoveLinked(fromId, toId, e.occurredAt()),
                "KnowledgeLinkRemoved/from_detail", fromId);
        warnIfMissed(linkRepo.detailRemoveLinked(toId, fromId, e.occurredAt()),
                "KnowledgeLinkRemoved/to_detail", toId);

        // stats.link_count -1
        linkRepo.bumpStatsLinkCount(-1, e.occurredAt());

        // orphan 转换：-1 后 link_count=0 且活跃 → 变回孤岛 +1
        ListSnapshot fromAfter = readSnapshotOr(fromId);
        ListSnapshot toAfter = readSnapshotOr(toId);
        int orphanDelta = 0;
        if (fromAfter != null && !fromAfter.isArchived() && fromAfter.linkCount() == 0) {
            orphanDelta++;
        }
        if (toAfter != null && !toAfter.isArchived() && toAfter.linkCount() == 0) {
            orphanDelta++;
        }
        if (orphanDelta != 0) {
            linkRepo.bumpStatsOrphanCount(orphanDelta, e.occurredAt());
        }
    }

    // ==================================================================== Knowledge 事件级联

    /**
     * 监听 Knowledge 事件维护"冗余列"与"orphan_count"。
     *
     * <p>C1 已经订阅 {@link KnowledgeEvent} 做 list/detail/tag_view/stats 活跃归档计数；
     * 本方法只关心 content/tags 的冗余副本 + link_count 关联的 orphan_count 转换，职责不重叠。
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onKnowledge(KnowledgeEvent event) {
        switch (event) {
            case KnowledgeEvent.ContentUpdated e -> linkRepo.cascadeContent(
                    e.knowledgeId().value(), e.newContent().value());
            case KnowledgeEvent.TagsUpdated e -> linkRepo.cascadeTags(
                    e.knowledgeId().value(), toNames(e.newTags().tags()));
            case KnowledgeEvent.Deposited e -> onDeposited(e);
            case KnowledgeEvent.Archived e -> onArchived(e);
            case KnowledgeEvent.Restored e -> onRestored(e);
            case KnowledgeEvent.PriorityChanged ignored -> {
                // priority 不影响 link_view / orphan_count；显式写出保持 switch 穷尽性
            }
        }
    }

    private void onDeposited(KnowledgeEvent.Deposited e) {
        // 新知识点刚入库，link_count=0，若活跃则立即纳入孤岛池
        // 归档状态在沉淀时恒为 false（Knowledge.deposit 只产生 ACTIVE 态），所以必 +1
        linkRepo.bumpStatsOrphanCount(+1, e.occurredAt());
    }

    private void onArchived(KnowledgeEvent.Archived e) {
        // 关键：要用"归档前"的 link_count 判断；但 KnowledgeViewProjector 的 is_archived=true
        // 更新与本方法都在 AFTER_COMMIT 链上，顺序不保证。
        //
        // 两种可能：
        //  1) C1 先跑：本方法读到 is_archived=true + link_count=N（未变） → 以"归档前"数据判断 ✓
        //  2) 本方法先跑：读到 is_archived=false + link_count=N（还没归档） → 仍是归档前数据 ✓
        //
        // 无论顺序，link_count 都是"归档前"的值。我们只关心它是否为 0，据此决定孤岛 -1。
        // 归档后该行 is_archived 最终会变 true（由 C1 完成），orphan 计数不需本方法再读 is_archived。
        Optional<ListSnapshot> snap = linkRepo.readListSnapshot(e.knowledgeId().value());
        if (snap.isEmpty()) {
            log.warn("KnowledgeArchived 的 orphan 调整跳过：knowledge_id={} 在 list_view 不存在",
                    e.knowledgeId().value());
            return;
        }
        if (snap.get().linkCount() == 0) {
            linkRepo.bumpStatsOrphanCount(-1, e.occurredAt());
        }
    }

    private void onRestored(KnowledgeEvent.Restored e) {
        // 恢复后若该知识点 link_count=0，应重新纳入孤岛池。
        // 归档时会经 KnowledgeArchivedLinkCleaner 把所有链接删除，所以恢复时 link_count 多为 0。
        Optional<ListSnapshot> snap = linkRepo.readListSnapshot(e.knowledgeId().value());
        if (snap.isEmpty()) {
            log.warn("KnowledgeRestored 的 orphan 调整跳过：knowledge_id={} 在 list_view 不存在",
                    e.knowledgeId().value());
            return;
        }
        if (snap.get().linkCount() == 0) {
            linkRepo.bumpStatsOrphanCount(+1, e.occurredAt());
        }
    }

    // ==================================================================== 私有工具

    private ListSnapshot readSnapshotOr(UUID knowledgeId) {
        return linkRepo.readListSnapshot(knowledgeId).orElse(null);
    }

    private void warnIfMissed(int affectedRows, String eventLabel, UUID id) {
        if (affectedRows == 0) {
            log.warn("{} 投影跳过：id={} 在读模型不存在", eventLabel, id);
        }
    }

    private static List<String> toNames(List<Tag> tags) {
        List<String> names = new ArrayList<>(tags.size());
        for (Tag t : tags) {
            names.add(t.name());
        }
        return names;
    }
}
