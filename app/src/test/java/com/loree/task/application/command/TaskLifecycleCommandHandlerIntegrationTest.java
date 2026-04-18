package com.loree.task.application.command;

import com.loree.LoreeApplication;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.task.IllegalStateTransitionException;
import com.loree.task.domain.task.TaskId;
import com.loree.task.domain.task.TaskNotFoundException;
import com.loree.task.domain.task.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 五个任务生命周期命令（Start / Submit / Approve / Reject / Restart）Handler 的端到端集成测试。
 *
 * <h3>验证链路</h3>
 * Command → Handler → Task.reconstitute → 聚合命令方法 → appendEvents(history.size)
 * → AFTER_COMMIT 投影 → task_board_view.status / task_detail_view.status / reject_reason
 *
 * <h3>关键断言点</h3>
 * <ul>
 *   <li>正常转移：两张读模型 status 列同步更新</li>
 *   <li>任务不存在：抛 {@link TaskNotFoundException}</li>
 *   <li>非法转移：抛 {@link IllegalStateTransitionException}（携带 currentStatus + attemptedAction）</li>
 *   <li>Reject：reject_reason 写入两张读模型</li>
 *   <li>Restart 保留 reject_reason 不清空（审计需求）</li>
 *   <li>驳回原因空白：{@code RejectReason} VO 拒绝 → {@link IllegalArgumentException}</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class TaskLifecycleCommandHandlerIntegrationTest {

    @Autowired
    private CreateProjectCommandHandler projectHandler;

    @Autowired
    private CreateTaskCommandHandler createHandler;

    @Autowired
    private StartTaskCommandHandler startHandler;

    @Autowired
    private SubmitTaskCommandHandler submitHandler;

    @Autowired
    private ApproveTaskCommandHandler approveHandler;

    @Autowired
    private RejectTaskCommandHandler rejectHandler;

    @Autowired
    private RestartTaskCommandHandler restartHandler;

    @Autowired
    private JdbcTemplate jdbc;

    private ProjectId seededProjectId;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE task_board_view");
        jdbc.update("TRUNCATE TABLE task_detail_view");
        jdbc.update("TRUNCATE TABLE project_view");

        seededProjectId = projectHandler.handle(
                new CreateProjectCommand("CS61A", "掌握递归", "12 周"));
    }

    @Nested
    @DisplayName("StartTaskCommandHandler")
    class Start {

        @Test
        @DisplayName("TODO → IN_PROGRESS，两张读模型 status 同步")
        void should_start_from_todo() {
            UUID taskId = seedTaskAtStatus(TaskStatus.TODO);

            startHandler.handle(new StartTaskCommand(taskId));

            assertStatus(taskId, "IN_PROGRESS");
        }

        @Test
        @DisplayName("任务不存在：抛 TaskNotFoundException，不写事件")
        void should_throw_when_task_missing() {
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> startHandler.handle(new StartTaskCommand(ghost)))
                    .isInstanceOf(TaskNotFoundException.class)
                    .extracting("taskId").isEqualTo(ghost);

            assertThat(countEventsByAggregate(ghost)).isZero();
        }

        @Test
        @DisplayName("非 TODO 态 start：抛 IllegalStateTransitionException")
        void should_reject_start_from_non_todo() {
            UUID taskId = seedTaskAtStatus(TaskStatus.IN_PROGRESS);

            assertThatThrownBy(() -> startHandler.handle(new StartTaskCommand(taskId)))
                    .isInstanceOf(IllegalStateTransitionException.class)
                    .hasMessageContaining("start");
        }
    }

    @Nested
    @DisplayName("SubmitTaskCommandHandler")
    class Submit {

        @Test
        @DisplayName("IN_PROGRESS → PENDING_REVIEW")
        void should_submit_from_in_progress() {
            UUID taskId = seedTaskAtStatus(TaskStatus.IN_PROGRESS);

            submitHandler.handle(new SubmitTaskCommand(taskId));

            assertStatus(taskId, "PENDING_REVIEW");
        }

        @Test
        @DisplayName("TODO 态 submit：抛 IllegalStateTransitionException")
        void should_reject_submit_from_todo() {
            UUID taskId = seedTaskAtStatus(TaskStatus.TODO);

            assertThatThrownBy(() -> submitHandler.handle(new SubmitTaskCommand(taskId)))
                    .isInstanceOf(IllegalStateTransitionException.class)
                    .hasMessageContaining("submit");
        }
    }

    @Nested
    @DisplayName("ApproveTaskCommandHandler")
    class Approve {

        @Test
        @DisplayName("PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE")
        void should_approve_from_pending_review() {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);

            approveHandler.handle(new ApproveTaskCommand(taskId));

            assertStatus(taskId, "PASSED_PENDING_KNOWLEDGE");
        }

        @Test
        @DisplayName("IN_PROGRESS 态 approve：抛 IllegalStateTransitionException")
        void should_reject_approve_from_in_progress() {
            UUID taskId = seedTaskAtStatus(TaskStatus.IN_PROGRESS);

            assertThatThrownBy(() -> approveHandler.handle(new ApproveTaskCommand(taskId)))
                    .isInstanceOf(IllegalStateTransitionException.class)
                    .hasMessageContaining("approve");
        }
    }

    @Nested
    @DisplayName("RejectTaskCommandHandler")
    class Reject {

        @Test
        @DisplayName("PENDING_REVIEW → REJECTED，reject_reason 写入两张读模型")
        void should_reject_from_pending_review_and_persist_reason() {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);

            rejectHandler.handle(new RejectTaskCommand(taskId, "验收标准未覆盖"));

            assertStatus(taskId, "REJECTED");
            assertRejectReason(taskId, "验收标准未覆盖");
        }

        @Test
        @DisplayName("空白 reason 由 RejectReason VO 拒绝，不写事件")
        void should_reject_blank_reason_via_vo() {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);
            int eventsBefore = countEventsByAggregate(taskId);

            assertThatThrownBy(() -> rejectHandler.handle(new RejectTaskCommand(taskId, "   ")))
                    .isInstanceOf(IllegalArgumentException.class);

            assertThat(countEventsByAggregate(taskId)).isEqualTo(eventsBefore);
            assertStatus(taskId, "PENDING_REVIEW");
        }

        @Test
        @DisplayName("TODO 态 reject：抛 IllegalStateTransitionException")
        void should_reject_reject_from_todo() {
            UUID taskId = seedTaskAtStatus(TaskStatus.TODO);

            assertThatThrownBy(() -> rejectHandler.handle(new RejectTaskCommand(taskId, "太早了")))
                    .isInstanceOf(IllegalStateTransitionException.class)
                    .hasMessageContaining("reject");
        }
    }

    @Nested
    @DisplayName("RestartTaskCommandHandler")
    class Restart {

        @Test
        @DisplayName("REJECTED → IN_PROGRESS，reject_reason 保留不清空")
        void should_restart_from_rejected_and_preserve_reason() {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);
            rejectHandler.handle(new RejectTaskCommand(taskId, "缺单元测试"));
            assertRejectReason(taskId, "缺单元测试");

            restartHandler.handle(new RestartTaskCommand(taskId));

            assertStatus(taskId, "IN_PROGRESS");
            assertRejectReason(taskId, "缺单元测试");
        }

        @Test
        @DisplayName("任务不存在：抛 TaskNotFoundException")
        void should_throw_when_task_missing() {
            UUID ghost = UUID.randomUUID();

            assertThatThrownBy(() -> restartHandler.handle(new RestartTaskCommand(ghost)))
                    .isInstanceOf(TaskNotFoundException.class);
        }

        @Test
        @DisplayName("IN_PROGRESS 态 restart：抛 IllegalStateTransitionException")
        void should_reject_restart_from_in_progress() {
            UUID taskId = seedTaskAtStatus(TaskStatus.IN_PROGRESS);

            assertThatThrownBy(() -> restartHandler.handle(new RestartTaskCommand(taskId)))
                    .isInstanceOf(IllegalStateTransitionException.class)
                    .hasMessageContaining("restart");
        }
    }

    @Test
    @DisplayName("全链路：Create → Start → Submit → Approve 后 event_store 4 条事件，status = PASSED_PENDING_KNOWLEDGE")
    void full_happy_path() {
        UUID taskId = seedTaskAtStatus(TaskStatus.PASSED_PENDING_KNOWLEDGE);

        assertThat(countEventsByAggregate(taskId)).isEqualTo(4);
        assertStatus(taskId, "PASSED_PENDING_KNOWLEDGE");
    }

    @Test
    @DisplayName("命令构造器对 null 必填字段立即抛 IllegalArgumentException")
    void commands_reject_null_fields_at_construction() {
        assertThatThrownBy(() -> new StartTaskCommand(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SubmitTaskCommand(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ApproveTaskCommand(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RestartTaskCommand(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RejectTaskCommand(null, "ok"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RejectTaskCommand(UUID.randomUUID(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private UUID seedTaskAtStatus(TaskStatus target) {
        TaskId id = createHandler.handle(new CreateTaskCommand(
                seededProjectId.value(), "任务", 30, "ok", null, null));
        UUID uuid = id.value();
        if (target == TaskStatus.TODO) return uuid;
        startHandler.handle(new StartTaskCommand(uuid));
        if (target == TaskStatus.IN_PROGRESS) return uuid;
        submitHandler.handle(new SubmitTaskCommand(uuid));
        if (target == TaskStatus.PENDING_REVIEW) return uuid;
        approveHandler.handle(new ApproveTaskCommand(uuid));
        if (target == TaskStatus.PASSED_PENDING_KNOWLEDGE) return uuid;
        throw new IllegalStateException("seed 不支持目标状态：" + target);
    }

    private void assertStatus(UUID taskId, String expected) {
        String boardStatus = jdbc.queryForObject(
                "SELECT status FROM task_board_view WHERE task_id = ?",
                String.class, taskId);
        assertThat(boardStatus).isEqualTo(expected);

        String detailStatus = jdbc.queryForObject(
                "SELECT status FROM task_detail_view WHERE task_id = ?",
                String.class, taskId);
        assertThat(detailStatus).isEqualTo(expected);
    }

    private void assertRejectReason(UUID taskId, String expected) {
        String boardReason = jdbc.queryForObject(
                "SELECT reject_reason FROM task_board_view WHERE task_id = ?",
                String.class, taskId);
        assertThat(boardReason).isEqualTo(expected);

        String detailReason = jdbc.queryForObject(
                "SELECT reject_reason FROM task_detail_view WHERE task_id = ?",
                String.class, taskId);
        assertThat(detailReason).isEqualTo(expected);
    }

    private int countEventsByAggregate(UUID aggregateId) {
        Integer c = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_type = 'Task' AND aggregate_id = ?",
                Integer.class, aggregateId);
        return c == null ? 0 : c;
    }
}
