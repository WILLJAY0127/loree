package com.loree.knowledge.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.knowledge.application.service.DepositService;
import com.loree.knowledge.domain.knowledge.KnowledgeId;
import com.loree.knowledge.domain.knowledge.Priority;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/**
 * 任务沉淀 REST 入站适配器（跨 Task 资源路径，委托 {@link DepositService}）。
 *
 * <p>与 {@link KnowledgeController} 中「沉淀类端点暂未实现」的历史注释相对：本 Controller
 * 提供前端可调的 HTTP 入口，与集成测试 {@code DepositFlowIntegrationTest} 编排的语义一致。
 */
@RestController
@Tag(name = "Deposit（任务知识沉淀）", description = "验收通过后登记知识点并关闭沉淀会话")
public class DepositController {

    private final DepositService depositService;

    public DepositController(DepositService depositService) {
        this.depositService = depositService;
    }

    @PostMapping("/api/v1/tasks/{taskId}/deposit/knowledge")
    @RequireRole(Role.MIND)
    @Operation(summary = "在沉淀会话中登记一条知识点",
            description = "要求任务已验收通过且 deposit_session 为 OPEN；请求体与独立创建知识点字段一致（含 projectId）。")
    public ResponseEntity<ApiResponse<CreateKnowledgeResponse>> depositKnowledge(
            @PathVariable UUID taskId,
            @Valid @RequestBody CreateKnowledgeRequest request) {

        KnowledgeId id = depositService.depositKnowledgeForTask(
                taskId,
                request.projectId(),
                request.content(),
                request.tags(),
                Priority.of(request.priority()));

        CreateKnowledgeResponse body = new CreateKnowledgeResponse(id.value());
        URI location = URI.create("/api/v1/knowledge/" + id.value());
        return ResponseEntity
                .created(location)
                .body(ApiResponse.created(body));
    }

    @PostMapping("/api/v1/tasks/{taskId}/deposit/complete")
    @RequireRole(Role.MIND)
    @Operation(summary = "确认沉淀结束",
            description = "关闭 OPEN 会话并发布 DepositCompletedEvent（0 条知识点亦须调用以推进任务至 DONE）。")
    public ApiResponse<Void> completeDeposit(@PathVariable UUID taskId) {
        depositService.completeDeposit(taskId);
        return ApiResponse.ok(null);
    }
}
