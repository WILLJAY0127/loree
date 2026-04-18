package com.loree.knowledge.application.listener;

import com.loree.knowledge.application.service.DepositService;
import com.loree.task.domain.task.TaskEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * M2 KnowledgeNetwork 侧的跨 BC 事件监听器（ACL / Conformist）。
 *
 * <h3>职责</h3>
 * 监听 M1 发布的 {@link TaskEvent.Approved}，在其原始事务 {@code AFTER_COMMIT}
 * 之后调用 {@link DepositService#openDepositEntry(java.util.UUID)}，
 * 为该任务创建一条 {@code deposit_session}（OPEN 状态），
 * 从而打开"精神可沉淀知识"的窗口期。
 *
 * <h3>事务语义</h3>
 * <ul>
 *   <li>{@code AFTER_COMMIT}：M1 任务 approved 的事件流与 session 开启是<b>弱一致</b>
 *       ——"任务已批准但 session 未建"在理论上存在极短窗口；一旦 M1 事务回滚，
 *       本监听器不会执行，避免出现"有 session 却无对应批准事件"的脏记录</li>
 *   <li>{@code REQUIRES_NEW}：本监听器自启新事务，与 M1 的已提交事务解耦，
 *       确保 session 的 INSERT 能独立提交 / 回滚</li>
 *   <li>幂等：即便 Spring 重投（或手动重放历史事件），
 *       {@code ON CONFLICT DO NOTHING} 保证不会产生重复行</li>
 * </ul>
 *
 * <h3>为什么不用 {@code @ApplicationModuleListener}</h3>
 * 与现有 Projector 风格保持一致：同步 + 同进程。一期本项目为单机部署，
 * 不需要 Spring Modulith event_publication 表提供的跨重启重试能力。
 * 未来如迁移异步或分布式部署，可无缝升级。
 */
@Component
public class TaskApprovedListener {

    private final DepositService depositService;

    public TaskApprovedListener(DepositService depositService) {
        this.depositService = depositService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(TaskEvent.Approved event) {
        depositService.openDepositEntry(event.taskId().value());
    }
}
