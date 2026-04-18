package com.loree.task.application.query;

import com.loree.LoreeApplication;
import com.loree.task.application.command.ApproveTaskCommand;
import com.loree.task.application.command.ApproveTaskCommandHandler;
import com.loree.task.application.command.CreateProjectCommand;
import com.loree.task.application.command.CreateProjectCommandHandler;
import com.loree.task.application.command.CreateTaskCommand;
import com.loree.task.application.command.CreateTaskCommandHandler;
import com.loree.task.application.command.RejectTaskCommand;
import com.loree.task.application.command.RejectTaskCommandHandler;
import com.loree.task.application.command.StartTaskCommand;
import com.loree.task.application.command.StartTaskCommandHandler;
import com.loree.task.application.command.SubmitTaskCommand;
import com.loree.task.application.command.SubmitTaskCommandHandler;
import com.loree.task.domain.project.ProjectId;
import com.loree.task.domain.task.TaskId;
import com.loree.task.domain.task.TaskNotFoundException;
import com.loree.task.domain.task.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link ListTasksQueryHandler} + {@link GetTaskDetailQueryHandler} 的端到端集成测试。
 *
 * <h3>验证链路</h3>
 * Command → Handler → AFTER_COMMIT 投影 → task_board_view / task_detail_view
 * → Query → Repository JDBC → DTO
 *
 * <h3>关键断言点</h3>
 * <ul>
 *   <li>排序：按 updated_at DESC（最近操作的任务靠前）</li>
 *   <li>status 过滤：仅返回匹配条目，null 过滤返回全部</li>
 *   <li>空项目 / 不存在的项目返回空列表（不抛异常）</li>
 *   <li>详情查询：不存在时抛 {@link TaskNotFoundException}</li>
 *   <li>详情查询：reject_reason / knowledge_count / subModule / dueAt 在 DTO 中正确映射</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@ActiveProfiles("test")
class TaskQueryHandlerIntegrationTest {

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
    private RejectTaskCommandHandler rejectHandler;

    @Autowired
    private ListTasksQueryHandler listHandler;

    @Autowired
    private GetTaskDetailQueryHandler detailHandler;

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

    // ---------- ListTasksQuery ----------

    @Test
    @DisplayName("list 不传 status：返回项目下全部任务，按 updated_at DESC 排序")
    void list_returns_all_tasks_sorted_by_updated_at_desc() {
        UUID first = createTask("任务 1", null, null);
        sleepMillis(10);
        UUID second = createTask("任务 2", "子模块 A", null);
        sleepMillis(10);
        UUID third = createTask("任务 3", null,
                Instant.now().plus(7, ChronoUnit.DAYS));

        List<TaskBoardView> items = listHandler.handle(ListTasksQuery.ofProject(seededProjectId.value()));

        assertThat(items).hasSize(3);
        assertThat(items).extracting(TaskBoardView::taskId)
                .containsExactly(third, second, first);
        assertThat(items).allSatisfy(v -> {
            assertThat(v.projectId()).isEqualTo(seededProjectId.value());
            assertThat(v.projectName()).isEqualTo("CS61A");
            assertThat(v.status()).isEqualTo("TODO");
        });
    }

    @Test
    @DisplayName("list 传 status=TODO：只返回 TODO 态任务")
    void list_filters_by_status() {
        UUID todoTask = createTask("还没开始", null, null);
        UUID inProgressTask = createTask("进行中任务", null, null);
        startHandler.handle(new StartTaskCommand(inProgressTask));

        List<TaskBoardView> todoItems = listHandler.handle(
                new ListTasksQuery(seededProjectId.value(), TaskStatus.TODO));

        assertThat(todoItems).hasSize(1);
        assertThat(todoItems.get(0).taskId()).isEqualTo(todoTask);
        assertThat(todoItems.get(0).status()).isEqualTo("TODO");

        List<TaskBoardView> inProgressItems = listHandler.handle(
                new ListTasksQuery(seededProjectId.value(), TaskStatus.IN_PROGRESS));

        assertThat(inProgressItems).hasSize(1);
        assertThat(inProgressItems.get(0).taskId()).isEqualTo(inProgressTask);
    }

    @Test
    @DisplayName("list 传 status=DONE：无匹配返回空列表")
    void list_returns_empty_when_no_match_for_status() {
        createTask("A", null, null);
        createTask("B", null, null);

        List<TaskBoardView> items = listHandler.handle(
                new ListTasksQuery(seededProjectId.value(), TaskStatus.DONE));

        assertThat(items).isEmpty();
    }

    @Test
    @DisplayName("list 不存在的项目 ID：返回空列表（不抛异常）")
    void list_returns_empty_for_unknown_project() {
        UUID ghost = UUID.randomUUID();

        List<TaskBoardView> items = listHandler.handle(ListTasksQuery.ofProject(ghost));

        assertThat(items).isEmpty();
    }

