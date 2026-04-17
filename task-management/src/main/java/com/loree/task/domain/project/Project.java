package com.loree.task.domain.project;

import com.loree.shared.domain.AggregateRoot;
import com.loree.shared.domain.DomainEvent;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 项目聚合根。
 *
 * <h3>职责</h3>
 * <ul>
 *   <li>维护项目生命周期：创建、改名、改目标、改周期、删除</li>
 *   <li>保证聚合内部不变量（见 {@link ProjectName} / {@link ProjectGoal} / {@link ProjectPeriod} 构造校验）</li>
 *   <li>对跨聚合约束（如"总数 ≤ 5"、"删除需无关联任务"）不负责 —— 那是 Application 层命令处理器的责任</li>
 * </ul>
 *
 * <h3>使用模式</h3>
 * <ol>
 *   <li>创建：{@link #create} → 产生 {@link ProjectEvent.Created}</li>
 *   <li>从事件流重建：{@link #reconstitute}</li>
 *   <li>命令方法（{@link #rename} 等）→ 校验 + raiseEvent → 返回聚合</li>
 *   <li>命令处理器读取 {@link #getUncommittedEvents()} 写入 EventStore，成功后调用
 *       {@link #markEventsAsCommitted()}</li>
 * </ol>
 *
 * <h3>幂等性</h3>
 * 命令方法在"新值与当前值相等"时直接返回、不产生事件（见 {@link #rename}、{@link #changeGoal}、
 * {@link #changePeriod}），避免在事件流中沉淀无语义的变更。
 */
public final class Project extends AggregateRoot<ProjectId> {

    private ProjectName name;
    private ProjectGoal goal;       // 可为 null
    private ProjectPeriod period;   // 可为 null
    private boolean deleted;

    private Project(ProjectId id) {
        super(id);
    }

    /**
     * 创建新项目，产生 {@link ProjectEvent.Created}。
     * <p>调用方负责保证 ID 唯一（通常 {@link ProjectId#newId()}）。
     */
    public static Project create(ProjectId id,
                                 ProjectName name,
                                 ProjectGoal goal,
                                 ProjectPeriod period) {
        Objects.requireNonNull(name, "name 不可为 null");
        Project project = new Project(id);
        project.raiseEvent(ProjectEvent.Created.now(id, name, goal, period));
        return project;
    }

    /**
     * 从历史事件流重建聚合当前状态，不产生新事件。
     */
    public static Project reconstitute(ProjectId id, List<? extends DomainEvent> history) {
        Project project = new Project(id);
        project.replayEvents(history);
        return project;
    }

    public void rename(ProjectName newName) {
        requireAlive();
        Objects.requireNonNull(newName, "newName 不可为 null");
        if (newName.equals(this.name)) {
            return;
        }
        raiseEvent(ProjectEvent.Renamed.now(id(), newName));
    }

    public void changeGoal(ProjectGoal newGoal) {
        requireAlive();
        if (Objects.equals(this.goal, newGoal)) {
            return;
        }
        raiseEvent(ProjectEvent.GoalChanged.now(id(), newGoal));
    }

    public void changePeriod(ProjectPeriod newPeriod) {
        requireAlive();
        if (Objects.equals(this.period, newPeriod)) {
            return;
        }
        raiseEvent(ProjectEvent.PeriodChanged.now(id(), newPeriod));
    }

    public void delete() {
        if (deleted) {
            return;
        }
        raiseEvent(ProjectEvent.Deleted.now(id()));
    }

    @Override
    protected void applyEvent(DomainEvent event) {
        if (!(event instanceof ProjectEvent pe)) {
            throw new IllegalStateException(
                    "Project 聚合不识别的事件类型: " + event.getClass().getName());
        }
        switch (pe) {
            case ProjectEvent.Created e -> {
                this.name = e.name();
                this.goal = e.goal();
                this.period = e.period();
                this.deleted = false;
            }
            case ProjectEvent.Renamed e -> this.name = e.newName();
            case ProjectEvent.GoalChanged e -> this.goal = e.newGoal();
            case ProjectEvent.PeriodChanged e -> this.period = e.newPeriod();
            case ProjectEvent.Deleted e -> this.deleted = true;
        }
    }

    private void requireAlive() {
        if (deleted) {
            throw new ProjectDeletedException(id());
        }
    }

    public ProjectName name() {
        return name;
    }

    public Optional<ProjectGoal> goal() {
        return Optional.ofNullable(goal);
    }

    public Optional<ProjectPeriod> period() {
        return Optional.ofNullable(period);
    }

    public boolean isDeleted() {
        return deleted;
    }
}
