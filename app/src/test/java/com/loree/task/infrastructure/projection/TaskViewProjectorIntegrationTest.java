package com.loree.task.infrastructure.projection;

import com.loree.LoreeApplication;
import com.loree.shared.eventsourcing.EventStore;
import com.loree.task.domain.project.ProjectEvent;
import com.loree.task.domain.project.ProjectGoal;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectName;
import com.loree.task.domain.task.AcceptanceCriteria;
import com.loree.task.domain.task.EstimatedDuration;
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

    private static void assertThatTimestampMatches(Object dbValue, Instant expected) {
        assertThat(dbValue).isInstanceOf(Timestamp.class);
        Instant actual = ((Timestamp) dbValue).toInstant().truncatedTo(ChronoUnit.MILLIS);
        assertThat(actual).isEqualTo(expected.truncatedTo(ChronoUnit.MILLIS));
    }
}
