package com.loree.task.application.command;

import com.loree.shared.domain.DomainEvent;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.Project;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectNotFoundException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 四个项目修改命令处理器（Rename / ChangeGoal / ChangePeriod / Delete）的通用模板。
 *
 * <h3>统一流程</h3>
 * <ol>
 *   <li>{@code loadEvents} 读取聚合全部历史事件</li>
 *   <li>若无任何事件 → 抛 {@link ProjectNotFoundException}（项目从未存在）</li>
 *   <li>{@link Project#reconstitute} 重建聚合当前状态</li>
 *   <li>{@link #beforeExecute} 钩子给子类做跨聚合校验（如"删除前检查任务"）</li>
 *   <li>{@link #executeCommand} 调用聚合的命令方法；聚合幂等性由其自身保证</li>
 *   <li>若聚合产生了新事件，以 {@code expectedVersion = history.size()} 追加，
 *       触发乐观锁校验 + AFTER_COMMIT 投影；否则静默返回</li>
 * </ol>
 *
 * <h3>事务语义</h3>
 * {@code handle} 非 final，方便 Spring CGLIB 代理织入 {@link Transactional}；
 * 子类无需自行叠加 @Transactional，继承即可。
 *
 * @param <C> 具体命令类型
 */
public abstract class AbstractProjectCommandHandler<C extends ProjectCommand> {

    protected static final String AGGREGATE_TYPE = "Project";

    protected final EventStore eventStore;

    protected AbstractProjectCommandHandler(EventStore eventStore) {
        this.eventStore = eventStore;
    }

    @Transactional
    public void handle(C command) {
        UUID aggregateId = command.projectId();
        List<DomainEvent> history = eventStore.loadEvents(AGGREGATE_TYPE, aggregateId);
        if (history.isEmpty()) {
            throw new ProjectNotFoundException(aggregateId);
        }

        Project project = Project.reconstitute(ProjectId.of(aggregateId), history);
        beforeExecute(project, command);
        executeCommand(project, command);

        List<DomainEvent> newEvents = project.getUncommittedEvents();
        if (newEvents.isEmpty()) {
            return;
        }
        eventStore.appendEvents(AGGREGATE_TYPE, aggregateId, history.size(), newEvents);
        project.markEventsAsCommitted();
    }

    /**
     * 聚合重建后、命令执行前的钩子，子类可用来做跨聚合校验。
     * 默认不做任何事。
     */
    protected void beforeExecute(Project project, C command) {
        // no-op
    }

    /**
     * 子类实现的业务入口：调用聚合对应的命令方法。
     */
    protected abstract void executeCommand(Project project, C command);
}
