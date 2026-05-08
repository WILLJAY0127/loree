package com.loree.task.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import com.loree.task.application.command.ChangeProjectGoalCommand;
import com.loree.task.application.command.ChangeProjectGoalCommandHandler;
import com.loree.task.application.command.ChangeProjectPeriodCommand;
import com.loree.task.application.command.ChangeProjectPeriodCommandHandler;
import com.loree.task.application.command.CreateProjectCommand;
import com.loree.task.application.command.CreateProjectCommandHandler;
import com.loree.task.application.command.DeleteProjectCommand;
import com.loree.task.application.command.DeleteProjectCommandHandler;
import com.loree.task.application.command.RenameProjectCommand;
import com.loree.task.application.command.RenameProjectCommandHandler;
import com.loree.task.application.command.UpdateProjectCommand;
import com.loree.task.application.command.UpdateProjectCommandHandler;
import com.loree.task.application.query.GetProjectByIdQuery;
import com.loree.task.application.query.GetProjectByIdQueryHandler;
import com.loree.task.application.query.ListProjectsQuery;
import com.loree.task.application.query.ListProjectsQueryHandler;
import com.loree.task.application.query.ProjectView;
import com.loree.task.domain.project.ProjectId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Project 聚合 REST 入站适配器（对齐 API 接口设计文档 §S2.1 / §S2.2）。
 *
 * <h3>端点映射（spec 对齐版）</h3>
 * <table border="1">
 *   <tr><th>方法</th><th>路径</th><th>角色</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/api/v1/projects</td><td>MIND</td><td>创建项目</td></tr>
 *   <tr><td>GET</td><td>/api/v1/projects</td><td>MIND / BODY</td><td>查询项目列表</td></tr>
 *   <tr><td>GET</td><td>/api/v1/projects/{id}</td><td>MIND / BODY</td><td>按 ID 查询单个项目</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/projects/{id}</td><td>MIND</td><td>统一更新（name / goal / period 任意子集）</td></tr>
 *   <tr><td>DELETE</td><td>/api/v1/projects/{id}</td><td>MIND</td><td>删除项目（需无关联任务）</td></tr>
 * </table>
 *
 * <h3>遗留细粒度 PUT 端点</h3>
 * 早期实现把更新拆成 {@code /name}、{@code /goal}、{@code /period} 三个子资源 PUT，
 * spec 改为单一 {@code PUT /api/v1/projects/{id}}（{@code Partial<CreateProjectBody>}
 * 语义）。三个细粒度端点保留并标记 {@code @Deprecated}，覆盖：
 * <ul>
 *   <li>历史前端代码（虽然当前 loree-web 没在用）</li>
 *   <li>已编写完毕的细粒度集成测试</li>
 * </ul>
 * 等所有调用方迁移完毕后再删除。
 *
 * <p>Controller 本身是薄适配器：翻译 HTTP → Command → Handler，不含业务逻辑。
 * 所有写操作由 Handler 内部 {@code @Transactional} 保证一致性；统一 PUT 由
 * {@link UpdateProjectCommandHandler} 内部按字段拆成多次细粒度调用。
 */
@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Project（项目管理）", description = "TaskManagement BC 的项目聚合对外入口")
public class ProjectController {

    private final CreateProjectCommandHandler createHandler;
    private final RenameProjectCommandHandler renameHandler;
    private final ChangeProjectGoalCommandHandler changeGoalHandler;
    private final ChangeProjectPeriodCommandHandler changePeriodHandler;
    private final UpdateProjectCommandHandler updateHandler;
    private final DeleteProjectCommandHandler deleteHandler;
    private final ListProjectsQueryHandler listHandler;
    private final GetProjectByIdQueryHandler getByIdHandler;

    public ProjectController(CreateProjectCommandHandler createHandler,
                             RenameProjectCommandHandler renameHandler,
                             ChangeProjectGoalCommandHandler changeGoalHandler,
                             ChangeProjectPeriodCommandHandler changePeriodHandler,
                             UpdateProjectCommandHandler updateHandler,
                             DeleteProjectCommandHandler deleteHandler,
                             ListProjectsQueryHandler listHandler,
                             GetProjectByIdQueryHandler getByIdHandler) {
        this.createHandler = createHandler;
        this.renameHandler = renameHandler;
        this.changeGoalHandler = changeGoalHandler;
        this.changePeriodHandler = changePeriodHandler;
        this.updateHandler = updateHandler;
        this.deleteHandler = deleteHandler;
        this.listHandler = listHandler;
        this.getByIdHandler = getByIdHandler;
    }

