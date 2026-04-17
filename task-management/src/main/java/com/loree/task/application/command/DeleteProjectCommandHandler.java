package com.loree.task.application.command;

import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.application.port.TaskExistenceChecker;
import com.loree.task.domain.project.Project;
import com.loree.task.domain.project.ProjectHasTasksException;
import org.springframework.stereotype.Component;

/**
 * {@link DeleteProjectCommand} 处理器。
 *
 * <h3>跨聚合校验</h3>
 * 聚合本身不感知 Task，因此"项目下不得有任务才能删除"这个约束在
 * {@link #beforeExecute} 钩子里用 {@link TaskExistenceChecker} 端口完成。
 *
 * <h3>幂等性</h3>
 * 对已被标记为 deleted 的项目再次执行删除：
 * <ul>
 *   <li>{@code beforeExecute} 提前 return，不查 Task（否则已删项目任务本应也不会再查到，
 *       多一次数据库访问没必要）</li>
 *   <li>{@code project.delete()} 聚合自身幂等，不产生新事件</li>
 * </ul>
 */
@Component
public class DeleteProjectCommandHandler
        extends AbstractProjectCommandHandler<DeleteProjectCommand> {

    private final TaskExistenceChecker taskExistenceChecker;

    public DeleteProjectCommandHandler(EventStore eventStore,
                                       TaskExistenceChecker taskExistenceChecker) {
        super(eventStore);
        this.taskExistenceChecker = taskExistenceChecker;
    }

    @Override
    protected void beforeExecute(Project project, DeleteProjectCommand command) {
        if (project.isDeleted()) {
            return;
        }
        if (taskExistenceChecker.hasTasksForProject(command.projectId())) {
            throw new ProjectHasTasksException(command.projectId());
        }
    }

    @Override
    protected void executeCommand(Project project, DeleteProjectCommand command) {
        project.delete();
    }
}
