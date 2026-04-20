package com.loree.knowledge.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommand;
import com.loree.knowledge.application.command.ArchiveKnowledgeCommandHandler;
import com.loree.knowledge.application.command.CreateKnowledgeCommand;
import com.loree.knowledge.application.command.CreateKnowledgeCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgeContentCommand;
import com.loree.knowledge.application.command.EditKnowledgeContentCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgePriorityCommand;
import com.loree.knowledge.application.command.EditKnowledgePriorityCommandHandler;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommand;
import com.loree.knowledge.application.command.EditKnowledgeTagsCommandHandler;
import com.loree.knowledge.application.command.RestoreKnowledgeCommand;
import com.loree.knowledge.application.command.RestoreKnowledgeCommandHandler;
import com.loree.knowledge.application.query.GetKnowledgeDetailQuery;
import com.loree.knowledge.application.query.GetKnowledgeDetailQueryHandler;
import com.loree.knowledge.application.query.GetKnowledgeRecommendationsQuery;
import com.loree.knowledge.application.query.GetKnowledgeRecommendationsQueryHandler;
import com.loree.knowledge.application.query.KnowledgeDetailView;
import com.loree.knowledge.application.query.KnowledgeListItem;
import com.loree.knowledge.application.query.KnowledgePageView;
import com.loree.knowledge.application.query.ListKnowledgeQuery;
import com.loree.knowledge.application.query.ListKnowledgeQueryHandler;
import com.loree.knowledge.application.query.RecommendationItem;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Knowledge 聚合 REST 入站适配器（对齐 API 接口设计文档 §S3.1 / §S3.3）。
 *
 * <h3>端点映射（Phase 3 / M2 块 D1）</h3>
 * <table border="1">
 *   <tr><th>方法</th><th>路径</th><th>角色</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/api/v1/knowledge</td><td>MIND</td><td>独立创建知识点（不关联任务）</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/knowledge/{id}/content</td><td>MIND</td><td>编辑内容</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/knowledge/{id}/tags</td><td>MIND</td><td>替换标签集合</td></tr>
 *   <tr><td>PUT</td><td>/api/v1/knowledge/{id}/priority</td><td>MIND</td><td>调优先级（手动）</td></tr>
 *   <tr><td>POST</td><td>/api/v1/knowledge/{id}/archive</td><td>MIND</td><td>归档（自动断连）</td></tr>
 *   <tr><td>POST</td><td>/api/v1/knowledge/{id}/restore</td><td>MIND</td><td>恢复</td></tr>
 *   <tr><td>GET</td><td>/api/v1/knowledge</td><td>MIND / BODY</td><td>按筛选条件分页查询列表</td></tr>
 *   <tr><td>GET</td><td>/api/v1/knowledge/{id}</td><td>MIND / BODY</td><td>查询详情 + 关联知识点</td></tr>
 *   <tr><td>GET</td><td>/api/v1/knowledge/{id}/recommendations</td><td>MIND</td><td>关联推荐（D3）</td></tr>
 * </table>
 *
 * <h3>为什么用子资源 PUT 而非统一 PATCH</h3>
 * 与 {@code ProjectController} 保持一致：字段级路径更贴 CQRS 命令粒度（EditContent /
 * EditTags / EditPriority 各司其职），OpenAPI 文档书写也更清晰。
 *
 * <h3>状态转移命令返回 200</h3>
 * API 文档 §S3.1 将 archive / restore / 编辑类命令的成功响应统一为 {@code 200 {"code":200}}。
 * 本 Controller 用 {@link ApiResponse#ok(Object) ApiResponse.ok(null)} 返回带时间戳信封。
 *
 * <h3>沉淀 HTTP 入口</h3>
 * 任务侧登记 / 关闭会话见 {@link DepositController}（{@code POST .../deposit/knowledge}、
 * {@code POST .../deposit/complete}），内部仍委托 {@link com.loree.knowledge.application.service.DepositService}。
 * {@code /append} 追加沉淀属于 M3 范畴，待后续 Block 统一处理。
 */
@RestController
@RequestMapping("/api/v1/knowledge")
@Tag(name = "Knowledge（知识网络）", description = "KnowledgeNetwork BC 的知识点聚合对外入口")
public class KnowledgeController {

    private final CreateKnowledgeCommandHandler createHandler;
    private final EditKnowledgeContentCommandHandler editContentHandler;
    private final EditKnowledgeTagsCommandHandler editTagsHandler;
    private final EditKnowledgePriorityCommandHandler editPriorityHandler;
    private final ArchiveKnowledgeCommandHandler archiveHandler;
    private final RestoreKnowledgeCommandHandler restoreHandler;
    private final ListKnowledgeQueryHandler listHandler;
    private final GetKnowledgeDetailQueryHandler detailHandler;
    private final GetKnowledgeRecommendationsQueryHandler recommendationsHandler;

    public KnowledgeController(CreateKnowledgeCommandHandler createHandler,
                               EditKnowledgeContentCommandHandler editContentHandler,
                               EditKnowledgeTagsCommandHandler editTagsHandler,
                               EditKnowledgePriorityCommandHandler editPriorityHandler,
                               ArchiveKnowledgeCommandHandler archiveHandler,
                               RestoreKnowledgeCommandHandler restoreHandler,
                               ListKnowledgeQueryHandler listHandler,
                               GetKnowledgeDetailQueryHandler detailHandler,
                               GetKnowledgeRecommendationsQueryHandler recommendationsHandler) {
        this.createHandler = createHandler;
        this.editContentHandler = editContentHandler;
        this.editTagsHandler = editTagsHandler;
        this.editPriorityHandler = editPriorityHandler;
        this.archiveHandler = archiveHandler;
        this.restoreHandler = restoreHandler;
        this.listHandler = listHandler;
        this.detailHandler = detailHandler;
        this.recommendationsHandler = recommendationsHandler;
    }

    // ------------------------------------------------------------------ Command

    @PostMapping
    @RequireRole(Role.MIND)
    @Operation(summary = "独立创建知识点", description = "不关联任务；成功返回 201 + Location 头指向详情。")
    public ResponseEntity<ApiResponse<CreateKnowledgeResponse>> createKnowledge(
            @Valid @RequestBody CreateKnowledgeRequest request) {

        CreateKnowledgeCommand command = new CreateKnowledgeCommand(
                request.projectId(),
                request.content(),
                request.tags(),
                Priority.of(request.priority())
        );
        KnowledgeId id = createHandler.handle(command);

        CreateKnowledgeResponse body = new CreateKnowledgeResponse(id.value());
        URI location = URI.create("/api/v1/knowledge/" + id.value());
        return ResponseEntity
                .created(location)
                .body(ApiResponse.created(body));
    }

    @PutMapping("/{knowledgeId}/content")
    @RequireRole(Role.MIND)
    @Operation(summary = "编辑知识点内容（ACTIVE 态专属）")
    public ApiResponse<Void> editContent(@PathVariable UUID knowledgeId,
                                         @Valid @RequestBody EditKnowledgeContentRequest request) {
        editContentHandler.handle(new EditKnowledgeContentCommand(knowledgeId, request.content()));
        return ApiResponse.ok(null);
    }

    @PutMapping("/{knowledgeId}/tags")
    @RequireRole(Role.MIND)
    @Operation(summary = "替换知识点标签集合（ACTIVE 态专属，1~3 个标签）")
    public ApiResponse<Void> editTags(@PathVariable UUID knowledgeId,
                                      @Valid @RequestBody EditKnowledgeTagsRequest request) {
        editTagsHandler.handle(new EditKnowledgeTagsCommand(knowledgeId, request.tags()));
        return ApiResponse.ok(null);
    }

    @PutMapping("/{knowledgeId}/priority")
    @RequireRole(Role.MIND)
    @Operation(summary = "手动调整优先级（ACTIVE 态专属）")
    public ApiResponse<Void> editPriority(@PathVariable UUID knowledgeId,
                                          @Valid @RequestBody EditKnowledgePriorityRequest request) {
        editPriorityHandler.handle(
                EditKnowledgePriorityCommand.manual(knowledgeId, Priority.of(request.priority())));
        return ApiResponse.ok(null);
    }

    @PostMapping("/{knowledgeId}/archive")
    @RequireRole(Role.MIND)
    @Operation(summary = "归档知识点（软删除，自动断连所有关联）")
    public ApiResponse<Void> archive(@PathVariable UUID knowledgeId) {
        archiveHandler.handle(new ArchiveKnowledgeCommand(knowledgeId));
        return ApiResponse.ok(null);
    }

    @PostMapping("/{knowledgeId}/restore")
    @RequireRole(Role.MIND)
    @Operation(summary = "恢复归档知识点（不自动重建关联）")
    public ApiResponse<Void> restore(@PathVariable UUID knowledgeId) {
        restoreHandler.handle(new RestoreKnowledgeCommand(knowledgeId));
        return ApiResponse.ok(null);
    }

    // -------------------------------------------------------------------- Query

    @GetMapping
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "分页查询知识点列表",
            description = "支持按 projectId / taskId / priority / tag / isArchived 筛选；默认 isArchived=false。")
    public ApiResponse<KnowledgePageView<KnowledgeListItem>> listKnowledge(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID taskId,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) Boolean isArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        ListKnowledgeQuery query = new ListKnowledgeQuery(
                projectId, taskId, priority, tag, isArchived, page, size);
        return ApiResponse.ok(listHandler.handle(query));
    }

    @GetMapping("/{knowledgeId}")
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "查询知识点详情（含关联知识点列表）")
    public ApiResponse<KnowledgeDetailView> getKnowledgeDetail(@PathVariable UUID knowledgeId) {
        return ApiResponse.ok(detailHandler.handle(new GetKnowledgeDetailQuery(knowledgeId)));
    }

    @GetMapping("/{knowledgeId}/recommendations")
    @RequireRole(Role.MIND)
    @Operation(summary = "查询关联推荐",
            description = "共同标签 > 同项目 > 同任务，排除自身 / 已归档 / 已关联；默认 limit=10（上限 50）。")
    public ApiResponse<List<RecommendationItem>> getRecommendations(
            @PathVariable UUID knowledgeId,
            @RequestParam(defaultValue = "10") int limit) {
        GetKnowledgeRecommendationsQuery query = new GetKnowledgeRecommendationsQuery(knowledgeId, limit);
        return ApiResponse.ok(recommendationsHandler.handle(query));
    }
}
