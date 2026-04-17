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
 * <h3>端点映射</h3>
 * <table border="1">
 *   <tr><th>方法</th><th>路径</th><th>角色</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/api/v1/projects</td><td>MIND</td><td>创建项目</td></tr>
 *   <tr><td>GET</td><td>/api/v1/projects</td><td>MIND / BODY</td><td>查询项目列表</td></tr>
 *   <tr><td>GET</td><td>/api/v1/projects/{id}</td><td>MIND / BODY</td><td>按 ID 查询单个项目</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/projects/{id}/name</td><td>MIND</td><td>重命名</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/projects/{id}/goal</td><td>MIND</td><td>修改目标（传 null 清空）</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/projects/{id}/period</td><td>MIND</td><td>修改周期（传 null 清空）</td></tr>
 *   <tr><td>DELETE</td><td>/api/v1/projects/{id}</td><td>MIND</td><td>删除项目（需无关联任务）</td></tr>
 * </table>
 *
 * <h3>子资源风格理由（相比统一 PATCH）</h3>
 * <ul>
 *   <li>RESTful 语义清晰：URL 路径即表达"对哪个字段做 PUT"</li>
 *   <li>与 CQRS 命令粒度一一对应（Rename / ChangeGoal / ChangePeriod）</li>
 *   <li>字段级权限 / 审计未来若有需求可直接在路径层做中间件</li>
 * </ul>
 *
 * <p>Controller 本身是薄适配器：翻译 HTTP → Command → Handler，不含业务逻辑。
 * 所有写操作由 Handler 内部 {@code @Transactional} 保证一致性。
 */
@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Project（项目管理）", description = "TaskManagement BC 的项目聚合对外入口")
public class ProjectController {

    private final CreateProjectCommandHandler createHandler;
    private final RenameProjectCommandHandler renameHandler;
    private final ChangeProjectGoalCommandHandler changeGoalHandler;
    private final ChangeProjectPeriodCommandHandler changePeriodHandler;
    private final DeleteProjectCommandHandler deleteHandler;
    private final ListProjectsQueryHandler listHandler;
    private final GetProjectByIdQueryHandler getByIdHandler;

    public ProjectController(CreateProjectCommandHandler createHandler,
                             RenameProjectCommandHandler renameHandler,
                             ChangeProjectGoalCommandHandler changeGoalHandler,
                             ChangeProjectPeriodCommandHandler changePeriodHandler,
                             DeleteProjectCommandHandler deleteHandler,
                             ListProjectsQueryHandler listHandler,
                             GetProjectByIdQueryHandler getByIdHandler) {
        this.createHandler = createHandler;
        this.renameHandler = renameHandler;
        this.changeGoalHandler = changeGoalHandler;
        this.changePeriodHandler = changePeriodHandler;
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

    @PutMapping("/{projectId}/name")
    @RequireRole(Role.MIND)
    @Operation(summary = "重命名项目")
    public ApiResponse<Void> renameProject(@PathVariable UUID projectId,
                                           @Valid @RequestBody UpdateProjectNameRequest request) {
        renameHandler.handle(new RenameProjectCommand(projectId, request.name()));
        return ApiResponse.ok(null);
    }

    @PutMapping("/{projectId}/goal")
    @RequireRole(Role.MIND)
    @Operation(summary = "修改项目目标（传 null 或空白表示清空）")
    public ApiResponse<Void> changeProjectGoal(@PathVariable UUID projectId,
                                               @Valid @RequestBody UpdateProjectGoalRequest request) {
        changeGoalHandler.handle(new ChangeProjectGoalCommand(projectId, request.goal()));
        return ApiResponse.ok(null);
    }

    @PutMapping("/{projectId}/period")
    @RequireRole(Role.MIND)
    @Operation(summary = "修改项目周期（传 null 或空白表示清空）")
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
