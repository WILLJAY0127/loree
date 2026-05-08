package com.loree.task.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.infra.web.PageView;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import com.loree.task.application.command.ApproveTaskCommand;
import com.loree.task.application.command.ApproveTaskCommandHandler;
import com.loree.task.application.command.CreateTaskCommand;
import com.loree.task.application.command.CreateTaskCommandHandler;
import com.loree.task.application.command.EditTaskCommand;
import com.loree.task.application.command.EditTaskCommandHandler;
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
import com.loree.task.application.query.ListTasksPagedQuery;
import com.loree.task.application.query.ListTasksPagedQueryHandler;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Task 聚合 REST 入站适配器（对齐 API 接口设计文档 §S2.3 / §S2.4）。
 *
 * <h3>端点映射（spec 对齐版）</h3>
 * <table border="1">
 *   <tr><th>方法</th><th>路径</th><th>角色</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks</td><td>MIND / BODY</td><td>创建任务（projectId 在 body）</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/tasks/{taskId}</td><td>MIND / BODY</td><td>编辑任务（仅 TODO 态）</td></tr>
 *   <tr><td>GET</td><td>/api/v1/tasks?projectId=&status=&page=&size=&sort=</td><td>MIND / BODY</td><td>分页列表（多条件过滤）</td></tr>
 *   <tr><td>GET</td><td>/api/v1/tasks/{taskId}</td><td>MIND / BODY</td><td>任务详情</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/start</td><td>MIND / BODY</td><td>TODO → IN_PROGRESS</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/submit</td><td>MIND / BODY</td><td>IN_PROGRESS → PENDING_REVIEW</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/approve</td><td>MIND / BODY</td><td>PENDING_REVIEW → PASSED_PENDING_KNOWLEDGE</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/reject</td><td>MIND / BODY</td><td>PENDING_REVIEW → REJECTED（带 reason）</td></tr>
 *   <tr><td>POST</td><td>/api/v1/tasks/{taskId}/restart</td><td>MIND / BODY</td><td>REJECTED → IN_PROGRESS</td></tr>
 * </table>
 *
 * <h3>遗留嵌套路径</h3>
 * 早期实现把 create / list 挂在 {@code /api/v1/projects/{projectId}/tasks} 下，spec
 * 后来统一为扁平路径。为兼容历史集成测试，旧端点保留并标记 {@code @Deprecated}：
 * <ul>
 *   <li>{@code POST /api/v1/projects/{projectId}/tasks} —— 等价于新 POST</li>
 *   <li>{@code GET  /api/v1/projects/{projectId}/tasks?status=…} —— 等价于新 GET 但不分页（裸 List）</li>
 * </ul>
 * 等所有调用方迁移完毕后再删除。前端务必使用新端点。
 *
 * <h3>角色策略</h3>
 * spec 表格细分了 start/submit/restart 为 BODY、approve/reject 为 MIND；当前实现统一开放
 * 给 MIND + BODY，与历史实现一致。该收紧动作单独评估。
 *
 * <h3>列表分页响应</h3>
 * 新 GET {@code /api/v1/tasks} 统一返回 {@link PageView} 信封：{@code content / page /
 * size / totalElements / totalPages}，与 spec §S2.4 示例一致。
 */
@RestController
@Tag(name = "Task（任务管理）", description = "TaskManagement BC 的任务聚合对外入口")
public class TaskController {

    private final CreateTaskCommandHandler createHandler;
    private final EditTaskCommandHandler editHandler;
    private final StartTaskCommandHandler startHandler;
    private final SubmitTaskCommandHandler submitHandler;
    private final ApproveTaskCommandHandler approveHandler;
    private final RejectTaskCommandHandler rejectHandler;
    private final RestartTaskCommandHandler restartHandler;
    private final ListTasksQueryHandler listHandler;
    private final ListTasksPagedQueryHandler listPagedHandler;
    private final GetTaskDetailQueryHandler detailHandler;

    public TaskController(CreateTaskCommandHandler createHandler,
                          EditTaskCommandHandler editHandler,
                          StartTaskCommandHandler startHandler,
                          SubmitTaskCommandHandler submitHandler,
                          ApproveTaskCommandHandler approveHandler,
                          RejectTaskCommandHandler rejectHandler,
                          RestartTaskCommandHandler restartHandler,
                          ListTasksQueryHandler listHandler,
                          ListTasksPagedQueryHandler listPagedHandler,
                          GetTaskDetailQueryHandler detailHandler) {
        this.createHandler = createHandler;
        this.editHandler = editHandler;
        this.startHandler = startHandler;
        this.submitHandler = submitHandler;
        this.approveHandler = approveHandler;
        this.rejectHandler = rejectHandler;
        this.restartHandler = restartHandler;
        this.listHandler = listHandler;
        this.listPagedHandler = listPagedHandler;
        this.detailHandler = detailHandler;
    }

