package com.loree.task.infrastructure.projection;

import com.loree.task.domain.project.ProjectEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * {@code project_view} 读模型投影器。
 *
 * <h3>触发时机</h3>
 * 订阅 {@link ProjectEvent}，在 Write Side 事务 <b>AFTER_COMMIT</b> 后执行。这保证：
 * <ul>
 *   <li>事件已经写入 {@code event_store} 并持久化，读模型永远与写模型一致（最终一致）</li>
 *   <li>Write Side 回滚时投影不会脏写</li>
 * </ul>
 *
 * <h3>陈旧事件防御</h3>
 * 对所有 UPDATE / DELETE 事件：若受影响行数为 0，仅记录 WARN 日志而不抛异常。
 * 场景：{@code Created} 事件丢失但 {@code Renamed} 送达，投影器不阻塞后续流程，
 * 由补偿机制（后期实现）负责补投。
 *
 * <h3>为什么不加 {@code @Transactional}</h3>
 * AFTER_COMMIT 阶段外层事务已结束，每个事件仅触发一次单语句 UPDATE，借 JDBC
 * 自动提交即可；避免 REQUIRES_NEW 引入额外连接开销。
 */
@Component
class ProjectViewProjector {

    private static final Logger log = LoggerFactory.getLogger(ProjectViewProjector.class);

    private final ProjectViewRepository repository;

    ProjectViewProjector(ProjectViewRepository repository) {
        this.repository = repository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(ProjectEvent event) {
        switch (event) {
            case ProjectEvent.Created e -> onCreated(e);
            case ProjectEvent.Renamed e -> onRenamed(e);
            case ProjectEvent.GoalChanged e -> onGoalChanged(e);
            case ProjectEvent.PeriodChanged e -> onPeriodChanged(e);
            case ProjectEvent.Deleted e -> onDeleted(e);
        }
    }

    private void onCreated(ProjectEvent.Created e) {
        int rows = repository.insert(
                e.projectId().value(),
                e.name().value(),
                e.goal() == null ? null : e.goal().value(),
                e.period() == null ? null : e.period().value(),
                e.occurredAt()
        );
        if (rows == 0) {
            log.warn("ProjectCreated 投影跳过：project_id={} 已存在（事件可能被重放）",
                    e.projectId());
        }
    }

    private void onRenamed(ProjectEvent.Renamed e) {
        int rows = repository.updateName(
                e.projectId().value(), e.newName().value(), e.occurredAt());
        if (rows == 0) {
            log.warn("ProjectRenamed 投影跳过：project_id={} 在 project_view 不存在",
                    e.projectId());
        }
    }

    private void onGoalChanged(ProjectEvent.GoalChanged e) {
        int rows = repository.updateGoal(
                e.projectId().value(),
                e.newGoal() == null ? null : e.newGoal().value(),
                e.occurredAt());
        if (rows == 0) {
            log.warn("ProjectGoalChanged 投影跳过：project_id={} 在 project_view 不存在",
                    e.projectId());
        }
    }

    private void onPeriodChanged(ProjectEvent.PeriodChanged e) {
        int rows = repository.updatePeriod(
                e.projectId().value(),
                e.newPeriod() == null ? null : e.newPeriod().value(),
                e.occurredAt());
        if (rows == 0) {
            log.warn("ProjectPeriodChanged 投影跳过：project_id={} 在 project_view 不存在",
                    e.projectId());
        }
    }

    private void onDeleted(ProjectEvent.Deleted e) {
        int rows = repository.delete(e.projectId().value());
        if (rows == 0) {
            log.warn("ProjectDeleted 投影跳过：project_id={} 在 project_view 不存在（重复删除？）",
                    e.projectId());
        }
    }
}
