package com.loree.task.domain.task;

import com.loree.shared.domain.DomainEvent;
import com.loree.task.domain.project.ProjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Task 聚合根单元测试。
 *
 * <p>纯 Java 领域代码，不加载 Spring 上下文；验证：
 * <ul>
 *   <li>6 个值对象的不变量</li>
 *   <li>create 产出的 {@link TaskEvent.Created} 字段映射</li>
 *   <li>状态机 6 条合法转移 + 5 条非法转移的 409 语义</li>
 *   <li>事件流 reconstitute 后可继续执行命令且版本号正确累加</li>
 * </ul>
 */
class TaskTest {

    private static TaskTitle title(String s) {
        return TaskTitle.of(s);
    }

    private static AcceptanceCriteria criteria(String s) {
        return AcceptanceCriteria.of(s);
    }

    private static EstimatedDuration duration(int m) {
        return EstimatedDuration.of(m);
    }

    private static Task newTask() {
        return Task.create(
                TaskId.newId(),
                ProjectId.newId(),
                title("完成 CS61A 第二章练习"),
                duration(60),
                criteria("本章所有 lab 绿灯，写 1 段递归反思"),
                "递归与高阶函数",
                Instant.now().plusSeconds(86400)
        );
    }

    /** 把 Task 推进到指定状态（基于 {@link #newTask()} 得到的 TODO 态出发）。 */
    private static Task advanceTo(TaskStatus target) {
        Task t = newTask();
        switch (target) {
            case TODO -> { /* no-op */ }
            case IN_PROGRESS -> t.start();
            case PENDING_REVIEW -> { t.start(); t.submit(); }
            case REJECTED -> { t.start(); t.submit(); t.reject(RejectReason.of("缺少验收证据")); }
            case PASSED_PENDING_KNOWLEDGE -> { t.start(); t.submit(); t.approve(); }
            case DONE -> { t.start(); t.submit(); t.approve(); t.complete(); }
        }
        return t;
    }

    @Nested
    @DisplayName("值对象不变量")
    class ValueObjects {

        @Test
        @DisplayName("TaskId.newId 每次不同")
        void task_id_is_unique() {
            assertThat(TaskId.newId()).isNotEqualTo(TaskId.newId());
        }

