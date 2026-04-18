package com.loree.knowledge.domain.link;

import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.shared.domain.AggregateRoot;
import com.loree.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * KnowledgeLink 聚合根 —— 两个知识点之间的无向关联（Event-Sourced）。
 *
 * <h3>为什么独立聚合</h3>
 * 关联跨越两个 {@code Knowledge} 实例，不属于任意一个 Knowledge 的
 * 内部一致性边界；同时"创建 / 删除关联"本身是精神显式动作，
 * 需要独立事件流供审计、监听（analytics、KnowledgeInspection）消费。
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>{@code fromId != toId}（禁止自环）</li>
 *   <li>无向存储：构造时按 UUID 自然序规范化为 {@code fromId < toId}；
 *       应用层传入任意顺序都会被纠正，保证 (A,B) 和 (B,A) 不产生两条 Link</li>
 *   <li>REMOVED 是终态：软删除后不再变更；重新建立需要创建<b>新的</b> LinkId</li>
 * </ul>
 *
 * <h3>状态机</h3>
 * <pre>
 *   [初始] --create--> ACTIVE --remove--> REMOVED（终态）
 * </pre>
 *
 * <h3>与 Knowledge 聚合的耦合</h3>
 * 本聚合只记"两点是否连通"。对方内容 / 标签的冗余副本存放于 knowledge_link_view
 * 投影表，由投影器从 knowledge_list_view 读取填入，避免事件快照过时问题。
 */
public final class KnowledgeLink extends AggregateRoot<KnowledgeLinkId> {

    private KnowledgeId fromId;         // 规范化后 fromId < toId
    private KnowledgeId toId;
    private Instant createdAt;
    private Instant removedAt;          // null = ACTIVE

    private KnowledgeLink(KnowledgeLinkId id) {
        super(id);
    }

    // ---------------- 工厂 ----------------

    /**
     * 创建一条知识关联，emit 一条 {@link KnowledgeLinkEvent.Created}。
     *
     * <p>若传入的 {@code a} / {@code b} 顺序不满足 {@code a < b}，工厂内部
     * 会自动交换 —— 调用方无需预先规范化。
     *
     * @throws IllegalArgumentException 当 {@code a == b} 时（禁止自环）
     */
    public static KnowledgeLink create(KnowledgeLinkId id, KnowledgeId a, KnowledgeId b) {
        Objects.requireNonNull(id, "KnowledgeLinkId 不可为 null");
        Objects.requireNonNull(a, "a 不可为 null");
        Objects.requireNonNull(b, "b 不可为 null");
        if (a.equals(b)) {
            throw new IllegalArgumentException(
                    "KnowledgeLink 禁止自环（a == b）：%s".formatted(a));
        }

        // 规范化：按 UUID 自然序排序，使 fromId < toId
        KnowledgeId from = a;
        KnowledgeId to = b;
        if (a.value().compareTo(b.value()) > 0) {
            from = b;
            to = a;
        }

        KnowledgeLink link = new KnowledgeLink(id);
        link.raiseEvent(KnowledgeLinkEvent.Created.now(id, from, to));
        return link;
    }

    /**
     * 从历史事件流重建聚合当前状态，不产生新事件。
     */
    public static KnowledgeLink reconstitute(KnowledgeLinkId id,
                                             List<? extends DomainEvent> history) {
        KnowledgeLink link = new KnowledgeLink(id);
        link.replayEvents(history);
        return link;
    }

    // ---------------- 命令方法 ----------------

    /**
     * 删除关联（软删除）。REMOVED 为终态；再次调用抛
     * {@link KnowledgeLinkAlreadyRemovedException}。
     */
    public void remove() {
        if (isRemoved()) {
            throw new KnowledgeLinkAlreadyRemovedException(id());
        }
        raiseEvent(KnowledgeLinkEvent.Removed.now(id(), fromId, toId));
    }

    // ---------------- 查询 ----------------

    public KnowledgeId fromId() {
        return fromId;
    }

    public KnowledgeId toId() {
        return toId;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant removedAt() {
        return removedAt;
    }

    public boolean isRemoved() {
        return removedAt != null;
    }

    /**
     * 判断本条 Link 是否连接了某个 KnowledgeId（两端匹配任一即可）。
     */
    public boolean involves(KnowledgeId knowledgeId) {
        return fromId.equals(knowledgeId) || toId.equals(knowledgeId);
    }

    // ---------------- 事件应用 ----------------

    @Override
    protected void applyEvent(DomainEvent event) {
        switch (event) {
            case KnowledgeLinkEvent.Created e -> {
                this.fromId = e.fromId();
                this.toId = e.toId();
                this.createdAt = e.occurredAt();
                this.removedAt = null;
            }
            case KnowledgeLinkEvent.Removed e -> this.removedAt = e.occurredAt();
            default -> throw new IllegalStateException(
                    "KnowledgeLink 聚合不认识的事件：" + event.getClass().getName());
        }
    }
}