    @Test
    @DisplayName("list 仅返回指定项目的任务，不跨项目串扰")
    void list_is_scoped_to_project_id() {
        UUID otherProject = projectHandler.handle(
                new CreateProjectCommand("其他项目", null, null)).value();

        UUID inSeed = createTask("我的任务", null, null);
        UUID inOther = createTaskInProject(otherProject, "别的项目任务");

        List<TaskBoardView> seedItems = listHandler.handle(ListTasksQuery.ofProject(seededProjectId.value()));
        List<TaskBoardView> otherItems = listHandler.handle(ListTasksQuery.ofProject(otherProject));

        assertThat(seedItems).extracting(TaskBoardView::taskId).containsExactly(inSeed);
        assertThat(otherItems).extracting(TaskBoardView::taskId).containsExactly(inOther);
    }

    @Test
    @DisplayName("ListTasksQuery 构造器拒绝 null projectId")
    void list_query_rejects_null_project_id() {
        assertThatThrownBy(() -> new ListTasksQuery(null, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("projectId");
    }

    // ---------- GetTaskDetailQuery ----------

    @Test
    @DisplayName("detail 返回完整字段：reject_reason / knowledge_count / subModule / dueAt 正确")
    void detail_returns_all_fields_correctly() {
        Instant dueAt = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS);
        UUID taskId = createTask("完整任务", "第二章-递归", dueAt);

        startHandler.handle(new StartTaskCommand(taskId));
        submitHandler.handle(new SubmitTaskCommand(taskId));
        rejectHandler.handle(new RejectTaskCommand(taskId, "验收未覆盖"));

        TaskDetailView detail = detailHandler.handle(new GetTaskDetailQuery(taskId));

        assertThat(detail.taskId()).isEqualTo(taskId);
        assertThat(detail.projectId()).isEqualTo(seededProjectId.value());
        assertThat(detail.projectName()).isEqualTo("CS61A");
        assertThat(detail.title()).isEqualTo("完整任务");
        assertThat(detail.status()).isEqualTo("REJECTED");
        assertThat(detail.estimatedMinutes()).isEqualTo(30);
        assertThat(detail.acceptanceCriteria()).isEqualTo("ok");
        assertThat(detail.rejectReason()).isEqualTo("验收未覆盖");
        assertThat(detail.subModule()).isEqualTo("第二章-递归");
        assertThat(detail.dueAt()).isEqualTo(dueAt);
        assertThat(detail.knowledgeCount()).isZero();
        assertThat(detail.createdAt()).isNotNull();
        assertThat(detail.updatedAt()).isNotNull();
    }

    @Test
    @DisplayName("detail 任务不存在：抛 TaskNotFoundException")
    void detail_throws_when_task_missing() {
        UUID ghost = UUID.randomUUID();

        assertThatThrownBy(() -> detailHandler.handle(new GetTaskDetailQuery(ghost)))
                .isInstanceOf(TaskNotFoundException.class)
                .extracting("taskId").isEqualTo(ghost);
    }

    @Test
    @DisplayName("detail 对刚 Approve 的任务：status = PASSED_PENDING_KNOWLEDGE 且 reject_reason 为 null")
    void detail_after_approve_has_passed_pending_knowledge_status() {
        UUID taskId = createTask("顺利任务", null, null);
        startHandler.handle(new StartTaskCommand(taskId));
        submitHandler.handle(new SubmitTaskCommand(taskId));
        approveHandler.handle(new ApproveTaskCommand(taskId));

        TaskDetailView detail = detailHandler.handle(new GetTaskDetailQuery(taskId));

        assertThat(detail.status()).isEqualTo("PASSED_PENDING_KNOWLEDGE");
        assertThat(detail.rejectReason()).isNull();
    }

    @Test
    @DisplayName("GetTaskDetailQuery 构造器拒绝 null taskId")
    void detail_query_rejects_null_task_id() {
        assertThatThrownBy(() -> new GetTaskDetailQuery(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("taskId");
    }

    // ---------- 辅助 ----------

    private UUID createTask(String title, String subModule, Instant dueAt) {
        return createTaskInProject(seededProjectId.value(), title, subModule, dueAt);
    }

    private UUID createTaskInProject(UUID projectId, String title) {
        return createTaskInProject(projectId, title, null, null);
    }

    private UUID createTaskInProject(UUID projectId, String title, String subModule, Instant dueAt) {
        TaskId id = createTaskHandler.handle(new CreateTaskCommand(
                projectId, title, 30, "ok", subModule, dueAt));
        return id.value();
    }

    private void sleepMillis(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
