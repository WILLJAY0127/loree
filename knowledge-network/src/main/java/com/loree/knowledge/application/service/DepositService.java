package com.loree.knowledge.application.service;

import com.loree.knowledge.application.port.ProjectExistenceChecker;
import com.loree.knowledge.domain.knowledge.Knowledge;
import com.loree.knowledge.domain.knowledge.KnowledgeContent;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.knowledge.domain.knowledge.TagSet;
import com.loree.knowledge.domain.knowledge.UnknownProjectException;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.shared.integration.DepositCompletedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 任务沉淀流程（Deposit）应用服务。
 *
 * <h3>三段式编排</h3>
 * <ol>
 *   <li>{@link #openDepositEntry(UUID)} —— 任务验收通过后由
 *       {@code TaskApprovedListener} 异步触发，幂等地向 {@code deposit_session}
 *       插入一行 {@code status=OPEN} 记录</li>
 *   <li>{@link #depositKnowledgeForTask} —— 精神在 OPEN 会话期间登记一条关联任务的知识点，
 *       走 Knowledge 聚合事件流 + 递增 {@code knowledge_count}</li>
 *   <li>{@link #completeDeposit(UUID)} —— 精神点击"确认沉淀结束"（0 条即确认无新知识），
 *       会话置为 COMPLETED 并发布 {@link DepositCompletedEvent}，由
 *       M1 {@code DepositCompletedListener} 把任务推到 DONE</li>
 * </ol>
 *
 * <h3>为什么是 Service 而非 CommandHandler</h3>
 * 本服务编排 <b>三类</b>不同语义的动作（会话生命周期 + 聚合写入 + 跨 BC 事件发布），
 * 若拆成 3 个 Handler 会割裂事务边界且 session 与聚合事件无法原子提交。
 * 把"单次会话"的三个动作统一封装成服务类，让 session counter 更新与聚合事件
 * 追加共享同一 {@link Transactional} 边界。
 *
 * <h3>幂等性</h3>
 * <ul>
 *   <li>{@code openDepositEntry}：{@code ON CONFLICT DO NOTHING} 保证 M1 事件重投不会创建重复 session</li>
 *   <li>{@code depositKnowledgeForTask}：若 session 非 OPEN 则拒绝，避免写出"无主"知识点</li>
 *   <li>{@code completeDeposit}：{@code UPDATE ... WHERE status='OPEN'} 返回 0 行则拒绝，
 *       防止对已 COMPLETED 的会话再次发 DepositCompletedEvent 给 M1 造成二次 Task.complete</li>
 * </ul>
 */
@Service
public class DepositService {

    private static final String AGGREGATE_TYPE = "Knowledge";
    private static final int INITIAL_VERSION = 0;

    private static final String SQL_OPEN_SESSION = """
            INSERT INTO deposit_session (task_id, status, knowledge_count, opened_at)
            VALUES (?, 'OPEN', 0, now())
            ON CONFLICT (task_id) DO NOTHING
            """;

    private static final String SQL_INCREMENT_COUNTER = """
            UPDATE deposit_session
               SET knowledge_count = knowledge_count + 1
             WHERE task_id = ? AND status = 'OPEN'
            """;

    private static final String SQL_COMPLETE_SESSION = """
            UPDATE deposit_session
               SET status = 'COMPLETED', completed_at = now()
             WHERE task_id = ? AND status = 'OPEN'
            """;

    private static final String SQL_READ_COUNT = """
            SELECT knowledge_count FROM deposit_session WHERE task_id = ?
            """;

    private final EventStore eventStore;
    private final JdbcTemplate jdbc;
    private final ApplicationEventPublisher eventPublisher;
    private final ProjectExistenceChecker projectChecker;

    public DepositService(EventStore eventStore,
                          JdbcTemplate jdbc,
                          ApplicationEventPublisher eventPublisher,
                          ProjectExistenceChecker projectChecker) {
        this.eventStore = eventStore;
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.projectChecker = projectChecker;
    }

    /**
     * 打开沉淀会话（幂等）。
     *
     * <p>由 {@code TaskApprovedListener} 在 M1 任务批准事件到达时调用。
     * 重复投递不产生额外行（ON CONFLICT DO NOTHING）。
     */
    @Transactional
    public void openDepositEntry(UUID taskId) {
        jdbc.update(SQL_OPEN_SESSION, taskId);
    }

    /**
     * 在 OPEN 会话中登记一条"关联任务的知识点"。
     *
     * <p>与 {@code CreateKnowledgeCommandHandler} 的差别：本方法<b>必带 taskId</b>，
     * 且会在同一事务里递增 {@code deposit_session.knowledge_count}，方便看板展示。
     *
     * @throws DepositSessionNotOpenException 当 session 不存在或已 COMPLETED
     * @throws UnknownProjectException 当 projectId 在 project_view 中找不到
     * @return 新创建知识点的 ID
     */
    @Transactional
    public KnowledgeId depositKnowledgeForTask(UUID taskId,
                                               UUID projectId,
                                               String content,
                                               List<String> tagNames,
                                               Priority priority) {
        if (!projectChecker.exists(projectId)) {
            throw new UnknownProjectException(projectId);
        }

        int updated = jdbc.update(SQL_INCREMENT_COUNTER, taskId);
        if (updated == 0) {
            throw new DepositSessionNotOpenException(taskId);
        }

        KnowledgeId id = KnowledgeId.newId();
        Knowledge knowledge = Knowledge.deposit(
                id,
                taskId,
                projectId,
                KnowledgeContent.of(content),
                TagSet.of(tagNames),
                priority
        );

        eventStore.appendEvents(
                AGGREGATE_TYPE,
                id.value(),
                INITIAL_VERSION,
                knowledge.getUncommittedEvents()
        );
        knowledge.markEventsAsCommitted();

        return id;
    }

    /**
     * 关闭会话并通知 M1 完成任务。
     *
     * <p>即便会话中 {@code knowledge_count = 0}（精神确认"本次无新知识"）也必须调用，
     * 否则任务会永远卡在 {@code PASSED_PENDING_KNOWLEDGE}。
     *
     * @throws DepositSessionNotOpenException 当 session 不存在或已 COMPLETED
     */
    @Transactional
    public void completeDeposit(UUID taskId) {
        int updated = jdbc.update(SQL_COMPLETE_SESSION, taskId);
        if (updated == 0) {
            throw new DepositSessionNotOpenException(taskId);
        }

        Integer count = jdbc.queryForObject(SQL_READ_COUNT, Integer.class, taskId);
        int knowledgeCount = count == null ? 0 : count;

        // 走 ApplicationEventPublisher，下游以 AFTER_COMMIT 监听；事务回滚时事件不会投递。
        eventPublisher.publishEvent(DepositCompletedEvent.now(taskId, knowledgeCount));
    }
}
