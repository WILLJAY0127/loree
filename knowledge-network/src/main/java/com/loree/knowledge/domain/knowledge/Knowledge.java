package com.loree.knowledge.domain.knowledge;

import com.loree.shared.domain.AggregateRoot;
import com.loree.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Knowledge 聚合根（Event-Sourced）。
 *
 * <h3>状态机</h3>
 * <pre>
 *   [初始] --deposit--> ACTIVE --archive--> ARCHIVED --restore--> ACTIVE
 *                        |                                         |
 *                        +--changeContent / changeTags / changePriority （仅 ACTIVE）
 * </pre>
 *
 * <h3>不变量</h3>
 * <ul>
 *   <li>只有 {@code ACTIVE} 态（{@link #archivedAt} 为 null）才允许编辑</li>
 *   <li>{@code ARCHIVED} 态只允许 {@code restore}</li>
 *   <li>{@code changePriority} 在新旧值相同时是 no-op，不产生事件（防止事件泛滥）</li>
 * </ul>
 *
 * <h3>场景</h3>
 * Deposited 事件覆盖三种入库场景：
 * <ol>
 *   <li>任务沉淀：taskId 非 null（由 DepositService 批量创建）</li>
 *   <li>独立创建：taskId 为 null（"想到什么都能沉"的入口）</li>
 *   <li>追加沉淀：taskId 非 null（任务已 DONE 后再沉）</li>
 * </ol>
 * 三者共用同一事件 schema，差异仅在 payload 字段取值。
 *
 * <p>与 {@link KnowledgeLink} 的关系：Knowledge 本身不持有关联列表 —— 关联是另一个聚合，
 * 独立事件流；本聚合只感知自己的生命周期。链接数 ({@code link_count}) 由读模型投影维护。
 */
public final class Knowledge extends AggregateRoot<KnowledgeId> {

    private UUID taskId;                // 可为 null（独立创建）
    private UUID projectId;
    private KnowledgeContent content;
    private TagSet tags;
    private Priority priority;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant archivedAt;         // null = ACTIVE

    private Knowledge(KnowledgeId id) {
        super(id);
    }

    // ---------------- 工厂 ----------------

    /**
     * 创建新的知识点（入库），emit 一条 {@link KnowledgeEvent.Deposited}。
     *
     * @param taskId    关联任务 ID；可为 null（独立创建场景）
     * @param projectId 所属项目 ID；必填
     */
    public static Knowledge deposit(KnowledgeId id,
                                    UUID taskId,
                                    UUID projectId,
                                    KnowledgeContent content,
                                    TagSet tags,
                                    Priority priority) {
        Objects.requireNonNull(id, "KnowledgeId 不可为 null");
        Objects.requireNonNull(projectId, "projectId 不可为 null");
        Objects.requireNonNull(content, "content 不可为 null");
        Objects.requireNonNull(tags, "tags 不可为 null");
        Objects.requireNonNull(priority, "priority 不可为 null");

        Knowledge knowledge = new Knowledge(id);
        knowledge.raiseEvent(KnowledgeEvent.Deposited.now(
                id, taskId, projectId, content, tags, priority));
        return knowledge;
    }

    /**
     * 从历史事件流重建聚合当前状态，不产生新事件。
     */
    public static Knowledge reconstitute(KnowledgeId id, List<? extends DomainEvent> history) {
        Knowledge knowledge = new Knowledge(id);
        knowledge.replayEvents(history);
        return knowledge;
    }

    // ---------------- 命令方法 ----------------

    /** 编辑内容摘要（仅 ACTIVE 可用）。内容未变化则 no-op。 */
    public void changeContent(KnowledgeContent newContent) {
        Objects.requireNonNull(newContent, "newContent 不可为 null");
        requireActive("changeContent");
        if (Objects.equals(this.content, newContent)) {
            return;
        }
        raiseEvent(KnowledgeEvent.ContentUpdated.now(id(), newContent));
    }

    /** 整体替换标签集合（仅 ACTIVE 可用）。标签集相等则 no-op。 */
    public void changeTags(TagSet newTags) {
        Objects.requireNonNull(newTags, "newTags 不可为 null");
        requireActive("changeTags");
        if (Objects.equals(this.tags, newTags)) {
            return;
        }
        raiseEvent(KnowledgeEvent.TagsUpdated.now(id(), newTags));
    }

    /**
     * 调整优先级（仅 ACTIVE 可用）。
     *
     * @param source MANUAL（精神手动）/ AUTO（M3 联动）；M3 订阅本事件时会过滤自己发的 AUTO 防循环
     */
    public void changePriority(Priority newPriority, PriorityChangeSource source) {
        Objects.requireNonNull(newPriority, "newPriority 不可为 null");
        Objects.requireNonNull(source, "source 不可为 null");
        requireActive("changePriority");
        if (this.priority == newPriority) {
            return;
        }
        raiseEvent(KnowledgeEvent.PriorityChanged.now(id(), this.priority, newPriority, source));
    }

    /** 归档知识点（仅 ACTIVE 可用）。 */
    public void archive() {
        requireActive("archive");
        raiseEvent(KnowledgeEvent.Archived.now(id()));
    }

    /** 恢复归档（仅 ARCHIVED 可用）。 */
    public void restore() {
        if (!isArchived()) {
            throw new KnowledgeStateException(id(), false, "restore");
        }
        raiseEvent(KnowledgeEvent.Restored.now(id()));
    }

    // ---------------- 查询 ----------------

    public UUID taskId() {
        return taskId;
    }

    public UUID projectId() {
        return projectId;
    }

    public KnowledgeContent content() {
        return content;
    }

    public TagSet tags() {
        return tags;
    }

    public Priority priority() {
        return priority;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant archivedAt() {
        return archivedAt;
    }

    public boolean isArchived() {
        return archivedAt != null;
    }

    // ---------------- 事件应用 ----------------

    @Override
    protected void applyEvent(DomainEvent event) {
        switch (event) {
            case KnowledgeEvent.Deposited e -> {
                this.taskId = e.taskId();
                this.projectId = e.projectId();
                this.content = e.content();
                this.tags = e.tags();
                this.priority = e.priority();
                this.createdAt = e.occurredAt();
                this.updatedAt = e.occurredAt();
                this.archivedAt = null;
            }
            case KnowledgeEvent.ContentUpdated e -> {
                this.content = e.newContent();
                this.updatedAt = e.occurredAt();
            }
            case KnowledgeEvent.TagsUpdated e -> {
                this.tags = e.newTags();
                this.updatedAt = e.occurredAt();
            }
            case KnowledgeEvent.PriorityChanged e -> {
                this.priority = e.newPriority();
                this.updatedAt = e.occurredAt();
            }
            case KnowledgeEvent.Archived e -> {
                this.archivedAt = e.occurredAt();
                this.updatedAt = e.occurredAt();
            }
            case KnowledgeEvent.Restored e -> {
                this.archivedAt = null;
                this.updatedAt = e.occurredAt();
            }
            default -> throw new IllegalStateException(
                    "Knowledge 聚合不认识的事件：" + event.getClass().getName());
        }
    }

    // ---------------- 私有工具 ----------------

    private void requireActive(String action) {
        if (isArchived()) {
            throw new KnowledgeStateException(id(), true, action);
        }
    }
}
