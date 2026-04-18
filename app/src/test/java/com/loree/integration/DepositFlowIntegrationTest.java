package com.loree.integration;

import com.loree.LoreeApplication;
import com.loree.knowledge.application.service.DepositService;
import com.loree.knowledge.application.service.DepositSessionNotOpenException;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.task.application.command.ApproveTaskCommand;
import com.loree.task.application.command.ApproveTaskCommandHandler;
import com.loree.task.application.command.CreateProjectCommand;
import com.loree.task.application.command.CreateProjectCommandHandler;
import com.loree.task.application.command.CreateTaskCommand;
import com.loree.task.application.command.CreateTaskCommandHandler;
import com.loree.task.application.command.StartTaskCommand;
import com.loree.task.application.command.StartTaskCommandHandler;
import com.loree.task.application.command.SubmitTaskCommand;
import com.loree.task.application.command.SubmitTaskCommandHandler;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.task.TaskId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Phase 3 / Block B3 —— 跨 BC 沉淀流水线端到端集成测试。
 *
 * <h3>验证的四段流水线</h3>
 * <pre>
 *   1. M1 ApproveTaskCommand
 *         → TaskEvent.Approved (AFTER_COMMIT)
 *         → M2 TaskApprovedListener
 *         → deposit_session OPEN
 *
 *   2. M2 DepositService.depositKnowledgeForTask
 *         → Knowledge.deposit 聚合事件
 *         → deposit_session.knowledge_count += 1
 *
 *   3. M2 DepositService.completeDeposit
 *         → deposit_session COMPLETED
 *         → DepositCompletedEvent (AFTER_COMMIT)
 *
 *   4. M1 DepositCompletedListener
 *         → Task.complete
 *         → TaskEvent.Completed
 *         → TaskViewProjector 把 task_board_view.status 写成 DONE
 * </pre>
 *
 * <h3>所有监听器都是 AFTER_COMMIT + REQUIRES_NEW</h3>
 * 同进程同线程同步执行。测试最外层调用返回时，全部级联事务均已提交。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class DepositFlowIntegrationTest {

    @Autowired
    private CreateProjectCommandHandler projectHandler;

    @Autowired
    private CreateTaskCommandHandler createTaskHandler;

    @Autowired
    private StartTaskCommandHandler startHandler;

    @Autowired
    private SubmitTaskCommandHandler submitHandler;

    @Autowired
    private ApproveTaskCommandHandler approveHandler;

    @Autowired
    private DepositService depositService;

    @Autowired
    private JdbcTemplate jdbc;

    private ProjectId seededProjectId;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE task_board_view");
        jdbc.update("TRUNCATE TABLE task_detail_view");
        jdbc.update("TRUNCATE TABLE project_view");
        jdbc.update("TRUNCATE TABLE knowledge_list_view");
        jdbc.update("TRUNCATE TABLE knowledge_detail_view");
        jdbc.update("TRUNCATE TABLE knowledge_link_view");
        jdbc.update("TRUNCATE TABLE tag_view");
        jdbc.update("TRUNCATE TABLE deposit_session");
        jdbc.update("""
                UPDATE knowledge_network_stats
                   SET active_count = 0, archived_count = 0, link_count = 0,
                       orphan_count = 0, week_new_count = 0, week_new_link_count = 0,
                       last_inspection_at = NULL, updated_at = now()
                 WHERE id = 1
                """);

        seededProjectId = projectHandler.handle(
                new CreateProjectCommand("CS61A", "掌握递归", "12 周"));
    }

    // ========== helpers ==========

    /** 将任务推进到 PASSED_PENDING_KNOWLEDGE（approve 后触发 TaskApprovedListener）。 */
    private UUID approveNewTask() {
        TaskId id = createTaskHandler.handle(new CreateTaskCommand(
                seededProjectId.value(), "任务", 30, "ok", null, null));
        UUID taskId = id.value();
        startHandler.handle(new StartTaskCommand(taskId));
        submitHandler.handle(new SubmitTaskCommand(taskId));
        approveHandler.handle(new ApproveTaskCommand(taskId));
        return taskId;
    }

    private String sessionStatus(UUID taskId) {
        return jdbc.queryForObject(
                "SELECT status FROM deposit_session WHERE task_id = ?", String.class, taskId);
    }

    private int sessionCount(UUID taskId) {
        Integer c = jdbc.queryForObject(
                "SELECT knowledge_count FROM deposit_session WHERE task_id = ?",
                Integer.class, taskId);
        return c == null ? 0 : c;
    }

    private boolean sessionExists(UUID taskId) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM deposit_session WHERE task_id = ?",
                Integer.class, taskId);
        return n != null && n > 0;
    }

    private String taskStatus(UUID taskId) {
        return jdbc.queryForObject(
                "SELECT status FROM task_board_view WHERE task_id = ?", String.class, taskId);
    }

    private List<String> taskEventTypes(UUID taskId) {
        return jdbc.queryForList(
                "SELECT event_type FROM event_store WHERE aggregate_type = 'Task' AND aggregate_id = ? ORDER BY version",
                String.class, taskId);
    }

    private int knowledgeDepositedFor(UUID taskId) {
        Integer n = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                  FROM event_store
                 WHERE aggregate_type = 'Knowledge'
                   AND event_type = 'KnowledgeDeposited'
                   AND (payload->>'taskId')::uuid = ?
                """,
                Integer.class, taskId);
        return n == null ? 0 : n;
    }

    // ============================================================= Pipeline

    @Nested
    @DisplayName("第 1 段：TaskApproved → deposit_session OPEN")
    class Stage1_OpenSession {

        @Test
        @DisplayName("approve 任务后，deposit_session 自动建出 OPEN 行（knowledge_count = 0）")
        void should_open_session_after_task_approved() {
            UUID taskId = approveNewTask();

            assertThat(sessionExists(taskId)).isTrue();
            assertThat(sessionStatus(taskId)).isEqualTo("OPEN");
            assertThat(sessionCount(taskId)).isZero();
            assertThat(taskStatus(taskId)).isEqualTo("PASSED_PENDING_KNOWLEDGE");
        }
    }

    // ============================================================= Deposit

    @Nested
    @DisplayName("第 2 段：DepositService.depositKnowledgeForTask")
    class Stage2_DepositForTask {

        @Test
        @DisplayName("OPEN 会话下登记 2 条知识：knowledge_count = 2，event_store 各 1 条 KnowledgeDeposited")
        void should_deposit_knowledge_and_increment_counter() {
            UUID taskId = approveNewTask();

            KnowledgeId k1 = depositService.depositKnowledgeForTask(
                    taskId, seededProjectId.value(),
                    "尾递归优化原理", List.of("递归", "优化"), Priority.P1);
            KnowledgeId k2 = depositService.depositKnowledgeForTask(
                    taskId, seededProjectId.value(),
                    "栈帧与堆栈溢出边界", List.of("栈"), Priority.P2);

            assertThat(k1).isNotEqualTo(k2);
            assertThat(sessionCount(taskId)).isEqualTo(2);
            assertThat(knowledgeDepositedFor(taskId)).isEqualTo(2);
            // 会话仍保持 OPEN，等待精神确认完成
            assertThat(sessionStatus(taskId)).isEqualTo("OPEN");
        }

        @Test
        @DisplayName("未 approve 的任务深度沉淀：抛 DepositSessionNotOpenException")
        void should_reject_deposit_without_open_session() {
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> depositService.depositKnowledgeForTask(
                    ghost, seededProjectId.value(),
                    "any", List.of("t"), Priority.P1))
                    .isInstanceOf(DepositSessionNotOpenException.class)
                    .extracting("taskId").isEqualTo(ghost);

            assertThat(knowledgeDepositedFor(ghost)).isZero();
        }
    }

    // ============================================================= Complete

    @Nested
    @DisplayName("第 3+4 段：completeDeposit → Task DONE")
    class Stage34_CompleteAndTaskDone {

        @Test
        @DisplayName("正常闭环：1 条沉淀 + completeDeposit → session COMPLETED + Task DONE")
        void should_finish_pipeline_with_one_knowledge() {
            UUID taskId = approveNewTask();
            depositService.depositKnowledgeForTask(
                    taskId, seededProjectId.value(),
                    "内容", List.of("T1"), Priority.P1);

            depositService.completeDeposit(taskId);

            assertThat(sessionStatus(taskId)).isEqualTo("COMPLETED");
            assertThat(sessionCount(taskId)).isEqualTo(1);
            assertThat(taskStatus(taskId)).isEqualTo("DONE");
            assertThat(taskEventTypes(taskId))
                    .contains("TaskApproved", "TaskCompleted");
        }

        @Test
        @DisplayName("零沉淀闭环：精神确认无新知识（count=0）也能推进到 DONE")
        void should_finish_pipeline_with_zero_knowledge() {
            UUID taskId = approveNewTask();

            depositService.completeDeposit(taskId);

            assertThat(sessionStatus(taskId)).isEqualTo("COMPLETED");
            assertThat(sessionCount(taskId)).isZero();
            assertThat(taskStatus(taskId)).isEqualTo("DONE");
            // 任务事件流最后一条是 TaskCompleted
            List<String> evts = taskEventTypes(taskId);
            assertThat(evts.get(evts.size() - 1)).isEqualTo("TaskCompleted");
        }

        @Test
        @DisplayName("重复 completeDeposit：第二次抛 DepositSessionNotOpenException，不会再触发 Task.complete")
        void should_reject_double_complete() {
            UUID taskId = approveNewTask();
            depositService.completeDeposit(taskId);

            int completedCountBefore = (int) taskEventTypes(taskId).stream()
                    .filter("TaskCompleted"::equals).count();

            assertThatThrownBy(() -> depositService.completeDeposit(taskId))
                    .isInstanceOf(DepositSessionNotOpenException.class);

            int completedCountAfter = (int) taskEventTypes(taskId).stream()
                    .filter("TaskCompleted"::equals).count();
            assertThat(completedCountAfter).isEqualTo(completedCountBefore);
        }

        @Test
        @DisplayName("未 approve 的任务 completeDeposit：抛 DepositSessionNotOpenException")
        void should_reject_complete_without_session() {
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> depositService.completeDeposit(ghost))
                    .isInstanceOf(DepositSessionNotOpenException.class);
        }
    }

    // ============================================================= Idempotency

    @Nested
    @DisplayName("会话幂等性（重投事件不重复建 session）")
    class SessionIdempotency {

        @Test
        @DisplayName("重复调 openDepositEntry：仍只有一行 session，不重置 counter")
        void should_noop_on_duplicate_open() {
            UUID taskId = approveNewTask();
            depositService.depositKnowledgeForTask(
                    taskId, seededProjectId.value(),
                    "x", List.of("t"), Priority.P1);

            // 模拟 M1 重投 TaskApproved 事件
            depositService.openDepositEntry(taskId);
            depositService.openDepositEntry(taskId);

            assertThat(sessionStatus(taskId)).isEqualTo("OPEN");
            assertThat(sessionCount(taskId)).isEqualTo(1);
        }
    }
}
