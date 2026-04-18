package com.loree.task.application.command;

import com.loree.LoreeApplication;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.project.ProjectNotFoundException;
import com.loree.task.domain.task.DueAtInPastException;
import com.loree.task.domain.task.TaskId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link CreateTaskCommandHandler} 端到端集成测试。
 *
 * <h3>验证链路</h3>
 * Command → Handler → Task 聚合 → EventStore → AFTER_COMMIT 投影 → task_board_view /
 * task_detail_view / project_view.task_count
 *
 * <h3>测试策略</h3>
 * 每个用例先清空 event_store / task_*_view / project_view，再用
 * {@link CreateProjectCommandHandler} 种入一个真实项目；断言直接读三张读模型，不依赖后续 Query 代码。
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class CreateTaskCommandHandlerIntegrationTest {

    @Autowired
    private CreateProjectCommandHandler projectHandler;

    @Autowired
    private CreateTaskCommandHandler taskHandler;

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

    @Test
    @DisplayName("handle 成功（全字段）：TaskId 返回、event_store 1 条 Created、两张任务读模型 & project_view.task_count 全部更新")
    void should_create_task_with_full_fields() {
        Instant dueAt = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS);
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "完成 CS61A 第二章练习",
                60,
                "至少通过 8/10 单元测试",
                "第二章-递归",
                dueAt
        );

        TaskId taskId = taskHandler.handle(cmd);

        assertThat(taskId).isNotNull();

        Integer taskEventCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_type = 'Task' AND aggregate_id = ?",
                Integer.class, taskId.value());
        assertThat(taskEventCount).isOne();

        Map<String, Object> boardRow = jdbc.queryForMap(
                "SELECT * FROM task_board_view WHERE task_id = ?", taskId.value());
        assertThat(boardRow.get("project_id")).isEqualTo(seededProjectId.value());
        assertThat(boardRow.get("project_name")).isEqualTo("CS61A");
        assertThat(boardRow.get("title")).isEqualTo("完成 CS61A 第二章练习");
        assertThat(boardRow.get("status")).isEqualTo("TODO");
        assertThat(((Number) boardRow.get("estimated_minutes")).intValue()).isEqualTo(60);
        assertThat(boardRow.get("acceptance_criteria")).isEqualTo("至少通过 8/10 单元测试");
        assertThat(boardRow.get("sub_module")).isEqualTo("第二章-递归");
        assertThat(boardRow.get("reject_reason")).isNull();
        assertThat(boardRow.get("due_at")).isNotNull();

        Map<String, Object> detailRow = jdbc.queryForMap(
                "SELECT * FROM task_detail_view WHERE task_id = ?", taskId.value());
        assertThat(detailRow.get("title")).isEqualTo("完成 CS61A 第二章练习");
        assertThat(detailRow.get("sub_module")).isEqualTo("第二章-递归");
        assertThat(((Number) detailRow.get("knowledge_count")).intValue()).isZero();

        Integer taskCount = jdbc.queryForObject(
                "SELECT task_count FROM project_view WHERE project_id = ?",
                Integer.class, seededProjectId.value());
        assertThat(taskCount).isOne();
    }

    @Test
    @DisplayName("handle 仅必填字段：subModule / dueAt 为 null 时读模型字段为 NULL")
    void should_create_task_with_required_fields_only() {
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "最小任务",
                30,
                "完成即可",
                null,
                null
        );

        TaskId taskId = taskHandler.handle(cmd);

        Map<String, Object> boardRow = jdbc.queryForMap(
                "SELECT * FROM task_board_view WHERE task_id = ?", taskId.value());
        assertThat(boardRow.get("sub_module")).isNull();
        assertThat(boardRow.get("due_at")).isNull();

        Map<String, Object> detailRow = jdbc.queryForMap(
                "SELECT * FROM task_detail_view WHERE task_id = ?", taskId.value());
        assertThat(detailRow.get("sub_module")).isNull();
        assertThat(detailRow.get("due_at")).isNull();
    }

    @Test
    @DisplayName("subModule 传入空白字符串由聚合规整为 null 存入读模型")
    void should_normalize_blank_sub_module_to_null() {
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "空白子模块任务",
                15,
                "ok",
                "   ",
                null
        );

        TaskId taskId = taskHandler.handle(cmd);

        Object subModule = jdbc.queryForObject(
                "SELECT sub_module FROM task_board_view WHERE task_id = ?",
                Object.class, taskId.value());
        assertThat(subModule).isNull();
    }

    @Test
    @DisplayName("项目不存在抛 ProjectNotFoundException，不写入任何事件与读模型行")
    void should_throw_when_project_missing() {
        UUID ghostProjectId = UUID.randomUUID();
        CreateTaskCommand cmd = new CreateTaskCommand(
                ghostProjectId,
                "孤儿任务",
                20,
                "ok",
                null,
                null
        );

        assertThatThrownBy(() -> taskHandler.handle(cmd))
                .isInstanceOf(ProjectNotFoundException.class)
                .hasMessageContaining(ghostProjectId.toString())
                .extracting("projectId")
                .isEqualTo(ghostProjectId);

        assertThat(countTaskEvents()).isZero();
        assertThat(countTaskBoardRows()).isZero();
    }

    @Test
    @DisplayName("dueAt 在过去抛 DueAtInPastException，不写入任何事件与读模型行")
    void should_throw_when_due_at_in_past() {
        Instant pastDueAt = Instant.now().minus(1, ChronoUnit.HOURS);
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "迟到任务",
                45,
                "ok",
                null,
                pastDueAt
        );

        assertThatThrownBy(() -> taskHandler.handle(cmd))
                .isInstanceOf(DueAtInPastException.class)
                .hasMessageContaining("截止时间")
                .extracting("requestedDueAt")
                .isEqualTo(pastDueAt);

        assertThat(countTaskEvents()).isZero();
        assertThat(countTaskBoardRows()).isZero();
    }

    @Test
    @DisplayName("dueAt 等于当前时刻视为过去（必须严格晚于 now）")
    void should_reject_due_at_equal_to_now() {
        Instant justNow = Instant.now().minus(1, ChronoUnit.SECONDS);
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "边界任务",
                10,
                "ok",
                null,
                justNow
        );

        assertThatThrownBy(() -> taskHandler.handle(cmd))
                .isInstanceOf(DueAtInPastException.class);
    }

    @Test
    @DisplayName("subModule 超长由聚合 normalizeSubModule 抛 IllegalArgumentException，无事件写入")
    void should_reject_sub_module_exceeding_max_length() {
        String tooLong = "x".repeat(201);
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "超长子模块任务",
                30,
                "ok",
                tooLong,
                null
        );

        assertThatThrownBy(() -> taskHandler.handle(cmd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("子模块长度");

        assertThat(countTaskEvents()).isZero();
    }

    @Test
    @DisplayName("空白 title 由 TaskTitle VO 拒绝")
    void should_reject_blank_title() {
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "   ",
                30,
                "ok",
                null,
                null
        );

        assertThatThrownBy(() -> taskHandler.handle(cmd))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("任务标题");

        assertThat(countTaskEvents()).isZero();
    }

    @Test
    @DisplayName("estimatedMinutes 超出 [1,120] 由 EstimatedDuration VO 拒绝")
    void should_reject_duration_out_of_range() {
        CreateTaskCommand cmd = new CreateTaskCommand(
                seededProjectId.value(),
                "超时任务",
                121,
                "ok",
                null,
                null
        );

        assertThatThrownBy(() -> taskHandler.handle(cmd))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(countTaskEvents()).isZero();
    }

    @Test
    @DisplayName("Command 必填字段为 null：record 构造器立即抛 IllegalArgumentException")
    void should_reject_null_required_fields_at_command_construction() {
        UUID pid = seededProjectId.value();

        assertThatThrownBy(() -> new CreateTaskCommand(null, "t", 10, "c", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("projectId");

        assertThatThrownBy(() -> new CreateTaskCommand(pid, null, 10, "c", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("title");

        assertThatThrownBy(() -> new CreateTaskCommand(pid, "t", 10, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("acceptanceCriteria");
    }

    private int countTaskEvents() {
        Integer c = jdbc.queryForObject(
                "SELECT COUNT(*) FROM event_store WHERE aggregate_type = 'Task'",
                Integer.class);
        return c == null ? 0 : c;
    }

    private int countTaskBoardRows() {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM task_board_view", Integer.class);
        return c == null ? 0 : c;
    }
}
