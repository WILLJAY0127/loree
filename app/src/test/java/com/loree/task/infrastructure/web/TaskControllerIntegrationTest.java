package com.loree.task.infrastructure.web;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.loree.task.domain.task.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link TaskController} 端到端集成测试 —— M2.2 Commit 9 收官。
 *
 * <p>一次性验证：
 * <ul>
 *   <li>Filter + AOP：{@code X-Current-Role} 头缺失 → 40302；任意合法角色（MIND / BODY）放行</li>
 *   <li>@Valid 校验：title 空白 / minutes 超范围 / reject reason 空白 → 40000</li>
 *   <li>Controller → Command → Handler → EventStore → Projection 全链路</li>
 *   <li>{@link TaskExceptionHandler}：40002 / 40402 / 40903 精确映射</li>
 *   <li>复用 {@code ProjectExceptionHandler}：40401（项目不存在）</li>
 *   <li>查询端点：列表排序 / status 过滤 / 详情字段完整</li>
 *   <li>成功响应：状态码 + Location 头 + {@code code}/{@code data}/{@code timestamp} 信封</li>
 * </ul>
 */
@SpringBootTest(classes = LoreeApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TaskControllerIntegrationTest {

    private static final String HEADER_ROLE = "X-Current-Role";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Autowired CreateProjectCommandHandler projectHandler;
    @Autowired CreateTaskCommandHandler createTaskHandler;
    @Autowired StartTaskCommandHandler startHandler;
    @Autowired SubmitTaskCommandHandler submitHandler;
    @Autowired ApproveTaskCommandHandler approveHandler;
    @Autowired RejectTaskCommandHandler rejectHandler;

    private ProjectId seededProjectId;

    @BeforeEach
    void reset() {
        jdbc.update("TRUNCATE TABLE event_store RESTART IDENTITY CASCADE");
        jdbc.update("TRUNCATE TABLE task_board_view");
        jdbc.update("TRUNCATE TABLE task_detail_view");
        jdbc.update("TRUNCATE TABLE project_view");

        seededProjectId = projectHandler.handle(new CreateProjectCommand("CS61A", "递归", "12 周"));
    }

    // ============================================================
    // POST /api/v1/projects/{projectId}/tasks —— 创建
    // ============================================================

    @Nested
    @DisplayName("POST /api/v1/projects/{projectId}/tasks")
    class CreateTask {

        @Test
        @DisplayName("MIND + 完整 body → 201 + Location + data.taskId")
        void createTask_full_body_with_mind_returns_201() throws Exception {
            String body = json.writeValueAsString(new CreateTaskRequest(
                    "完成第二章练习",
                    60,
                    "至少通过 8/10 单元测试",
                    "第二章-递归",
                    Instant.now().plus(3, ChronoUnit.DAYS)
            ));

            mockMvc.perform(post("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(header().exists("Location"))
                    .andExpect(header().string("Location",
                            org.hamcrest.Matchers.startsWith("/api/v1/tasks/")))
                    .andExpect(jsonPath("$.code").value(201))
                    .andExpect(jsonPath("$.data.taskId").isString())
                    .andExpect(jsonPath("$.timestamp").exists());
        }

        @Test
        @DisplayName("BODY 角色同样放行（单用户系统两个角色等权限）")
        void createTask_with_body_role_is_allowed() throws Exception {
            String body = json.writeValueAsString(new CreateTaskRequest(
                    "BODY 创建的任务", 30, "ok", null, null));

            mockMvc.perform(post("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .header(HEADER_ROLE, "BODY")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.data.taskId").isString());
        }

        @Test
        @DisplayName("缺 X-Current-Role → 40302 / 403")
        void createTask_without_role_header_returns_40302() throws Exception {
            String body = json.writeValueAsString(new CreateTaskRequest(
                    "任务", 30, "ok", null, null));

            mockMvc.perform(post("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(40302));
        }

        @Test
        @DisplayName("title 空白 → 40000 / 400")
        void createTask_blank_title_returns_40000() throws Exception {
            String body = json.writeValueAsString(new CreateTaskRequest(
                    "   ", 30, "ok", null, null));

            mockMvc.perform(post("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("estimatedMinutes 超 120 → 40000 / 400")
        void createTask_minutes_over_range_returns_40000() throws Exception {
            String body = json.writeValueAsString(new CreateTaskRequest(
                    "任务", 121, "ok", null, null));

            mockMvc.perform(post("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("项目不存在 → 40401 / 404")
        void createTask_unknown_project_returns_40401() throws Exception {
            String body = json.writeValueAsString(new CreateTaskRequest(
                    "任务", 30, "ok", null, null));
            UUID ghost = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/projects/{pid}/tasks", ghost)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40401))
                    .andExpect(jsonPath("$.detail.projectId").value(ghost.toString()));
        }

        @Test
        @DisplayName("dueAt 过去 → 40002 / 400 + detail.requestedDueAt")
        void createTask_due_at_in_past_returns_40002() throws Exception {
            Instant past = Instant.now().minus(1, ChronoUnit.HOURS);
            String body = json.writeValueAsString(new CreateTaskRequest(
                    "迟到任务", 30, "ok", null, past));

            mockMvc.perform(post("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40002))
                    .andExpect(jsonPath("$.detail.requestedDueAt").isString());
        }
    }

    // ============================================================
    // POST /api/v1/tasks/{taskId}/start
    // ============================================================

    @Nested
    @DisplayName("POST /api/v1/tasks/{taskId}/start")
    class Start {

        @Test
        @DisplayName("TODO 任务 → 204")
        void start_todo_task_returns_204() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.TODO);

            mockMvc.perform(post("/api/v1/tasks/{tid}/start", taskId)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("任务不存在 → 40402 / 404 + detail.taskId")
        void start_missing_task_returns_40402() throws Exception {
            UUID ghost = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/tasks/{tid}/start", ghost)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40402))
                    .andExpect(jsonPath("$.detail.taskId").value(ghost.toString()));
        }

        @Test
        @DisplayName("非 TODO 态 start → 40903 / 409 + detail.currentStatus+attemptedAction")
        void start_non_todo_task_returns_40903() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.IN_PROGRESS);

            mockMvc.perform(post("/api/v1/tasks/{tid}/start", taskId)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40903))
                    .andExpect(jsonPath("$.detail.currentStatus").value("IN_PROGRESS"))
                    .andExpect(jsonPath("$.detail.attemptedAction").value("start"));
        }
    }

    // ============================================================
    // POST /api/v1/tasks/{taskId}/reject
    // ============================================================

    @Nested
    @DisplayName("POST /api/v1/tasks/{taskId}/reject")
    class Reject {

        @Test
        @DisplayName("PENDING_REVIEW + reason → 204")
        void reject_with_reason_returns_204() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);
            String body = json.writeValueAsString(new RejectTaskRequest("验收未覆盖"));

            mockMvc.perform(post("/api/v1/tasks/{tid}/reject", taskId)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("reason 空白 → 40000 / 400")
        void reject_blank_reason_returns_40000() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);
            String body = json.writeValueAsString(new RejectTaskRequest("   "));

            mockMvc.perform(post("/api/v1/tasks/{tid}/reject", taskId)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(40000));
        }

        @Test
        @DisplayName("TODO 态 reject → 40903 / 409")
        void reject_todo_task_returns_40903() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.TODO);
            String body = json.writeValueAsString(new RejectTaskRequest("太早了"));

            mockMvc.perform(post("/api/v1/tasks/{tid}/reject", taskId)
                            .header(HEADER_ROLE, "MIND")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(40903));
        }
    }

    // ============================================================
    // 其他状态转移（submit / approve / restart）smoke
    // ============================================================

    @Nested
    @DisplayName("其他状态转移 smoke")
    class OtherTransitions {

        @Test
        @DisplayName("submit: IN_PROGRESS → 204")
        void submit_in_progress_returns_204() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.IN_PROGRESS);

            mockMvc.perform(post("/api/v1/tasks/{tid}/submit", taskId)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("approve: PENDING_REVIEW → 204")
        void approve_pending_review_returns_204() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);

            mockMvc.perform(post("/api/v1/tasks/{tid}/approve", taskId)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("restart: REJECTED → 204")
        void restart_rejected_returns_204() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.PENDING_REVIEW);
            rejectHandler.handle(new RejectTaskCommand(taskId, "缺测试"));

            mockMvc.perform(post("/api/v1/tasks/{tid}/restart", taskId)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNoContent());
        }
    }

    // ============================================================
    // GET /api/v1/projects/{projectId}/tasks —— 列表
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/projects/{projectId}/tasks")
    class ListTasks {

        @Test
        @DisplayName("不传 status：返回所有任务，按 updated_at DESC")
        void list_all_tasks_sorted_desc() throws Exception {
            UUID first = seedTaskAtStatus(TaskStatus.TODO);
            Thread.sleep(10);
            UUID second = seedTaskAtStatus(TaskStatus.TODO);

            mockMvc.perform(get("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .header(HEADER_ROLE, "BODY"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.length()").value(2))
                    .andExpect(jsonPath("$.data[0].taskId").value(second.toString()))
                    .andExpect(jsonPath("$.data[1].taskId").value(first.toString()));
        }

        @Test
        @DisplayName("status=IN_PROGRESS：只返回进行中任务")
        void list_filtered_by_status() throws Exception {
            seedTaskAtStatus(TaskStatus.TODO);
            UUID inProgressId = seedTaskAtStatus(TaskStatus.IN_PROGRESS);

            mockMvc.perform(get("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .param("status", "IN_PROGRESS")
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].taskId").value(inProgressId.toString()))
                    .andExpect(jsonPath("$.data[0].status").value("IN_PROGRESS"));
        }

        @Test
        @DisplayName("项目下无任务：返回空数组")
        void list_empty_when_no_task() throws Exception {
            mockMvc.perform(get("/api/v1/projects/{pid}/tasks", seededProjectId.value())
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isArray())
                    .andExpect(jsonPath("$.data.length()").value(0));
        }
    }

    // ============================================================
    // GET /api/v1/tasks/{taskId} —— 详情
    // ============================================================

    @Nested
    @DisplayName("GET /api/v1/tasks/{taskId}")
    class Detail {

        @Test
        @DisplayName("存在：返回完整字段（REJECTED 态附带 rejectReason）")
        void detail_returns_full_fields() throws Exception {
            UUID taskId = seedTaskAtStatus(TaskStatus.REJECTED);

            mockMvc.perform(get("/api/v1/tasks/{tid}", taskId)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.taskId").value(taskId.toString()))
                    .andExpect(jsonPath("$.data.status").value("REJECTED"))
                    .andExpect(jsonPath("$.data.rejectReason").value("缺测试"))
                    .andExpect(jsonPath("$.data.projectName").value("CS61A"))
                    .andExpect(jsonPath("$.data.knowledgeCount").value(0));
        }

        @Test
        @DisplayName("不存在 → 40402 / 404")
        void detail_missing_returns_40402() throws Exception {
            UUID ghost = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/tasks/{tid}", ghost)
                            .header(HEADER_ROLE, "MIND"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value(40402));
        }
    }

    // ============================================================
    // 辅助
    // ============================================================

    /**
     * 推到指定状态，REJECTED 态附带固定 reason="缺测试" 以便详情断言。
     */
    private UUID seedTaskAtStatus(TaskStatus target) {
        TaskId id = createTaskHandler.handle(new CreateTaskCommand(
                seededProjectId.value(), "任务", 30, "ok", null, null));
        UUID uuid = id.value();
        switch (target) {
            case TODO -> { /* stay */ }
            case IN_PROGRESS -> startHandler.handle(new StartTaskCommand(uuid));
            case PENDING_REVIEW -> {
                startHandler.handle(new StartTaskCommand(uuid));
                submitHandler.handle(new SubmitTaskCommand(uuid));
            }
            case REJECTED -> {
                startHandler.handle(new StartTaskCommand(uuid));
                submitHandler.handle(new SubmitTaskCommand(uuid));
                rejectHandler.handle(new RejectTaskCommand(uuid, "缺测试"));
            }
            case PASSED_PENDING_KNOWLEDGE -> {
                startHandler.handle(new StartTaskCommand(uuid));
                submitHandler.handle(new SubmitTaskCommand(uuid));
                approveHandler.handle(new ApproveTaskCommand(uuid));
            }
            default -> throw new IllegalStateException("seed 不支持: " + target);
        }
        return uuid;
    }
}
