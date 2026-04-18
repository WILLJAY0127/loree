package com.loree.task.infrastructure.projection;

import com.loree.task.domain.task.TaskEvent;
import com.loree.task.domain.task.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Optional;

/**
 * {@code task_board_view} / {@code task_detail_view} 读模型投影器。
 *
 * <h3>触发时机</h3>
 * 订阅 {@link TaskEvent}，在 Write Side 事务 <b>AFTER_COMMIT</b> 后执行，
 * 与 {@link ProjectViewProjector} 同构。
 *
 * <h3>本 commit 范围</h3>
 * 仅实现 {@link TaskEvent.Created} 分支；其他状态转移事件的投影将在后续 commit 中补齐
 * （各留空 {@code case} 而非 {@code default}，保持 sealed 穷尽检查——加入新事件类型时
 * 编译器会强制提示需要补投影逻辑）。
 *
 * <h3>Created 分支的三件事</h3>
 * <ol>
 *   <li>查 {@code project_view} 拿 {@code project_name}（两张读模型都冗余存该列以避免 JOIN）</li>
 *   <li>向 {@code task_board_view} + {@code task_detail_view} 各插入一行</li>
 *   <li>把所属项目的 {@code project_view.task_count} 自增 1 并刷新 {@code updated_at}</li>
 * </ol>
 *
 * <h3>陈旧 / 错序事件防御</h3>
 * 若对应 {@code project_view} 行不存在（理论上命令处理器会提前拦截），投影记 WARN 后跳过，
 * 不抛异常阻塞后续事件；后续补偿机制落地后再负责补投。
 */
@Component
class TaskViewProjector {

    private static final Logger log = LoggerFactory.getLogger(TaskViewProjector.class);

    private final TaskViewRepository taskRepo;
    private final ProjectViewRepository projectRepo;

    TaskViewProjector(TaskViewRepository taskRepo, ProjectViewRepository projectRepo) {
        this.taskRepo = taskRepo;
        this.projectRepo = projectRepo;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TaskEvent event) {
        switch (event) {
            case TaskEvent.Created e -> onCreated(e);
            // 以下分支将在 M2.2 后续 commit 里实现；保持全枚举以利用 sealed 穷尽检查
            case TaskEvent.Started ignored -> {}
            case TaskEvent.SubmittedForReview ignored -> {}
            case TaskEvent.Approved ignored -> {}
            case TaskEvent.Rejected ignored -> {}
            case TaskEvent.Restarted ignored -> {}
            case TaskEvent.Completed ignored -> {}
        }
    }

    private void onCreated(TaskEvent.Created e) {
        Optional<String> projectName = projectRepo.findProjectName(e.projectId().value());
        if (projectName.isEmpty()) {
            log.warn("TaskCreated 投影跳过：所属 project_id={} 在 project_view 不存在，task_id={}",
                    e.projectId(), e.taskId());
            return;
        }

        String status = TaskStatus.TODO.name();
        int boardRows = taskRepo.insertBoard(
                e.taskId().value(), e.projectId().value(), projectName.get(),
                e.title().value(), status, e.duration().minutes(), e.criteria().value(),
                e.subModule(), e.dueAt(), e.occurredAt());
        if (boardRows == 0) {
            log.warn("TaskCreated 投影到 task_board_view 被忽略：task_id={} 已存在（事件可能被重放）",
                    e.taskId());
        }

        int detailRows = taskRepo.insertDetail(
                e.taskId().value(), e.projectId().value(), projectName.get(),
                e.title().value(), status, e.duration().minutes(), e.criteria().value(),
                e.subModule(), e.dueAt(), e.occurredAt());
        if (detailRows == 0) {
            log.warn("TaskCreated 投影到 task_detail_view 被忽略：task_id={} 已存在（事件可能被重放）",
                    e.taskId());
        }

        int countRows = projectRepo.incrementTaskCount(e.projectId().value(), e.occurredAt());
        if (countRows == 0) {
            log.warn("TaskCreated 更新 project_view.task_count 失败：project_id={} 不存在",
                    e.projectId());
        }
    }
}
