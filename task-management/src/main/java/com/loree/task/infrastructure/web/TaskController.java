package com.loree.task.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import com.loree.task.application.command.ApproveTaskCommand;
import com.loree.task.application.command.ApproveTaskCommandHandler;
import com.loree.task.application.command.CreateTaskCommand;
import com.loree.task.application.command.CreateTaskCommandHandler;
import com.loree.task.application.command.RejectTaskCommand;
import com.loree.task.application.command.RejectTaskCommandHandler;
import com.loree.task.application.command.RestartTaskCommand;
import com.loree.task.application.command.RestartTaskCommandHandler;
import com.loree.task.application.command.StartTaskCommand;
import com.loree.task.application.command.StartTaskCommandHandler;
import com.loree.task.application.command.SubmitTaskCommand;
import com.loree.task.application.command.SubmitTaskCommandHandler;
import com.loree.task.application.query.GetTaskDetailQuery;
import com.loree.task.application.query.GetTaskDetailQueryHandler;
import com.loree.task.application.query.ListTasksQuery;
import com.loree.task.application.query.ListTasksQueryHandler;
import com.loree.task.application.query.TaskBoardView;
import com.loree.task.application.query.TaskDetailView;
import com.loree.task.domain.task.TaskId;
import com.loree.task.domain.task.TaskStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Task 聚合 REST 入站适配器（对齐 API 接口设计文档 §S3）。
 *
 * <h3>端点映射</h3>
 * <table border="1">
 *   <tr><th>方法</th><th>路径</th><th>角色</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/api/v1/projects/{projectId}/tasks</td><td>MIND / BODY</td><td>创建任务 → 201 + Location</td></tr>
 *   <tr><td>GET</td><td>/api/v1/projects/{projectId}/tasks?status=…</td><td>MIND / BODY</td><td>任务看板（可按状态过滤）</td></tr>
 *   <tr><td>GET</td><td>/api/v1/tasks/{taskId}</td><td>MIND / BODY</td><td>任务详情</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/start</td><td>MIND / BODY</td><td>TODO → IN_PROGRESS</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/submit</td><td>MIND / BODY</td><td>IN_PROGRESS → PENDING_REVIEW</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/approve</td><td>MIND / BODY</td><td>PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/reject</td><td>MIND / BODY</td><td>PENDING_REVIEW → REJECTED（带 reason）</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/restart</td><td>MIND / BODY</td><td>REJECTED → IN_PROGRESS</td></tr>
 * </table>
 *
 * <h3>为何不用类级 {@code @RequestMapping}</h3>
 * 8 个端点分布在两个不同的资源路径前缀下（{@code /api/v1/projects/{pid}/tasks} 与
 * {@code /api/v1/tasks/{tid}}）。统一用 {@code @RequestMapping("/api/v1")} 再在
 * 方法级拼后缀可读性更差；每个方法显式完整路径反而更接近 OpenAPI 文档的书写习惯。
 *
 * <h3>状态转移命令统一返回 204</h3>
 * 符合"这是命令"的 CQRS 语义；前端如需刷新看板 / 详情请再次发起 Query。
 */
@RestController
@Tag(name = "Task（任务管理）", description = "TaskManagement BC 的任务聚合对外入口")
public class TaskController {

    private final CreateTaskCommandHandler createHandler;
    private final StartTaskCommandHandler startHandler;
    private final SubmitTaskCommandHandler submitHandler;
    private final ApproveTaskCommandHandler approveHandler;
    private final RejectTaskCommandHandler rejectHandler;
    private final RestartTaskCommandHandler restartHandler;
    private final ListTasksQueryHandler listHandler;
    private final GetTaskDetailQueryHandler detailHandler;

    public TaskController(CreateTaskCommandHandler createHandler,
                          StartTaskCommandHandler startHandler,
                          SubmitTaskCommandHandler submitHandler,
                          ApproveTaskCommandHandler approveHandler,
                          RejectTaskCommandHandler rejectHandler,
                          RestartTaskCommandHandler restartHandler,
                          ListTasksQueryHandler listHandler,
                          GetTaskDetailQueryHandler detailHandler) {
        this.createHandler = createHandler;
        this.startHandler = startHandler;
        this.submitHandler = submitHandler;
        this.approveHandler = approveHandler;
        this.rejectHandler = rejectHandler;
        this.restartHandler = restartHandler;
        this.listHandler = listHandler;
        this.detailHandler = detailHandler;
    }

    // ------------------------------------------------------------------ Command

    @PostMapping("/api/v1/projects/{projectId}/tasks")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "创建任务", description = "成功返回 201 + 新 taskId，Location 头指向任务详情。")
    public ResponseEntity<ApiResponse<CreateTaskResponse>> createTask(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateTaskRequest request) {

        CreateTaskCommand command = new CreateTaskCommand(
                projectId,
                request.title(),
                request.estimatedMinutes(),
                request.acceptanceCriteria(),
                request.subModule(),
                request.dueAt()
        );
        TaskId id = createHandler.handle(command);

        CreateTaskResponse body = new CreateTaskResponse(id.value());
        URI location = URI.create("/api/v1/tasks/" + id.value());
        return ResponseEntity
                .created(location)
                .body(ApiResponse.created(body));
    }

    @PostMapping("/api/v1/tasks/{taskId}/start")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "开始任务（TODO → IN_PROGRESS）")
    public ResponseEntity<Void> startTask(@PathVariable UUID taskId) {
        startHandler.handle(new StartTaskCommand(taskId));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/api/v1/tasks/{taskId}/submit")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "提交评审（IN_PROGRESS → PENDING_REVIEW）")
    public ResponseEntity<Void> submitTask(@PathVariable UUID taskId) {
        submitHandler.handle(new SubmitTaskCommand(taskId));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/api/v1/tasks/{taskId}/approve")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "评审通过（PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE）")
    public ResponseEntity<Void> approveTask(@PathVariable UUID taskId) {
        approveHandler.handle(new ApproveTaskCommand(taskId));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/api/v1/tasks/{taskId}/reject")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "评审驳回（PENDING_REVIEW → REJECTED，附 reason）")
    public ResponseEntity<Void> rejectTask(@PathVariable UUID taskId,
                                           @Valid @RequestBody RejectTaskRequest request) {
        rejectHandler.handle(new RejectTaskCommand(taskId, request.reason()));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/api/v1/tasks/{taskId}/restart")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "重新开始（REJECTED → IN_PROGRESS，lastRejectReason 保留）")
    public ResponseEntity<Void> restartTask(@PathVariable UUID taskId) {
        restartHandler.handle(new RestartTaskCommand(taskId));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    // -------------------------------------------------------------------- Query

    @GetMapping("/api/v1/projects/{projectId}/tasks")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "任务看板列表", description = "按 updated_at DESC 排序；可传 status 过滤。")
    public ApiResponse<List<TaskBoardView>> listTasks(@PathVariable UUID projectId,
                                                      @RequestParam(required = false) TaskStatus status) {
        return ApiResponse.ok(listHandler.handle(new ListTasksQuery(projectId, status)));
    }

    @GetMapping("/api/v1/tasks/{taskId}")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "任务详情")
    public ApiResponse<TaskDetailView> getTaskDetail(@PathVariable UUID taskId) {
        return ApiResponse.ok(detailHandler.handle(new GetTaskDetailQuery(taskId)));
    }
}
