package com.loree.task.domain.task;

import com.loree.shared.domain.AggregateRoot;
import com.loree.shared.domain.DomainEvent;
import com.loree.task.domain.project.ProjectId;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 任务聚合根。
 *
 * <h3>职责</h3>
 * <ul>
 *   <li>维护任务生命周期与状态机（见 {@link TaskStatus}）</li>
 *   <li>保证聚合内部不变量（各值对象构造校验 + 状态转移合法性）</li>
 *   <li>对跨聚合约束（任务数 / 所属项目是否存在 / 知识点是否已沉淀等）不负责
 *       —— 那是 Application 层命令处理器与跨 BC 监听器的责任</li>
 * </ul>
 *
 * <h3>使用模式</h3>
 * <ol>
 *   <li>创建：{@link #create} → 产生 {@link TaskEvent.Created}</li>
 *   <li>从事件流重建：{@link #reconstitute}</li>
 *   <li>命令方法（{@link #start} / {@link #submit} / ...）→ 校验 + raiseEvent</li>
 *   <li>命令处理器读取 {@link #getUncommittedEvents()} 写入 EventStore，成功后调用
 *       {@link #markEventsAsCommitted()}</li>
 * </ol>
 *
 * <h3>幂等性</h3>
 * <ul>
 *   <li><b>状态转移命令</b>（{@code start / submit / approve / reject / restart / complete}）：
 *       是"状态转移"而非"值替换"，不存在天然幂等语义。源状态不匹配时一律抛
 *       {@link IllegalStateTransitionException}，前端应依据 409 刷新状态机。</li>
 *   <li><b>编辑类命令</b>（{@code changeTitle / changeDuration / changeCriteria /
 *       changeSubModule / changeDueAt}）：与 {@code Project} 一致，新值与当前值相等则
 *       不产生事件。在 {@link TaskStatus#DONE} 态调用编辑命令会抛
 *       {@link IllegalStateTransitionException}（终态不可修改）。</li>
 * </ul>
 */
public final class Task extends AggregateRoot<TaskId> {

    private ProjectId projectId;
    private TaskTitle title;
    private EstimatedDuration duration;
    private AcceptanceCriteria criteria;
    private String subModule;       // 可为 null
    private Instant dueAt;          // 可为 null
    private TaskStatus status;
    private RejectReason lastRejectReason;  // 最近一次驳回原因；restart 不清空，保留历史痕迹

    private Task(TaskId id) {
        super(id);
    }

    /**
     * 创建新任务，初始状态 {@link TaskStatus#TODO}。产生 {@link TaskEvent.Created}。
     *
     * <p>调用方负责保证 ID 唯一（通常 {@link TaskId#newId()}）、所属项目存在（由命令处理器校验）。
     *
     * @param subModule 可为 null；非 null 时长度需 &le; {@value #SUB_MODULE_MAX_LENGTH}
     * @param dueAt     可为 null；聚合不校验"必须在未来"，该约束由命令入口执行（便于测试历史数据回放）
     */
    public static Task create(TaskId id,
                              ProjectId projectId,
                              TaskTitle title,
                              EstimatedDuration duration,
                              AcceptanceCriteria criteria,
                              String subModule,
                              Instant dueAt) {
        Objects.requireNonNull(id, "id 不可为 null");
        Objects.requireNonNull(projectId, "projectId 不可为 null");
        Objects.requireNonNull(title, "title 不可为 null");
        Objects.requireNonNull(duration, "duration 不可为 null");
        Objects.requireNonNull(criteria, "criteria 不可为 null");

        String normalizedSubModule = normalizeSubModule(subModule);

        Task task = new Task(id);
        task.raiseEvent(TaskEvent.Created.now(
                id, projectId, title, duration, criteria, normalizedSubModule, dueAt));
        return task;
    }

    /**
     * 从历史事件流重建聚合当前状态，不产生新事件。
     */
    public static Task reconstitute(TaskId id, List<? extends DomainEvent> history) {
        Task task = new Task(id);
        task.replayEvents(history);
        return task;
    }

    /** TODO → IN_PROGRESS。 */
    public void start() {
        requireStatus(TaskStatus.TODO, "start");
        raiseEvent(TaskEvent.Started.now(id()));
    }

    /** IN_PROGRESS → PENDING_REVIEW。 */
    public void submit() {
        requireStatus(TaskStatus.IN_PROGRESS, "submit");
        raiseEvent(TaskEvent.SubmittedForReview.now(id()));
    }

    /** PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE。 */
    public void approve() {
        requireStatus(TaskStatus.PENDING_REVIEW, "approve");
        raiseEvent(TaskEvent.Approved.now(id()));
    }

    /** PENDING_REVIEW → REJECTED，必须附带驳回原因。 */
    public void reject(RejectReason reason) {
        Objects.requireNonNull(reason, "驳回必须提供原因");
        requireStatus(TaskStatus.PENDING_REVIEW, "reject");
        raiseEvent(TaskEvent.Rejected.now(id(), reason));
    }

    /** REJECTED → IN_PROGRESS，驳回原因保留不清空。 */
    public void restart() {
        requireStatus(TaskStatus.REJECTED, "restart");
        raiseEvent(TaskEvent.Restarted.now(id()));
    }

    /**
     * PASSED_PENDING_KNOWLEDGE → DONE。
     *
     * <p>按领域规则，本转换应由"知识点沉淀完成"事件触发（M3 Deposit BC → 跨 BC 监听器调用）。
     * 聚合层只暴露该命令，不感知调用者身份；由命令处理器 / 监听器负责鉴权与时序。
     */
    public void complete() {
        requireStatus(TaskStatus.PASSED_PENDING_KNOWLEDGE, "complete");
        raiseEvent(TaskEvent.Completed.now(id()));
    }

    // ---------- 编辑类命令（非 DONE 态均可） ----------

    /** 修改标题。与当前值相同则幂等；DONE 态抛 {@link IllegalStateTransitionException}。 */
    public void changeTitle(TaskTitle newTitle) {
        Objects.requireNonNull(newTitle, "newTitle 不可为 null");
        requireNotDone("changeTitle");
        if (newTitle.equals(this.title)) {
            return;
        }
        raiseEvent(TaskEvent.TitleChanged.now(id(), newTitle));
    }

    /** 修改预估时长。与当前值相同则幂等。 */
    public void changeDuration(EstimatedDuration newDuration) {
        Objects.requireNonNull(newDuration, "newDuration 不可为 null");
        requireNotDone("changeDuration");
        if (newDuration.equals(this.duration)) {
            return;
        }
        raiseEvent(TaskEvent.DurationChanged.now(id(), newDuration));
    }

    /** 修改验收标准。与当前值相同则幂等。 */
    public void changeCriteria(AcceptanceCriteria newCriteria) {
        Objects.requireNonNull(newCriteria, "newCriteria 不可为 null");
        requireNotDone("changeCriteria");
        if (newCriteria.equals(this.criteria)) {
            return;
        }
        raiseEvent(TaskEvent.CriteriaChanged.now(id(), newCriteria));
    }

    /**
     * 修改子模块标签。入参原始字符串会被规整（trim → 空白视同清空 → 校验长度）；
     * 规整后值与当前值相同则幂等。传 {@code null} 可清空。
     */
    public void changeSubModule(String rawNewSubModule) {
        requireNotDone("changeSubModule");
        String normalized = normalizeSubModule(rawNewSubModule);
        if (Objects.equals(normalized, this.subModule)) {
            return;
        }
        raiseEvent(TaskEvent.SubModuleChanged.now(id(), normalized));
    }

    /** 修改截止时间。传 {@code null} 可清空；与当前值相同则幂等。 */
    public void changeDueAt(Instant newDueAt) {
        requireNotDone("changeDueAt");
        if (Objects.equals(newDueAt, this.dueAt)) {
            return;
        }
        raiseEvent(TaskEvent.DueAtChanged.now(id(), newDueAt));
    }

    @Override
    protected void applyEvent(DomainEvent event) {
        if (!(event instanceof TaskEvent te)) {
            throw new IllegalStateException(
                    "Task 聚合不识别的事件类型: " + event.getClass().getName());
        }
        switch (te) {
            case TaskEvent.Created e -> {
                this.projectId = e.projectId();
                this.title = e.title();
                this.duration = e.duration();
                this.criteria = e.criteria();
                this.subModule = e.subModule();
                this.dueAt = e.dueAt();
                this.status = TaskStatus.TODO;
            }
            case TaskEvent.Started e -> this.status = TaskStatus.IN_PROGRESS;
            case TaskEvent.SubmittedForReview e -> this.status = TaskStatus.PENDING_REVIEW;
            case TaskEvent.Approved e -> this.status = TaskStatus.PASSED_PENDING_KNOWLEDGE;
            case TaskEvent.Rejected e -> {
                this.status = TaskStatus.REJECTED;
                this.lastRejectReason = e.reason();
            }
            case TaskEvent.Restarted e -> this.status = TaskStatus.IN_PROGRESS;
            case TaskEvent.Completed e -> this.status = TaskStatus.DONE;
            case TaskEvent.TitleChanged e -> this.title = e.newTitle();
            case TaskEvent.DurationChanged e -> this.duration = e.newDuration();
            case TaskEvent.CriteriaChanged e -> this.criteria = e.newCriteria();
            case TaskEvent.SubModuleChanged e -> this.subModule = e.newSubModule();
            case TaskEvent.DueAtChanged e -> this.dueAt = e.newDueAt();
        }
    }

    private void requireStatus(TaskStatus expected, String action) {
        if (this.status != expected) {
            throw new IllegalStateTransitionException(id(), this.status, action);
        }
    }

    private void requireNotDone(String action) {
        if (this.status == TaskStatus.DONE) {
            throw new IllegalStateTransitionException(id(), this.status, action);
        }
    }

    // ---------- 读访问器 ----------

    public ProjectId projectId() {
        return projectId;
    }

    public TaskTitle title() {
        return title;
    }

    public EstimatedDuration duration() {
        return duration;
    }

    public AcceptanceCriteria criteria() {
        return criteria;
    }

    public Optional<String> subModule() {
        return Optional.ofNullable(subModule);
    }

    public Optional<Instant> dueAt() {
        return Optional.ofNullable(dueAt);
    }

    public TaskStatus status() {
        return status;
    }

    public Optional<RejectReason> lastRejectReason() {
        return Optional.ofNullable(lastRejectReason);
    }

    // ---------- 辅助 ----------

    public static final int SUB_MODULE_MAX_LENGTH = 200;

    /** 把原始字符串规整为合法 subModule 或 null（空白视同 null）。 */
    private static String normalizeSubModule(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > SUB_MODULE_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "子模块长度不可超过 %d（当前 %d）"
                            .formatted(SUB_MODULE_MAX_LENGTH, trimmed.length()));
        }
        return trimmed;
    }
}
