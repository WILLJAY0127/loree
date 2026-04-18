package com.loree.knowledge.application.listener;

import com.loree.knowledge.application.command.RemoveKnowledgeLinkCommand;
import com.loree.knowledge.application.command.RemoveKnowledgeLinkCommandHandler;
import com.loree.knowledge.domain.knowledge.KnowledgeEvent;
import com.loree.knowledge.domain.link.KnowledgeLinkAlreadyRemovedException;
import com.loree.knowledge.infrastructure.projection.KnowledgeLinkViewRepository;
import com.loree.knowledge.infrastructure.projection.KnowledgeLinkViewRepository.LinkEndpoints;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.UUID;

/**
 * 知识点归档级联断链器（Phase 3 / M2 块 C2）。
 *
 * <h3>职责</h3>
 * 监听 {@link KnowledgeEvent.Archived}，查出该知识点当前所有活跃 Link，
 * 为每条 Link 发 {@link RemoveKnowledgeLinkCommand}，走领域命令链写
 * {@link com.loree.knowledge.domain.link.KnowledgeLinkEvent.Removed} 事件，
 * 再由 {@code KnowledgeLinkViewProjector} 级联刷读模型。
 *
 * <h3>为什么走命令链而非直接改读模型</h3>
 * <ul>
 *   <li>事件溯源体系下"链路被删除"是领域事件，不可绕过 event_store 直写 view</li>
 *   <li>命令链复用现有幂等（{@link KnowledgeLinkAlreadyRemovedException} 保底）</li>
 *   <li>跨 BC 或 M3 Inspection 订阅 Removed 时能获得同等事件语义</li>
 * </ul>
 *
 * <h3>事务模型</h3>
 * <ul>
 *   <li>{@code @TransactionalEventListener(AFTER_COMMIT)} —— 仅当 Archive 主事务成功提交
 *       后才级联，避免误清理</li>
 *   <li>{@code propagation = REQUIRES_NEW} —— 在 Archive 写事务外开新事务处理清理；
 *       单条 Link 失败不影响后续 Link 与 Archive 本身</li>
 *   <li>当前实现一次性处理所有 Link；如未来出现"一归档拖走上千条链接"的热点，
 *       可拆分为批量异步任务</li>
 * </ul>
 *
 * <h3>幂等与容错</h3>
 * 某条 Link 可能在查询后、命令前已被其它路径删除；此时
 * {@link KnowledgeLinkAlreadyRemovedException} 将被 <b>吞掉并记 DEBUG</b>，
 * 不影响本次清理与后续事件流。
 *
 * <h3>Projector 依赖说明</h3>
 * 复用 {@link KnowledgeLinkViewRepository#findActiveLinksOf(UUID)}，从读模型而非
 * {@code event_store} 反查活跃 Link：
 * <ul>
 *   <li>读模型有稳定主键索引，查询效率显著高于扫 event_store</li>
 *   <li>AFTER_COMMIT 时读模型已是"Archive 之后、清理之前"的状态；投影器会在后续
 *       {@link com.loree.knowledge.domain.link.KnowledgeLinkEvent.Removed} 触发时
 *       同步清理 link_view 本身，数据一致性由命令链闭环保证</li>
 * </ul>
 */
@Component
public class KnowledgeArchivedLinkCleaner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeArchivedLinkCleaner.class);

    private final KnowledgeLinkViewRepository linkRepo;
    private final RemoveKnowledgeLinkCommandHandler removeHandler;

    public KnowledgeArchivedLinkCleaner(KnowledgeLinkViewRepository linkRepo,
                                        RemoveKnowledgeLinkCommandHandler removeHandler) {
        this.linkRepo = linkRepo;
        this.removeHandler = removeHandler;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(KnowledgeEvent.Archived event) {
        UUID knowledgeId = event.knowledgeId().value();
        List<LinkEndpoints> activeLinks = linkRepo.findActiveLinksOf(knowledgeId);
        if (activeLinks.isEmpty()) {
            return;
        }

        int removed = 0;
        for (LinkEndpoints link : activeLinks) {
            try {
                removeHandler.handle(new RemoveKnowledgeLinkCommand(link.linkId()));
                removed++;
            } catch (KnowledgeLinkAlreadyRemovedException alreadyRemoved) {
                log.debug("级联清理时发现 Link {} 已被删除，忽略", link.linkId());
            }
        }
        log.info("KnowledgeArchived 级联清理：knowledge_id={} 共处理 {} 条 Link，实际删除 {} 条",
                knowledgeId, activeLinks.size(), removed);
    }
}
