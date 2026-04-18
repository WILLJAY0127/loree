package com.loree.knowledge.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommand;
import com.loree.knowledge.application.command.CreateKnowledgeLinkCommandHandler;
import com.loree.knowledge.application.command.RemoveKnowledgeLinkCommand;
import com.loree.knowledge.application.command.RemoveKnowledgeLinkCommandHandler;
import com.loree.knowledge.domain.link.KnowledgeLinkAlreadyRemovedException;
import com.loree.knowledge.domain.link.KnowledgeLinkId;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/**
 * KnowledgeLink 聚合 REST 入站适配器（对齐 API 接口设计文档 §S3.2）。
 *
 * <h3>端点映射（Phase 3 / M2 块 D2）</h3>
 * <table border="1">
 *   <tr><th>方法</th><th>路径</th><th>角色</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/api/v1/knowledge-links</td><td>MIND</td>
 *       <td>创建两个活跃知识点之间的关联；返回 201 + Location 头 + {@code linkId}</td></tr>
 *   <tr><td>DELETE</td><td>/api/v1/knowledge-links/{linkId}</td><td>MIND</td>
 *       <td>删除知识关联；返回 204 No Content；幂等</td></tr>
 * </table>
 *
 * <h3>幂等 DELETE 设计</h3>
 * <ul>
 *   <li>Link 首次删除 → 领域层产生 {@code Removed} 事件 → 返回 204</li>
 *   <li>再次 DELETE 同一 linkId → 领域层抛
 *       {@link KnowledgeLinkAlreadyRemovedException} → Controller 捕获后
 *       仍返回 204（幂等 DELETE 的 REST 标准语义）</li>
 *   <li>linkId 从未存在 → 抛 {@code KnowledgeLinkNotFoundException} → 40405 / 404
 *       （"不存在" 与 "已删除" 语义不同：前者客户端传了错 ID，需提示；
 *       后者是重试 / 并发，对客户端应透明）</li>
 * </ul>
 *
 * <h3>为什么独立 Controller 而不并入 KnowledgeController</h3>
 * URL 空间 {@code /api/v1/knowledge-links} 明显与 {@code /api/v1/knowledge}
 * 并列（对应两个独立聚合）；Swagger 分组、权限复盘、未来引入 Query 端点都会更清晰。
 */
@RestController
@RequestMapping("/api/v1/knowledge-links")
@Tag(name = "KnowledgeLink（知识关联）", description = "知识点之间无向关联的创建 / 删除")
public class KnowledgeLinkController {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeLinkController.class);

    private final CreateKnowledgeLinkCommandHandler createHandler;
    private final RemoveKnowledgeLinkCommandHandler removeHandler;

    public KnowledgeLinkController(CreateKnowledgeLinkCommandHandler createHandler,
                                   RemoveKnowledgeLinkCommandHandler removeHandler) {
        this.createHandler = createHandler;
        this.removeHandler = removeHandler;
    }

    @PostMapping
    @RequireRole(Role.MIND)
    @Operation(summary = "创建知识关联",
            description = "在两个活跃知识点之间建立无向关联。自关联 → 40912；任一端归档 → 40911；"
                    + "端点对已存在关联 → 40910；任一端不存在 → 40403。")
    public ResponseEntity<ApiResponse<CreateKnowledgeLinkResponse>> createLink(
            @Valid @RequestBody CreateKnowledgeLinkRequest request) {

        KnowledgeLinkId id = createHandler.handle(
                new CreateKnowledgeLinkCommand(request.fromId(), request.toId()));

        CreateKnowledgeLinkResponse body = new CreateKnowledgeLinkResponse(id.value());
        URI location = URI.create("/api/v1/knowledge-links/" + id.value());
        return ResponseEntity
                .created(location)
                .body(ApiResponse.created(body));
    }

    @DeleteMapping("/{linkId}")
    @RequireRole(Role.MIND)
    @Operation(summary = "删除知识关联（幂等）",
            description = "软删除；对已删除的 linkId 再次调用仍返回 204；linkId 不存在返回 40405。")
    public ResponseEntity<Void> removeLink(@PathVariable UUID linkId) {
        try {
            removeHandler.handle(new RemoveKnowledgeLinkCommand(linkId));
        } catch (KnowledgeLinkAlreadyRemovedException alreadyRemoved) {
            log.debug("DELETE /knowledge-links/{} → 已被删除，幂等返回 204", linkId);
        }
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