    // ------------------------------------------------------------------ Command

    @PostMapping
    @RequireRole(Role.MIND)
    @Operation(summary = "创建项目", description = "上限 5 个。成功返回 201 + 新 projectId，Location 头指向项目详情。")
    public ResponseEntity<ApiResponse<CreateProjectResponse>> createProject(
            @Valid @RequestBody CreateProjectRequest request) {

        CreateProjectCommand command = new CreateProjectCommand(
                request.name(), request.goal(), request.period());
        ProjectId id = createHandler.handle(command);

        CreateProjectResponse body = new CreateProjectResponse(id.value());
        URI location = URI.create("/api/v1/projects/" + id.value());
        return ResponseEntity
                .created(location)
                .body(ApiResponse.created(body));
    }

    @PutMapping("/{projectId}")
    @RequireRole(Role.MIND)
    @Operation(summary = "更新项目（统一 PUT，name/goal/period 任意子集）",
            description = "字段全部可选；name 空白视为不更新；goal/period 空白视为清空。")
    public ApiResponse<Void> updateProject(@PathVariable UUID projectId,
                                           @Valid @RequestBody UpdateProjectRequest request) {
        updateHandler.handle(new UpdateProjectCommand(
                projectId,
                request.name(),
                request.goal(),
                request.period()
        ));
        return ApiResponse.ok(null);
    }

    /**
     * @deprecated 使用 {@link #updateProject}（{@code PUT /api/v1/projects/{id}}）。
     */
    @Deprecated
    @PutMapping("/{projectId}/name")
    @RequireRole(Role.MIND)
    @Operation(summary = "[Deprecated] 重命名项目，请改用 PUT /api/v1/projects/{id}")
    public ApiResponse<Void> renameProject(@PathVariable UUID projectId,
                                           @Valid @RequestBody UpdateProjectNameRequest request) {
        renameHandler.handle(new RenameProjectCommand(projectId, request.name()));
        return ApiResponse.ok(null);
    }

    /**
     * @deprecated 使用 {@link #updateProject}（{@code PUT /api/v1/projects/{id}}）。
     */
    @Deprecated
    @PutMapping("/{projectId}/goal")
    @RequireRole(Role.MIND)
    @Operation(summary = "[Deprecated] 修改项目目标，请改用 PUT /api/v1/projects/{id}")
    public ApiResponse<Void> changeProjectGoal(@PathVariable UUID projectId,
                                               @Valid @RequestBody UpdateProjectGoalRequest request) {
        changeGoalHandler.handle(new ChangeProjectGoalCommand(projectId, request.goal()));
        return ApiResponse.ok(null);
    }

    /**
     * @deprecated 使用 {@link #updateProject}（{@code PUT /api/v1/projects/{id}}）。
     */
    @Deprecated
    @PutMapping("/{projectId}/period")
    @RequireRole(Role.MIND)
    @Operation(summary = "[Deprecated] 修改项目周期，请改用 PUT /api/v1/projects/{id}")
    public ApiResponse<Void> changeProjectPeriod(@PathVariable UUID projectId,
                                                 @Valid @RequestBody UpdateProjectPeriodRequest request) {
        changePeriodHandler.handle(new ChangeProjectPeriodCommand(projectId, request.period()));
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/{projectId}")
    @RequireRole(Role.MIND)
    @Operation(summary = "删除项目", description = "仅当项目无关联任务时允许；否则返回 40902。")
    public ResponseEntity<Void> deleteProject(@PathVariable UUID projectId) {
        deleteHandler.handle(new DeleteProjectCommand(projectId));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    // -------------------------------------------------------------------- Query

    @GetMapping
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "查询所有项目", description = "按 updated_at DESC 排序。")
    public ApiResponse<List<ProjectView>> listProjects() {
        return ApiResponse.ok(listHandler.handle(ListProjectsQuery.INSTANCE));
    }

    @GetMapping("/{projectId}")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "按 ID 查询单个项目")
    public ApiResponse<ProjectView> getProjectById(@PathVariable UUID projectId) {
        return ApiResponse.ok(getByIdHandler.handle(new GetProjectByIdQuery(projectId)));
    }
}
