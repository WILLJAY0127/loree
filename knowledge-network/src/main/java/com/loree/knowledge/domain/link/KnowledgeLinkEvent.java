package com.loree.knowledge.domain.link;

import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.shared.domain.DomainEvent;
import com.loree.shared.domain.EventType;

import java.time.Instant;
import java.util.UUID;

/**
 * KnowledgeLink 聚合的领域事件。
 *
 * <h3>事件（2）</h3>
 * <ol>
 *   <li>{@link Created} —— 精神创建关联；payload 只含 3 个 ID，投影器自行 JOIN 冗余字段</li>
 *   <li>{@link Removed} —— 精神删除 / Knowledge 归档自动断链时触发</li>
 * </ol>
 *
 * <h3>事件 payload 为什么不冗余 content / tags</h3>
 * Knowledge 内容与标签属于<b>对方</b>聚合的可变字段；若 snapshot 进 Link 事件，
 * Knowledge 后续更新会让 Link 事件里的快照过时（event sourcing 事件不可变）。
 * 因此本聚合只记"两个 Knowledge 被连起来"的事实，
 * knowledge_link_view 投影器在写库时从 knowledge_list_view 读当前 content/tags 填入；
 * Knowledge 内容变动时另由 ContentUpdated / TagsUpdated 投影器同步刷新所有相关 Link 行。
 *
 * <h3>跨 BC 订阅</h3>
 * <ul>
 *   <li>{@link Created}  —— analytics (P1) 订阅统计</li>
 *   <li>{@link Removed}  —— analytics (P1) 订阅统计</li>
 * </ul>
 */
public sealed interface KnowledgeLinkEvent extends DomainEvent {

    KnowledgeLinkId linkId();

    @EventType("KnowledgeLinkCreated")
    record Created(
            UUID eventId,
            KnowledgeLinkId linkId,
            KnowledgeId fromId,
            KnowledgeId toId,
            Instant occurredAt
    ) implements KnowledgeLinkEvent {

        public static Created now(KnowledgeLinkId linkId,
                                  KnowledgeId fromId,
                                  KnowledgeId toId) {
            return new Created(UUID.randomUUID(), linkId, fromId, toId, Instant.now());
        }
    }

    @EventType("KnowledgeLinkRemoved")
    record Removed(
            UUID eventId,
            KnowledgeLinkId linkId,
            KnowledgeId fromId,
            KnowledgeId toId,
            Instant occurredAt
    ) implements KnowledgeLinkEvent {

        public static Removed now(KnowledgeLinkId linkId,
                                  KnowledgeId fromId,
                                  KnowledgeId toId) {
            return new Removed(UUID.randomUUID(), linkId, fromId, toId, Instant.now());
        }
    }
}
