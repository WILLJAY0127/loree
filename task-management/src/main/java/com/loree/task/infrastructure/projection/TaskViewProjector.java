package com.loree.task.infrastructure.projection;

import com.loree.task.domain.task.TaskEvent;
import com.loree.task.domain.task.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Optional;
import java.util.UUID;

/**
 * {@code task_board_view} / {@code task_detail_view} 读模型投影器。
 *
 * <h3>触发时机</h3>
 * 订阅 {@link TaskEvent}，在 Write Side 事务 <b>AFTER_COMMIT</b> 后执行，
 * 与 {@link ProjectViewProjector} 同构。
 *
 * <h3>事件分支</h3>
 * <ul>
 *   <li>{@link TaskEvent.Created} —— 插入 board / detail 行，并把 {@code project_view.task_count +1}</li>
 *   <li>{@link TaskEvent.Started} / {@link TaskEvent.SubmittedForReview} /
 *       {@link TaskEvent.Approved} / {@link TaskEvent.Restarted} —— 只更新两张表的 status 列</li>
 *   <li>{@link TaskEvent.Rejected} —— 更新 status 同时写入 reject_reason</li>
 *   <li>{@link TaskEvent.Completed} —— 更新 status 到 DONE，并把 {@code project_view.done_count +1}
 *       （通过反查 board 的 project_id 定位到所属项目）</li>
 *   <li>{@link TaskEvent.TitleChanged} / {@link TaskEvent.DurationChanged} /
 *       {@link TaskEvent.CriteriaChanged} / {@link TaskEvent.SubModuleChanged} /
 *       {@link TaskEvent.DueAtChanged} —— 一字段一事件，同步刷 board + detail 的对应列 + updated_at</li>
 * </ul>
 *
 * <p>{@link TaskEvent.Restarted} 分支刻意 <b>不清空</b> {@code reject_reason}，与聚合一致：
 * 保留最近一次驳回原因作为历史痕迹。若将来产品想在重启时清空，仅需在此分支改为 SQL
 * {@code ... reject_reason = NULL ...}。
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
            case TaskEvent.Started e -> onStatusOnly(e.taskId().value(),
                    TaskStatus.IN_PROGRESS, e.occurredAt(), "TaskStarted");
            case TaskEvent.SubmittedForReview e -> onStatusOnly(e.taskId().value(),
                    TaskStatus.PENDING_REVIEW, e.occurredAt(), "TaskSubmittedForReview");
            case TaskEvent.Approved e -> onStatusOnly(e.taskId().value(),
                    TaskStatus.PASSED_PENDING_KNOWLEDGE, e.occurredAt(), "TaskApproved");
            case TaskEvent.Rejected e -> onRejected(e);
            case TaskEvent.Restarted e -> onStatusOnly(e.taskId().value(),
                    TaskStatus.IN_PROGRESS, e.occurredAt(), "TaskRestarted");
            case TaskEvent.Completed e -> onCompleted(e);
            case TaskEvent.TitleChanged e -> warnIfMissed(
                    taskRepo.updateTitle(e.taskId().value(), e.newTitle().value(), e.occurredAt()),
                    "TaskTitleChanged", e.taskId().value());
            case TaskEvent.DurationChanged e -> warnIfMissed(
                    taskRepo.updateDuration(e.taskId().value(), e.newDuration().minutes(), e.occurredAt()),
                    "TaskDurationChanged", e.taskId().value());
            case TaskEvent.CriteriaChanged e -> warnIfMissed(
                    taskRepo.updateCriteria(e.taskId().value(), e.newCriteria().value(), e.occurredAt()),
                    "TaskCriteriaChanged", e.taskId().value());
            case TaskEvent.SubModuleChanged e -> warnIfMissed(
                    taskRepo.updateSubModule(e.taskId().value(), e.newSubModule(), e.occurredAt()),
                    "TaskSubModuleChanged", e.taskId().value());
            case TaskEvent.DueAtChanged e -> warnIfMissed(
                    taskRepo.updateDueAt(e.taskId().value(), e.newDueAt(), e.occurredAt()),
                    "TaskDueAtChanged", e.taskId().value());
        }
    }

    private void warnIfMissed(int affectedRows, String eventLabel, UUID taskId) {
        if (affectedRows == 0) {
            log.warn("{} 投影跳过：task_id={} 在读模型不存在", eventLabel, taskId);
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

    private void onStatusOnly(UUID taskId,
                              TaskStatus target,
                              java.time.Instant occurredAt,
                              String eventLabel) {
        int rows = taskRepo.updateStatus(taskId, target.name(), occurredAt);
        if (rows == 0) {
            log.warn("{} 投影跳过：task_id={} 在读模型不存在", eventLabel, taskId);
        }
    }

    private void onRejected(TaskEvent.Rejected e) {
        int rows = taskRepo.updateStatusAndRejectReason(
                e.taskId().value(),
                TaskStatus.REJECTED.name(),
                e.reason().value(),
                e.occurredAt());
        if (rows == 0) {
            log.warn("TaskRejected 投影跳过：task_id={} 在读模型不存在", e.taskId());
        }
    }

    private void onCompleted(TaskEvent.Completed e) {
        int rows = taskRepo.updateStatus(
                e.taskId().value(), TaskStatus.DONE.name(), e.occurredAt());
        if (rows == 0) {
            log.warn("TaskCompleted 投影跳过：task_id={} 在读模型不存在", e.taskId());
            return;
        }
        // 为了把 done_count 计入所属项目，反查 task_board_view 的 project_id。
        Optional<UUID> projectId = taskRepo.findProjectIdByTaskId(e.taskId().value());
        if (projectId.isEmpty()) {
            log.warn("TaskCompleted 无法定位 project_id：task_id={}，done_count 未更新", e.taskId());
            return;
        }
        int countRows = projectRepo.incrementDoneCount(projectId.get(), e.occurredAt());
        if (countRows == 0) {
            log.warn("TaskCompleted 更新 project_view.done_count 失败：project_id={} 不存在",
                    projectId.get());
        }
    }
}