        @Test
        @DisplayName("TaskTitle 拒绝 null / 空白 / 超长")
        void title_rejects_invalid() {
            assertThatThrownBy(() -> new TaskTitle(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new TaskTitle("   "))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new TaskTitle("x".repeat(TaskTitle.MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("TaskTitle 构造时自动 trim")
        void title_trims_whitespace() {
            assertThat(new TaskTitle("  完成练习  ").value()).isEqualTo("完成练习");
        }

        @Test
        @DisplayName("EstimatedDuration 拒绝越界（0 / 121 / 负数）")
        void duration_rejects_out_of_range() {
            assertThatThrownBy(() -> new EstimatedDuration(0))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new EstimatedDuration(-1))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new EstimatedDuration(EstimatedDuration.MAX_MINUTES + 1))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("EstimatedDuration 接受边界 1 和 120")
        void duration_accepts_boundaries() {
            assertThat(new EstimatedDuration(1).minutes()).isEqualTo(1);
            assertThat(new EstimatedDuration(120).minutes()).isEqualTo(120);
        }

        @Test
        @DisplayName("AcceptanceCriteria 拒绝 null / 空白 / 超长")
        void criteria_rejects_invalid() {
            assertThatThrownBy(() -> new AcceptanceCriteria(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new AcceptanceCriteria("   "))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new AcceptanceCriteria("x".repeat(AcceptanceCriteria.MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("RejectReason 拒绝 null / 空白 / 超长")
        void reject_reason_rejects_invalid() {
            assertThatThrownBy(() -> new RejectReason(null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new RejectReason("   "))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new RejectReason("x".repeat(RejectReason.MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("create —— 新建任务")
    class Create {

        @Test
        @DisplayName("产出 1 条 Created 事件，状态 = TODO，版本 = 1")
        void emits_created_event() {
            TaskId id = TaskId.newId();
            ProjectId pid = ProjectId.newId();
            Instant due = Instant.now().plusSeconds(3600);

            Task task = Task.create(id, pid,
                    title("T"), duration(30), criteria("C"),
                    "SubA", due);

            assertThat(task.id()).isEqualTo(id);
            assertThat(task.status()).isEqualTo(TaskStatus.TODO);
            assertThat(task.version()).isEqualTo(1);
            assertThat(task.getUncommittedEvents()).hasSize(1);

            DomainEvent event = task.getUncommittedEvents().get(0);
            assertThat(event).isInstanceOfSatisfying(TaskEvent.Created.class, created -> {
                assertThat(created.taskId()).isEqualTo(id);
                assertThat(created.projectId()).isEqualTo(pid);
                assertThat(created.title().value()).isEqualTo("T");
                assertThat(created.duration().minutes()).isEqualTo(30);
                assertThat(created.criteria().value()).isEqualTo("C");
                assertThat(created.subModule()).isEqualTo("SubA");
                assertThat(created.dueAt()).isEqualTo(due);
                assertThat(created.occurredAt()).isNotNull();
                assertThat(created.eventId()).isNotNull();
            });
        }

        @Test
        @DisplayName("subModule / dueAt 允许为 null")
        void allows_null_optional_fields() {
            Task task = Task.create(TaskId.newId(), ProjectId.newId(),
                    title("T"), duration(30), criteria("C"),
                    null, null);

            assertThat(task.subModule()).isEmpty();
            assertThat(task.dueAt()).isEmpty();
        }

        @Test
        @DisplayName("subModule 空白串被规整为 null")
        void blank_sub_module_normalized_to_null() {
            Task task = Task.create(TaskId.newId(), ProjectId.newId(),
                    title("T"), duration(30), criteria("C"),
                    "   ", null);

            assertThat(task.subModule()).isEmpty();
        }

        @Test
        @DisplayName("subModule 超长 → IllegalArgumentException")
        void sub_module_too_long_rejected() {
            assertThatThrownBy(() -> Task.create(TaskId.newId(), ProjectId.newId(),
                    title("T"), duration(30), criteria("C"),
                    "x".repeat(Task.SUB_MODULE_MAX_LENGTH + 1), null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("状态机 —— 合法转移")
    class LegalTransitions {

        @Test
        @DisplayName("start: TODO → IN_PROGRESS，产生 Started 事件")
        void start_from_todo() {
            Task task = newTask();
            task.markEventsAsCommitted();

            task.start();

            assertThat(task.status()).isEqualTo(TaskStatus.IN_PROGRESS);
            assertThat(task.version()).isEqualTo(2);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(TaskEvent.Started.class);
        }

        @Test
        @DisplayName("submit: IN_PROGRESS → PENDING_REVIEW")
        void submit_from_in_progress() {
            Task task = advanceTo(TaskStatus.IN_PROGRESS);
            task.markEventsAsCommitted();

            task.submit();

            assertThat(task.status()).isEqualTo(TaskStatus.PENDING_REVIEW);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(TaskEvent.SubmittedForReview.class);
        }

        @Test
        @DisplayName("approve: PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE")
        void approve_from_pending_review() {
            Task task = advanceTo(TaskStatus.PENDING_REVIEW);
            task.markEventsAsCommitted();

            task.approve();

            assertThat(task.status()).isEqualTo(TaskStatus.PASSED_PENDING_KNOWLEDGE);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(TaskEvent.Approved.class);
        }

        @Test
        @DisplayName("reject: PENDING_REVIEW → REJECTED，原因写入 lastRejectReason")
        void reject_from_pending_review() {
            Task task = advanceTo(TaskStatus.PENDING_REVIEW);
            task.markEventsAsCommitted();
            RejectReason reason = RejectReason.of("缺少验收证据");

            task.reject(reason);

            assertThat(task.status()).isEqualTo(TaskStatus.REJECTED);
            assertThat(task.lastRejectReason()).contains(reason);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOfSatisfying(TaskEvent.Rejected.class,
                            e -> assertThat(e.reason()).isEqualTo(reason));
        }

        @Test
        @DisplayName("reject 必须提供原因（null → NPE）")
        void reject_requires_reason() {
            Task task = advanceTo(TaskStatus.PENDING_REVIEW);
            assertThatThrownBy(() -> task.reject(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("restart: REJECTED → IN_PROGRESS，lastRejectReason 保留")
        void restart_from_rejected() {
            Task task = advanceTo(TaskStatus.REJECTED);
            RejectReason previous = task.lastRejectReason().orElseThrow();
            task.markEventsAsCommitted();

            task.restart();

            assertThat(task.status()).isEqualTo(TaskStatus.IN_PROGRESS);
            assertThat(task.lastRejectReason()).contains(previous);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(TaskEvent.Restarted.class);
        }

        @Test
        @DisplayName("complete: PASSED_PENDING_KNOWLEDGE → DONE")
        void complete_from_passed_pending_knowledge() {
            Task task = advanceTo(TaskStatus.PASSED_PENDING_KNOWLEDGE);
            task.markEventsAsCommitted();

            task.complete();

            assertThat(task.status()).isEqualTo(TaskStatus.DONE);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(TaskEvent.Completed.class);
        }

        @Test
        @DisplayName("完整生命周期：TODO → IN_PROGRESS → PENDING_REVIEW → REJECTED → IN_PROGRESS → PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE → DONE")
        void full_lifecycle_with_rework() {
            Task task = newTask();
            task.start();
            task.submit();
            task.reject(RejectReason.of("实验 3 未通过"));
            task.restart();
            task.submit();
            task.approve();
            task.complete();

            assertThat(task.status()).isEqualTo(TaskStatus.DONE);
            // 1 Created + 7 state events = 8
            assertThat(task.version()).isEqualTo(8);
        }
    }

    @Nested
    @DisplayName("状态机 —— 非法转移")
    class IllegalTransitions {

        @Test
        @DisplayName("在 TODO 上 submit / approve / reject / restart / complete 均 → IllegalStateTransitionException")
        void todo_forbids_non_start_commands() {
            assertIllegal(() -> advanceTo(TaskStatus.TODO).submit(),        "submit");
            assertIllegal(() -> advanceTo(TaskStatus.TODO).approve(),       "approve");
            assertIllegal(() -> advanceTo(TaskStatus.TODO).reject(RejectReason.of("x")), "reject");
            assertIllegal(() -> advanceTo(TaskStatus.TODO).restart(),       "restart");
            assertIllegal(() -> advanceTo(TaskStatus.TODO).complete(),      "complete");
        }

        @Test
        @DisplayName("IN_PROGRESS 上只能 submit；start / approve / reject / restart / complete 都非法")
        void in_progress_only_allows_submit() {
            assertIllegal(() -> advanceTo(TaskStatus.IN_PROGRESS).start(),    "start");
            assertIllegal(() -> advanceTo(TaskStatus.IN_PROGRESS).approve(),  "approve");
            assertIllegal(() -> advanceTo(TaskStatus.IN_PROGRESS).reject(RejectReason.of("x")), "reject");
            assertIllegal(() -> advanceTo(TaskStatus.IN_PROGRESS).restart(),  "restart");
            assertIllegal(() -> advanceTo(TaskStatus.IN_PROGRESS).complete(), "complete");
        }

        @Test
        @DisplayName("PENDING_REVIEW 上只能 approve / reject；start / submit / restart / complete 都非法")
        void pending_review_allows_only_approve_or_reject() {
            assertIllegal(() -> advanceTo(TaskStatus.PENDING_REVIEW).start(),    "start");
            assertIllegal(() -> advanceTo(TaskStatus.PENDING_REVIEW).submit(),   "submit");
            assertIllegal(() -> advanceTo(TaskStatus.PENDING_REVIEW).restart(),  "restart");
            assertIllegal(() -> advanceTo(TaskStatus.PENDING_REVIEW).complete(), "complete");
        }

        @Test
        @DisplayName("REJECTED 上只能 restart；其余命令都非法")
        void rejected_allows_only_restart() {
            assertIllegal(() -> advanceTo(TaskStatus.REJECTED).start(),    "start");
            assertIllegal(() -> advanceTo(TaskStatus.REJECTED).submit(),   "submit");
            assertIllegal(() -> advanceTo(TaskStatus.REJECTED).approve(),  "approve");
            assertIllegal(() -> advanceTo(TaskStatus.REJECTED).reject(RejectReason.of("x")), "reject");
            assertIllegal(() -> advanceTo(TaskStatus.REJECTED).complete(), "complete");
        }

        @Test
        @DisplayName("PASSED_PENDING_KNOWLEDGE 上只能 complete；其余命令都非法")
        void passed_pending_knowledge_allows_only_complete() {
            assertIllegal(() -> advanceTo(TaskStatus.PASSED_PENDING_KNOWLEDGE).start(),   "start");
            assertIllegal(() -> advanceTo(TaskStatus.PASSED_PENDING_KNOWLEDGE).submit(),  "submit");
            assertIllegal(() -> advanceTo(TaskStatus.PASSED_PENDING_KNOWLEDGE).approve(), "approve");
            assertIllegal(() -> advanceTo(TaskStatus.PASSED_PENDING_KNOWLEDGE).reject(RejectReason.of("x")), "reject");
            assertIllegal(() -> advanceTo(TaskStatus.PASSED_PENDING_KNOWLEDGE).restart(), "restart");
        }

        @Test
        @DisplayName("DONE 是终态，任何命令都非法")
        void done_is_terminal() {
            assertIllegal(() -> advanceTo(TaskStatus.DONE).start(),    "start");
            assertIllegal(() -> advanceTo(TaskStatus.DONE).submit(),   "submit");
            assertIllegal(() -> advanceTo(TaskStatus.DONE).approve(),  "approve");
            assertIllegal(() -> advanceTo(TaskStatus.DONE).reject(RejectReason.of("x")), "reject");
            assertIllegal(() -> advanceTo(TaskStatus.DONE).restart(),  "restart");
            assertIllegal(() -> advanceTo(TaskStatus.DONE).complete(), "complete");
        }

        private static void assertIllegal(Runnable op, String expectedAction) {
            assertThatThrownBy(op::run)
                    .isInstanceOfSatisfying(IllegalStateTransitionException.class, ex -> {
                        assertThat(ex.attemptedAction()).isEqualTo(expectedAction);
                        assertThat(ex.taskId()).isNotNull();
                        assertThat(ex.currentStatus()).isNotNull();
                    });
        }
    }

    @Nested
    @DisplayName("编辑类命令 —— 一字段一事件")
    class EditCommands {

        @Test
        @DisplayName("changeTitle 产生 TitleChanged 事件，状态更新")
        void change_title_emits_event() {
            Task task = newTask();
            task.markEventsAsCommitted();

            task.changeTitle(title("新标题"));

            assertThat(task.title().value()).isEqualTo("新标题");
            assertThat(task.version()).isEqualTo(2);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOfSatisfying(TaskEvent.TitleChanged.class,
                            e -> assertThat(e.newTitle().value()).isEqualTo("新标题"));
        }

        @Test
        @DisplayName("changeTitle 相同标题 → 幂等，不产生事件")
        void change_title_same_is_noop() {
            Task task = newTask();
            TaskTitle currentTitle = task.title();
            task.markEventsAsCommitted();

            task.changeTitle(currentTitle);

            assertThat(task.getUncommittedEvents()).isEmpty();
            assertThat(task.version()).isEqualTo(1);
        }

        @Test
        @DisplayName("changeDuration 产生 DurationChanged；相同值幂等")
        void change_duration() {
            Task task = newTask();
            task.markEventsAsCommitted();

            task.changeDuration(duration(90));
            assertThat(task.duration().minutes()).isEqualTo(90);
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(TaskEvent.DurationChanged.class);

            task.markEventsAsCommitted();
            task.changeDuration(duration(90));
            assertThat(task.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("changeCriteria 产生 CriteriaChanged；相同值幂等")
        void change_criteria() {
            Task task = newTask();
            task.markEventsAsCommitted();

            task.changeCriteria(criteria("新验收标准"));
            assertThat(task.criteria().value()).isEqualTo("新验收标准");
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOf(TaskEvent.CriteriaChanged.class);
        }

        @Test
        @DisplayName("changeSubModule 设值 / 清空（null / 空白）")
        void change_sub_module_set_and_clear() {
            Task task = newTask();
            task.markEventsAsCommitted();

            task.changeSubModule("新子模块");
            assertThat(task.subModule()).contains("新子模块");
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOfSatisfying(TaskEvent.SubModuleChanged.class,
                            e -> assertThat(e.newSubModule()).isEqualTo("新子模块"));

            task.markEventsAsCommitted();
            task.changeSubModule(null);
            assertThat(task.subModule()).isEmpty();
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOfSatisfying(TaskEvent.SubModuleChanged.class,
                            e -> assertThat(e.newSubModule()).isNull());

            task.markEventsAsCommitted();
            task.changeSubModule("   ");   // 空白 = null，与当前一致 → 幂等
            assertThat(task.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("changeSubModule 超长 → IllegalArgumentException")
        void change_sub_module_too_long() {
            Task task = newTask();
            assertThatThrownBy(() -> task.changeSubModule("x".repeat(Task.SUB_MODULE_MAX_LENGTH + 1)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("changeDueAt 设值 / 清空；相同值幂等")
        void change_due_at() {
            Task task = newTask();
            Instant originalDue = task.dueAt().orElseThrow();
            task.markEventsAsCommitted();

            Instant newDue = originalDue.plusSeconds(7200);
            task.changeDueAt(newDue);
            assertThat(task.dueAt()).contains(newDue);

            task.markEventsAsCommitted();
            task.changeDueAt(newDue);       // 相同值幂等
            assertThat(task.getUncommittedEvents()).isEmpty();

            task.changeDueAt(null);          // 清空
            assertThat(task.dueAt()).isEmpty();
            assertThat(task.getUncommittedEvents())
                    .singleElement()
                    .isInstanceOfSatisfying(TaskEvent.DueAtChanged.class,
                            e -> assertThat(e.newDueAt()).isNull());
        }

        @Test
        @DisplayName("DONE 态任意编辑命令 → IllegalStateTransitionException")
        void done_rejects_all_edits() {
            assertThatThrownBy(() -> advanceTo(TaskStatus.DONE).changeTitle(title("x")))
                    .isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(() -> advanceTo(TaskStatus.DONE).changeDuration(duration(60)))
                    .isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(() -> advanceTo(TaskStatus.DONE).changeCriteria(criteria("c")))
                    .isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(() -> advanceTo(TaskStatus.DONE).changeSubModule("x"))
                    .isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(() -> advanceTo(TaskStatus.DONE).changeDueAt(Instant.now()))
                    .isInstanceOf(IllegalStateTransitionException.class);
        }

        @Test
        @DisplayName("非 DONE 态（如 REJECTED / PENDING_REVIEW）允许编辑")
        void non_done_status_allows_edits() {
            Task rejected = advanceTo(TaskStatus.REJECTED);
            rejected.changeTitle(title("返工前改名"));
            assertThat(rejected.title().value()).isEqualTo("返工前改名");

            Task pendingReview = advanceTo(TaskStatus.PENDING_REVIEW);
            pendingReview.changeCriteria(criteria("评审中补充验收标准"));
            assertThat(pendingReview.criteria().value()).isEqualTo("评审中补充验收标准");
        }
    }

    @Nested
    @DisplayName("reconstitute —— 从事件流重建")
    class Reconstitute {

        @Test
        @DisplayName("按事件顺序还原到最新状态，不产生新未提交事件")
        void replays_history_without_new_events() {
            TaskId id = TaskId.newId();
            ProjectId pid = ProjectId.newId();
            List<DomainEvent> history = new ArrayList<>();
            history.add(TaskEvent.Created.now(id, pid,
                    title("练习"), duration(45), criteria("OK"), null, null));
            history.add(TaskEvent.Started.now(id));
            history.add(TaskEvent.SubmittedForReview.now(id));
            history.add(TaskEvent.Rejected.now(id, RejectReason.of("缺证据")));

            Task task = Task.reconstitute(id, history);

            assertThat(task.id()).isEqualTo(id);
            assertThat(task.status()).isEqualTo(TaskStatus.REJECTED);
            assertThat(task.lastRejectReason()).map(RejectReason::value).contains("缺证据");
            assertThat(task.version()).isEqualTo(4);
            assertThat(task.getUncommittedEvents()).isEmpty();
        }

        @Test
        @DisplayName("重建后可继续执行命令，version 从重建后的基础上累加")
        void can_append_command_after_reconstitute() {
            TaskId id = TaskId.newId();
            List<DomainEvent> history = List.of(
                    TaskEvent.Created.now(id, ProjectId.newId(),
                            title("T"), duration(10), criteria("C"), null, null)
            );

            Task task = Task.reconstitute(id, history);
            task.start();

            assertThat(task.status()).isEqualTo(TaskStatus.IN_PROGRESS);
            assertThat(task.version()).isEqualTo(2);
            assertThat(task.getUncommittedEvents()).hasSize(1);
        }

        @Test
        @DisplayName("重建到 DONE 后任何命令都被拒绝")
        void reconstitute_to_done_is_terminal() {
            TaskId id = TaskId.newId();
            ProjectId pid = ProjectId.newId();
            List<DomainEvent> history = List.of(
                    TaskEvent.Created.now(id, pid, title("T"), duration(10), criteria("C"), null, null),
                    TaskEvent.Started.now(id),
                    TaskEvent.SubmittedForReview.now(id),
                    TaskEvent.Approved.now(id),
                    TaskEvent.Completed.now(id)
            );

            Task task = Task.reconstitute(id, history);

            assertThat(task.status()).isEqualTo(TaskStatus.DONE);
            assertThatThrownBy(task::start)
                    .isInstanceOf(IllegalStateTransitionException.class);
        }
    }
}
