package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectNotFoundException;
import com.loree.task.domain.task.AcceptanceCriteria;
import com.loree.task.domain.task.DueAtInPastException;
import com.loree.task.domain.task.EstimatedDuration;
import com.loree.task.domain.task.Task;
import com.loree.task.domain.task.TaskId;
import com.loree.task.domain.task.TaskTitle;
import com.loree.task.infrastructure.projection.ProjectViewRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * {@link CreateTaskCommand} 命令处理器。
 *
 * <h3>流程</h3>
 * <ol>
 *   <li>查询 {@code project_view} 校验项目存在（已删除的项目其行已被物理移除），
 *       查不到则抛 {@link ProjectNotFoundException}</li>
 *   <li>若 {@code dueAt != null} 校验其晚于"现在"，否则抛 {@link DueAtInPastException}</li>
 *   <li>调用 {@link Task#create} 产生 {@code TaskCreated} 事件；聚合内部负责
 *       {@code subModule} 的规整（trim / 空白归 null / 长度 ≤ 200）</li>
 *   <li>通过 {@link EventStore#appendEvents} 持久化（expectedVersion=0）</li>
 *   <li>事务提交后 {@code TaskViewProjector} 自动把新任务写入 {@code task_board_view} /
 *       {@code task_detail_view} 并递增 {@code project_view.task_count}</li>
 * </ol>
 *
 * <h3>为什么不实现 {@code CommandHandler<C>} 接口</h3>
 * 理由同 {@code CreateProjectCommandHandler}：共享内核 {@code CommandHandler} 返回
 * void，而本 Handler 需返回新建任务 ID 给调用方（HTTP 201 Location）。
 *
 * <h3>时钟依赖</h3>
 * 当前直接使用 {@link Instant#now()}，测试中通过传入相对偏移（{@code now().plus(1h)} /
 * {@code now().minus(1h)}）覆盖"未来 / 过去"两个分支；后续如需固定时钟可重构为注入
 * {@link java.time.Clock}。
 */
@Component
public class CreateTaskCommandHandler {

    private static final String AGGREGATE_TYPE = "Task";
    private static final int INITIAL_VERSION = 0;

    private final EventStore eventStore;
    private final ProjectViewRepository projectView;

    public CreateTaskCommandHandler(EventStore eventStore,
                                    ProjectViewRepository projectView) {
        this.eventStore = eventStore;
        this.projectView = projectView;
    }

    @Transactional
    public TaskId handle(CreateTaskCommand command) {
        projectView.findProjectName(command.projectId())
                .orElseThrow(() -> new ProjectNotFoundException(command.projectId()));

        if (command.dueAt() != null && !command.dueAt().isAfter(Instant.now())) {
            throw new DueAtInPastException(command.dueAt());
        }

        TaskId taskId = TaskId.newId();
        Task task = Task.create(
                taskId,
                ProjectId.of(command.projectId()),
                TaskTitle.of(command.title()),
                EstimatedDuration.of(command.estimatedMinutes()),
                AcceptanceCriteria.of(command.acceptanceCriteria()),
                command.subModule(),
                command.dueAt()
        );

        eventStore.appendEvents(
                AGGREGATE_TYPE,
                taskId.value(),
                INITIAL_VERSION,
                task.getUncommittedEvents()
        );
        task.markEventsAsCommitted();

        return taskId;
    }
}
