package com.loree.knowledge.application.port;

import java.util.UUID;

/**
 * 知识点存在性校验端口（Hexagonal Port）。
 *
 * <h3>为什么需要</h3>
 * {@code CreateKnowledgeLinkCommand} 的 {@code fromId} / {@code toId} 必须都
 * 指向真实存在的 {@code Knowledge} 聚合，否则会产生"悬空 Link"，投影时
 * {@code knowledge_link_view} 的冗余 JOIN 会失败。
 *
 * <h3>语义边界：仅校验"存在"，不校验"非归档"</h3>
 * <ul>
 *   <li>"存在" = {@code event_store} 中至少有一条 {@code aggregate_type='Knowledge'}
 *       的事件（即历史上曾经 deposited）</li>
 *   <li>归档态（ARCHIVED）当前<b>允许</b>被关联，业务上视为"归档知识也可被新发现的知识引用"；
 *       如后续业务收紧，可在 projector 层通过 {@code knowledge_list_view.status='ACTIVE'}
 *       条件强化</li>
 * </ul>
 *
 * <h3>为什么不依赖 knowledge_list_view</h3>
 * Block B2（应用层命令）先于 Block C（投影器）交付；此时 {@code knowledge_list_view}
 * 可能尚未建成 / 填充。直接查 {@code event_store} 是更稳健的"源头判断"，
 * 避免投影滞后导致的误报 not-found。
 */
public interface KnowledgeExistenceChecker {

    /**
     * @return {@code true} 当 {@code event_store} 中存在该 knowledgeId 对应的 Knowledge 聚合
     */
    boolean exists(UUID knowledgeId);
}