    // ====================================================================
    // Spec 对齐端点（推荐使用）
    // ====================================================================

    @PostMapping("/api/v1/tasks")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "创建任务（spec 对齐：projectId 在 body）",
            description = "成功返回 201 + 新 taskId，Location 头指向任务详情。")
    public ResponseEntity<ApiResponse<CreateTaskResponse>> createTask(
            @Valid @RequestBody CreateTaskV2Request request) {

        CreateTaskCommand command = new CreateTaskCommand(
                request.projectId(),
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

    @PutMapping("/api/v1/tasks/{taskId}")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "编辑任务（仅 TODO 状态可编辑）",
            description = "字段全部可选；非 TODO 态返回 40904。")
    public ApiResponse<Void> editTask(@PathVariable UUID taskId,
                                      @Valid @RequestBody EditTaskRequest request) {
        editHandler.handle(new EditTaskCommand(
                taskId,
                request.title(),
                request.estimatedMinutes(),
                request.acceptanceCriteria(),
                request.subModule(),
                request.dueAt()
        ));
        return ApiResponse.ok(null);
    }

    @GetMapping("/api/v1/tasks")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "任务列表（分页 + 多条件过滤）",
            description = "支持 projectId / status（逗号分隔多值）/ isCarriedOver / page / size / sort。")
    public ApiResponse<PageView<TaskBoardView>> listTasksPaged(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean isCarriedOver,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {

        List<String> statuses = parseStatuses(status);
        SortSpec sortSpec = parseSort(sort);
        return ApiResponse.ok(listPagedHandler.handle(new ListTasksPagedQuery(
                projectId, statuses, isCarriedOver,
                page, size, sortSpec.field(), sortSpec.desc())));
    }

    // ====================================================================
    // 状态转移命令（路径与 spec 一致，无变更）
    // ====================================================================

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

    @GetMapping("/api/v1/tasks/{taskId}")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "任务详情")
    public ApiResponse<TaskDetailView> getTaskDetail(@PathVariable UUID taskId) {
        return ApiResponse.ok(detailHandler.handle(new GetTaskDetailQuery(taskId)));
    }

    // ====================================================================
    // 遗留嵌套路径（@Deprecated；保留以兼容历史集成测试）
    // ====================================================================

    /**
     * @deprecated 使用 {@link #createTask(CreateTaskV2Request)}（{@code POST /api/v1/tasks}）。
     * 旧路径将在前端全部迁移完毕后移除。
     */
    @Deprecated
    @PostMapping("/api/v1/projects/{projectId}/tasks")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "[Deprecated] 创建任务（嵌套路径，请改用 POST /api/v1/tasks）")
    public ResponseEntity<ApiResponse<CreateTaskResponse>> createTaskLegacy(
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

    /**
     * @deprecated 使用 {@link #listTasksPaged}（{@code GET /api/v1/tasks?projectId=…}），
     * 它返回带分页信封的 {@link PageView}，与 spec 对齐。本端点返回裸 {@code List}。
     */
    @Deprecated
    @GetMapping("/api/v1/projects/{projectId}/tasks")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "[Deprecated] 任务看板列表（嵌套路径，请改用 GET /api/v1/tasks）")
    public ApiResponse<List<TaskBoardView>> listTasksLegacy(
            @PathVariable UUID projectId,
            @RequestParam(required = false) TaskStatus status) {
        return ApiResponse.ok(listHandler.handle(new ListTasksQuery(projectId, status)));
    }

    // ====================================================================
    // 内部辅助
    // ====================================================================

    /** 把 {@code "TODO,IN_PROGRESS"} 拆成 {@code List<String>}；{@code null} / 空串 → null。 */
    private static List<String> parseStatuses(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    /** 解析 spec 风格的 sort：{@code "createdAt,desc"} / {@code "updatedAt,asc"}；缺省按 updatedAt DESC。 */
    private static SortSpec parseSort(String raw) {
        if (raw == null || raw.isBlank()) {
            return new SortSpec("updatedAt", true);
        }
        String[] parts = raw.split(",");
        String field = parts[0].trim();
        boolean desc = parts.length < 2 || !"asc".equalsIgnoreCase(parts[1].trim());
        return new SortSpec(field, desc);
    }

    private record SortSpec(String field, boolean desc) {
    }
}
