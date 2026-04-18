package com.loree.task.infrastructure.projection;

import com.loree.LoreeApplication;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.ProjectEvent;
import com.loree.task.domain.project.ProjectGoal;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectName;
import com.loree.task.domain.task.AcceptanceCriteria;
import com.loree.task.domain.task.EstimatedDuration;
import com.loree.task.domain.task.RejectReason;
import com.loree.task.domain.task.TaskEvent;
import com.loree.task.domain.task.TaskId;
import com.loree.task.domain.task.TaskStatus;
import com.loree.task.domain.task.TaskTitle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link TaskViewProjector} 对 {@link TaskEvent.Created} 分支的端到端集成测试。
 *
 * <h3>链路</h3>
 * {@code EventStore.appendEvents(TaskEvent)} → 事务提交 → AFTER_COMMIT 监听器 →
 * {@link TaskViewRepository} / {@link ProjectViewRepository} SQL →
 * 断言 {@code task_board_view} / {@code task_detail_view} / {@code project_view} 状态。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class TaskViewProjectorIntegrationTest {

    private static final String PROJECT_AGG = "Project";
    private static final String TASK_AGG = "Task";

    @Autowired
    private EventStore eventStore;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE project_view");
        jdbc.update("TRUNCATE TABLE task_board_view");
        jdbc.update("TRUNCATE TABLE task_detail_view");
    }

    /** 先插入一条 Project 事件，让 project_view 有对应行，便于 Task 投影查 project_name。 */
    private ProjectId seedProject(String name) {
        ProjectId id = ProjectId.newId();
        ProjectEvent.Created created = ProjectEvent.Created.now(
                id, ProjectName.of(name), ProjectGoal.ofNullable("G"), null);
        eventStore.appendEvents(PROJECT_AGG, id.value(), 0, List.of(created));
        return id;
    }

    @Test
    @DisplayName("TaskCreated 插入 task_board_view：字段完整，status=TODO，is_carried_over=false")
    void should_insert_board_row_on_task_created() {
        ProjectId pid = seedProject("CS61A");
        TaskId tid = TaskId.newId();
        Instant due = Instant.now().plusSeconds(86400);
        TaskEvent.Created created = TaskEvent.Created.now(
                tid, pid,
                TaskTitle.of("完成第二章练习"),
                EstimatedDuration.of(60),
                AcceptanceCriteria.of("lab 全绿 + 1 段反思"),
                "递归与高阶函数",
                due);

        eventStore.appendEvents(TASK_AGG, tid.value(), 0, List.of(created));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT * FROM task_board_view WHERE task_id = ?", tid.value());
        assertThat(row.get("project_id")).isEqualTo(pid.value());
        assertThat(row.get("project_name")).isEqualTo("CS61A");
        assertThat(row.get("title")).isEqualTo("完成第二章练习");
        assertThat(row.get("status")).isEqualTo(TaskStatus.TODO.name());
        assertThat(((Number) row.get("estimated_minutes")).intValue()).isEqualTo(60);
        assertThat(row.get("acceptance_criteria")).isEqualTo("lab 全绿 + 1 段反思");
        assertThat(row.get("reject_reason")).isNull();
        assertThat(row.get("sub_module")).isEqualTo("递归与高阶函数");
        assertThat(row.get("is_carried_over")).isEqualTo(Boolean.FALSE);
        assertThatTimestampMatches(row.get("due_at"), due);
        assertThatTimestampMatches(row.get("created_at"), created.occurredAt());
        assertThatTimestampMatches(row.get("updated_at"), created.occurredAt());
    }

    @Test
    @DisplayName("TaskCreated 同步插入 task_detail_view：字段完整，knowledge_count=0")
    void should_insert_detail_row_on_task_created() {
        ProjectId pid = seedProject("CS61A");
        TaskId tid = TaskId.newId();
        TaskEvent.Created created = TaskEvent.Created.now(
                tid, pid,
                TaskTitle.of("T"), EstimatedDuration.of(30),
                AcceptanceCriteria.of("C"), null, null);

        eventStore.appendEvents(TASK_AGG, tid.value(), 0, List.of(created));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT * FROM task_detail_view WHERE task_id = ?", tid.value());
        assertThat(row.get("project_id")).isEqualTo(pid.value());
        assertThat(row.get("project_name")).isEqualTo("CS61A");
        assertThat(row.get("title")).isEqualTo("T");
        assertThat(row.get("status")).isEqualTo(TaskStatus.TODO.name());
        assertThat(((Number) row.get("estimated_minutes")).intValue()).isEqualTo(30);
        assertThat(row.get("acceptance_criteria")).isEqualTo("C");
        assertThat(row.get("reject_reason")).isNull();
        assertThat(row.get("sub_module")).isNull();
        assertThat(row.get("due_at")).isNull();
        assertThat(((Number) row.get("knowledge_count")).intValue()).isZero();
        assertThatTimestampMatches(row.get("created_at"), created.occurredAt());
    }

    @Test
    @DisplayName("TaskCreated 把所属项目的 task_count 自增 1 并刷新 updated_at")
    void should_increment_project_task_count() {
        ProjectId pid = seedProject("P");
        int before = ((Number) jdbc.queryForMap(
                "SELECT task_count FROM project_view WHERE project_id = ?", pid.value())
                .get("task_count")).intValue();
        assertThat(before).isZero();

        TaskEvent.Created created1 = TaskEvent.Created.now(
                TaskId.newId(), pid, TaskTitle.of("T1"),
                EstimatedDuration.of(10), AcceptanceCriteria.of("C"), null, null);
        TaskEvent.Created created2 = TaskEvent.Created.now(
                TaskId.newId(), pid, TaskTitle.of("T2"),
                EstimatedDuration.of(20), AcceptanceCriteria.of("C"), null, null);

        eventStore.appendEvents(TASK_AGG, created1.taskId().value(), 0, List.of(created1));
        eventStore.appendEvents(TASK_AGG, created2.taskId().value(), 0, List.of(created2));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT task_count, updated_at FROM project_view WHERE project_id = ?", pid.value());
        assertThat(((Number) row.get("task_count")).intValue()).isEqualTo(2);
        assertThatTimestampMatches(row.get("updated_at"), created2.occurredAt());
    }

    @Test
    @DisplayName("项目不存在：TaskCreated 投影跳过（两张读模型都不插入，也不抛）")
    void should_skip_projection_when_project_missing() {
        ProjectId ghostPid = ProjectId.newId();  // 未写入 project_view
        TaskId tid = TaskId.newId();
        TaskEvent.Created created = TaskEvent.Created.now(
                tid, ghostPid, TaskTitle.of("T"),
                EstimatedDuration.of(30), AcceptanceCriteria.of("C"), null, null);

        eventStore.appendEvents(TASK_AGG, tid.value(), 0, List.of(created));

        int boardCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM task_board_view WHERE task_id = ?",
                Integer.class, tid.value());
        int detailCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM task_detail_view WHERE task_id = ?",
                Integer.class, tid.value());
        assertThat(boardCount).isZero();
        assertThat(detailCount).isZero();
    }

    @Test
    @DisplayName("项目被改名后再创建 Task：两张读模型冗余的 project_name 反映最新项目名")
    void should_reflect_renamed_project_in_task_views() {
        ProjectId pid = seedProject("原名");
        ProjectEvent.Renamed renamed = ProjectEvent.Renamed.now(pid, ProjectName.of("新名"));
        eventStore.appendEvents(PROJECT_AGG, pid.value(), 1, List.of(renamed));

        TaskId tid = TaskId.newId();
        TaskEvent.Created created = TaskEvent.Created.now(
                tid, pid, TaskTitle.of("T"),
                EstimatedDuration.of(10), AcceptanceCriteria.of("C"), null, null);
        eventStore.appendEvents(TASK_AGG, tid.value(), 0, List.of(created));

        assertThat(jdbc.queryForObject(
                "SELECT project_name FROM task_board_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("新名");
        assertThat(jdbc.queryForObject(
                "SELECT project_name FROM task_detail_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("新名");
    }

    // ---------- M2.2 Commit 4：状态转移事件 ----------

    /**
     * 已创建且可选地推进到目标状态。内部按状态机顺序一次性追加 1~6 个事件，
     * 让后续测试直接从目标状态起步，专注于最后一步的投影效果。
     *
     * <p>该 helper 会返回最终 task 在 event_store 里的版本号，供上层如果再 append
     * 新事件时传入 expectedVersion。
     */
    private int seedTaskAtStatus(ProjectId projectId, TaskId taskId, TaskStatus target) {
        List<TaskEvent> events = new java.util.ArrayList<>();
        events.add(TaskEvent.Created.now(taskId, projectId,
                TaskTitle.of("T"), EstimatedDuration.of(30),
                AcceptanceCriteria.of("C"), null, null));
        switch (target) {
            case TODO -> { /* no more */ }
            case IN_PROGRESS -> events.add(TaskEvent.Started.now(taskId));
            case PENDING_REVIEW -> {
                events.add(TaskEvent.Started.now(taskId));
                events.add(TaskEvent.SubmittedForReview.now(taskId));
            }
            case REJECTED -> {
                events.add(TaskEvent.Started.now(taskId));
                events.add(TaskEvent.SubmittedForReview.now(taskId));
                events.add(TaskEvent.Rejected.now(taskId, RejectReason.of("前置驳回原因")));
            }
            case PASSED_PENDING_KNOWLEDGE -> {
                events.add(TaskEvent.Started.now(taskId));
                events.add(TaskEvent.SubmittedForReview.now(taskId));
                events.add(TaskEvent.Approved.now(taskId));
            }
            case DONE -> {
                events.add(TaskEvent.Started.now(taskId));
                events.add(TaskEvent.SubmittedForReview.now(taskId));
                events.add(TaskEvent.Approved.now(taskId));
                events.add(TaskEvent.Completed.now(taskId));
            }
        }
        eventStore.appendEvents(TASK_AGG, taskId.value(), 0, events);
        return events.size();
    }

    private String readBoardStatus(TaskId tid) {
        return jdbc.queryForObject(
                "SELECT status FROM task_board_view WHERE task_id = ?", String.class, tid.value());
    }

    private String readDetailStatus(TaskId tid) {
        return jdbc.queryForObject(
                "SELECT status FROM task_detail_view WHERE task_id = ?", String.class, tid.value());
    }

    @Test
    @DisplayName("TaskStarted: board + detail 的 status 同步变 IN_PROGRESS，updated_at 刷新")
    void should_update_status_on_started() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.TODO);

        TaskEvent.Started started = TaskEvent.Started.now(tid);
        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion, List.of(started));

        assertThat(readBoardStatus(tid)).isEqualTo(TaskStatus.IN_PROGRESS.name());
        assertThat(readDetailStatus(tid)).isEqualTo(TaskStatus.IN_PROGRESS.name());
        assertThatTimestampMatches(
                jdbc.queryForObject("SELECT updated_at FROM task_board_view WHERE task_id = ?",
                        Timestamp.class, tid.value()),
                started.occurredAt());
    }

    @Test
    @DisplayName("TaskSubmittedForReview: IN_PROGRESS → PENDING_REVIEW")
    void should_update_status_on_submitted() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.IN_PROGRESS);

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.SubmittedForReview.now(tid)));

        assertThat(readBoardStatus(tid)).isEqualTo(TaskStatus.PENDING_REVIEW.name());
        assertThat(readDetailStatus(tid)).isEqualTo(TaskStatus.PENDING_REVIEW.name());
    }

    @Test
    @DisplayName("TaskApproved: PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE")
    void should_update_status_on_approved() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.PENDING_REVIEW);

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.Approved.now(tid)));

        assertThat(readBoardStatus(tid)).isEqualTo(TaskStatus.PASSED_PENDING_KNOWLEDGE.name());
        assertThat(readDetailStatus(tid)).isEqualTo(TaskStatus.PASSED_PENDING_KNOWLEDGE.name());
    }

    @Test
    @DisplayName("TaskRejected: status=REJECTED，reject_reason 写入两张表")
    void should_update_status_and_reason_on_rejected() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.PENDING_REVIEW);
        RejectReason reason = RejectReason.of("缺少验收证据");

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.Rejected.now(tid, reason)));

        assertThat(readBoardStatus(tid)).isEqualTo(TaskStatus.REJECTED.name());
        assertThat(readDetailStatus(tid)).isEqualTo(TaskStatus.REJECTED.name());
        assertThat(jdbc.queryForObject(
                "SELECT reject_reason FROM task_board_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("缺少验收证据");
        assertThat(jdbc.queryForObject(
                "SELECT reject_reason FROM task_detail_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("缺少验收证据");
    }

    @Test
    @DisplayName("TaskRestarted: status 回到 IN_PROGRESS，但 reject_reason 保留历史痕迹")
    void should_preserve_reject_reason_on_restarted() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.REJECTED);
        String preservedReason = jdbc.queryForObject(
                "SELECT reject_reason FROM task_board_view WHERE task_id = ?",
                String.class, tid.value());
        assertThat(preservedReason).isEqualTo("前置驳回原因");

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.Restarted.now(tid)));

        assertThat(readBoardStatus(tid)).isEqualTo(TaskStatus.IN_PROGRESS.name());
        assertThat(readDetailStatus(tid)).isEqualTo(TaskStatus.IN_PROGRESS.name());
        assertThat(jdbc.queryForObject(
                "SELECT reject_reason FROM task_board_view WHERE task_id = ?",
                String.class, tid.value()))
                .as("Restarted 不应清空 reject_reason")
                .isEqualTo("前置驳回原因");
        assertThat(jdbc.queryForObject(
                "SELECT reject_reason FROM task_detail_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("前置驳回原因");
    }

    @Test
    @DisplayName("TaskCompleted: status=DONE，project_view.done_count +1，task_count 不变")
    void should_update_status_and_done_count_on_completed() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.PASSED_PENDING_KNOWLEDGE);

        Map<String, Object> before = jdbc.queryForMap(
                "SELECT task_count, done_count FROM project_view WHERE project_id = ?", pid.value());
        assertThat(((Number) before.get("task_count")).intValue()).isEqualTo(1);
        assertThat(((Number) before.get("done_count")).intValue()).isZero();

        TaskEvent.Completed completed = TaskEvent.Completed.now(tid);
        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion, List.of(completed));

        assertThat(readBoardStatus(tid)).isEqualTo(TaskStatus.DONE.name());
        assertThat(readDetailStatus(tid)).isEqualTo(TaskStatus.DONE.name());
        Map<String, Object> after = jdbc.queryForMap(
                "SELECT task_count, done_count, updated_at FROM project_view WHERE project_id = ?",
                pid.value());
        assertThat(((Number) after.get("task_count")).intValue())
                .as("Completed 不影响 task_count")
                .isEqualTo(1);
        assertThat(((Number) after.get("done_count")).intValue()).isEqualTo(1);
        assertThatTimestampMatches(after.get("updated_at"), completed.occurredAt());
    }

    @Test
    @DisplayName("完整生命周期 Create → Start → Submit → Approve → Complete 一次性 append：最终 status=DONE，done_count=1")
    void full_lifecycle_in_single_append() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        TaskEvent.Completed completed = TaskEvent.Completed.now(tid);
        List<TaskEvent> lifecycle = List.of(
                TaskEvent.Created.now(tid, pid, TaskTitle.of("T"),
                        EstimatedDuration.of(30), AcceptanceCriteria.of("C"), null, null),
                TaskEvent.Started.now(tid),
                TaskEvent.SubmittedForReview.now(tid),
                TaskEvent.Approved.now(tid),
                completed
        );

        eventStore.appendEvents(TASK_AGG, tid.value(), 0, lifecycle);

        assertThat(readBoardStatus(tid)).isEqualTo(TaskStatus.DONE.name());
        Map<String, Object> pv = jdbc.queryForMap(
                "SELECT task_count, done_count FROM project_view WHERE project_id = ?", pid.value());
        assertThat(((Number) pv.get("task_count")).intValue()).isEqualTo(1);
        assertThat(((Number) pv.get("done_count")).intValue()).isEqualTo(1);
    }

    // ---------- M2.2 Commit 5：编辑类细粒度事件投影 ----------

    @Test
    @DisplayName("TaskTitleChanged: board + detail 的 title 同步刷新")
    void should_update_title_on_title_changed() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.IN_PROGRESS);

        TaskEvent.TitleChanged changed = TaskEvent.TitleChanged.now(tid, TaskTitle.of("新标题"));
        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion, List.of(changed));

        assertThat(jdbc.queryForObject(
                "SELECT title FROM task_board_view WHERE task_id = ?", String.class, tid.value()))
                .isEqualTo("新标题");
        assertThat(jdbc.queryForObject(
                "SELECT title FROM task_detail_view WHERE task_id = ?", String.class, tid.value()))
                .isEqualTo("新标题");
    }

    @Test
    @DisplayName("TaskDurationChanged: estimated_minutes 刷新到两张表")
    void should_update_duration_on_duration_changed() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.TODO);

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.DurationChanged.now(tid, EstimatedDuration.of(90))));

        assertThat(((Number) jdbc.queryForMap(
                "SELECT estimated_minutes FROM task_board_view WHERE task_id = ?", tid.value())
                .get("estimated_minutes")).intValue()).isEqualTo(90);
        assertThat(((Number) jdbc.queryForMap(
                "SELECT estimated_minutes FROM task_detail_view WHERE task_id = ?", tid.value())
                .get("estimated_minutes")).intValue()).isEqualTo(90);
    }

    @Test
    @DisplayName("TaskCriteriaChanged: acceptance_criteria 刷新到两张表")
    void should_update_criteria_on_criteria_changed() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.IN_PROGRESS);

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.CriteriaChanged.now(tid,
                        AcceptanceCriteria.of("新验收标准：交付 3 条反思"))));

        assertThat(jdbc.queryForObject(
                "SELECT acceptance_criteria FROM task_board_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("新验收标准：交付 3 条反思");
        assertThat(jdbc.queryForObject(
                "SELECT acceptance_criteria FROM task_detail_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("新验收标准：交付 3 条反思");
    }

    @Test
    @DisplayName("TaskSubModuleChanged: 设置 + 清空（null）均能同步到两张表")
    void should_set_and_clear_sub_module() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.TODO);

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.SubModuleChanged.now(tid, "新子模块")));

        assertThat(jdbc.queryForObject(
                "SELECT sub_module FROM task_board_view WHERE task_id = ?",
                String.class, tid.value()))
                .isEqualTo("新子模块");

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion + 1,
                List.of(TaskEvent.SubModuleChanged.now(tid, null)));

        assertThat(jdbc.queryForObject(
                "SELECT sub_module FROM task_board_view WHERE task_id = ?",
                String.class, tid.value()))
                .isNull();
        assertThat(jdbc.queryForObject(
                "SELECT sub_module FROM task_detail_view WHERE task_id = ?",
                String.class, tid.value()))
                .isNull();
    }

    @Test
    @DisplayName("TaskDueAtChanged: 设置 + 清空（null）均能同步到两张表")
    void should_set_and_clear_due_at() {
        ProjectId pid = seedProject("P");
        TaskId tid = TaskId.newId();
        int baseVersion = seedTaskAtStatus(pid, tid, TaskStatus.TODO);
        Instant newDue = Instant.now().plusSeconds(3600);

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion,
                List.of(TaskEvent.DueAtChanged.now(tid, newDue)));

        assertThatTimestampMatches(
                jdbc.queryForMap("SELECT due_at FROM task_board_view WHERE task_id = ?",
                        tid.value()).get("due_at"),
                newDue);
        assertThatTimestampMatches(
                jdbc.queryForMap("SELECT due_at FROM task_detail_view WHERE task_id = ?",
                        tid.value()).get("due_at"),
                newDue);

        eventStore.appendEvents(TASK_AGG, tid.value(), baseVersion + 1,
                List.of(TaskEvent.DueAtChanged.now(tid, null)));

        assertThat(jdbc.queryForMap(
                "SELECT due_at FROM task_board_view WHERE task_id = ?", tid.value())
                .get("due_at")).isNull();
    }

    private static void assertThatTimestampMatches(Object dbValue, Instant expected) {
        assertThat(dbValue).isInstanceOf(Timestamp.class);
        Instant actual = ((Timestamp) dbValue).toInstant().truncatedTo(ChronoUnit.MILLIS);
        assertThat(actual).isEqualTo(expected.truncatedTo(ChronoUnit.MILLIS));
    }
}
