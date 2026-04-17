package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.Project;
import com.loree.task.domain.project.ProjectGoal;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectLimitExceededException;
import com.loree.task.domain.project.ProjectName;
import com.loree.task.domain.project.ProjectPeriod;
import com.loree.task.infrastructure.projection.ProjectViewRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link CreateProjectCommand} 命令处理器。
 *
 * <h3>流程</h3>
 * <ol>
 *   <li>查询 {@code project_view} 当前活跃项目数，若 ≥ {@code loree.task.project.max-count}
 *       抛 {@link ProjectLimitExceededException}</li>
 *   <li>调用 {@link Project#create} 产生 {@code ProjectCreated} 事件</li>
 *   <li>通过 {@link EventStore#appendEvents} 持久化（expectedVersion=0）</li>
 *   <li>事务提交后 {@code ProjectViewProjector} 自动把新项目写入读模型</li>
 * </ol>
 *
 * <h3>为什么不实现 {@code CommandHandler<C>} 接口</h3>
 * 共享内核当前 {@code CommandHandler} 接口返回 void，而本 Handler 需返回新建项目的
 * ID 给调用方（HTTP 201 Location）。待共享内核扩展 {@code CommandHandler<C, R>}
 * 后再对齐；此时先保持类型安全的具体签名。
 *
 * <h3>并发限制</h3>
 * 限额校验读 {@code project_view}（最终一致），两个并发请求在同一毫秒内看到相同
 * 计数 → 可能双双通过校验并创建项目。对单用户系统影响可忽略。后续若需硬约束，
 * 可在 {@code project_view} 上加表级咨询锁或使用唯一部分索引。
 */
@Component
public class CreateProjectCommandHandler {

    private static final String AGGREGATE_TYPE = "Project";
    private static final int INITIAL_VERSION = 0;

    private final EventStore eventStore;
    private final ProjectViewRepository projectView;
    private final int maxProjects;

    public CreateProjectCommandHandler(EventStore eventStore,
                                       ProjectViewRepository projectView,
                                       @Value("${loree.task.project.max-count:5}") int maxProjects) {
        this.eventStore = eventStore;
        this.projectView = projectView;
        this.maxProjects = maxProjects;
    }

    @Transactional
    public ProjectId handle(CreateProjectCommand command) {
        int currentCount = projectView.countAll();
        if (currentCount >= maxProjects) {
            throw new ProjectLimitExceededException(maxProjects, currentCount);
        }

        ProjectId id = ProjectId.newId();
        Project project = Project.create(
                id,
                ProjectName.of(command.name()),
                ProjectGoal.ofNullable(command.goal()),
                ProjectPeriod.ofNullable(command.period())
        );

        eventStore.appendEvents(
                AGGREGATE_TYPE,
                id.value(),
                INITIAL_VERSION,
                project.getUncommittedEvents()
        );
        project.markEventsAsCommitted();

        return id;
    }
}
