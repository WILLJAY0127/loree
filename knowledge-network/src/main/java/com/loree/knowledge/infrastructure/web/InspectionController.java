package com.loree.knowledge.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.knowledge.application.command.CompleteInspectionCommand;
import com.loree.knowledge.application.command.CompleteInspectionCommandHandler;
import com.loree.knowledge.application.query.GetInspectionStatusQuery;
import com.loree.knowledge.application.query.GetInspectionStatusQueryHandler;
import com.loree.knowledge.application.query.GetInspectionStep1Query;
import com.loree.knowledge.application.query.GetInspectionStep1QueryHandler;
import com.loree.knowledge.application.query.GetInspectionStep2Query;
import com.loree.knowledge.application.query.GetInspectionStep2QueryHandler;
import com.loree.knowledge.application.query.GetInspectionStep3Query;
import com.loree.knowledge.application.query.GetInspectionStep3QueryHandler;
import com.loree.knowledge.application.query.GetInspectionStep4Query;
import com.loree.knowledge.application.query.GetInspectionStep4QueryHandler;
import com.loree.knowledge.application.query.InspectionStatusView;
import com.loree.knowledge.application.query.InspectionStep1Item;
import com.loree.knowledge.application.query.InspectionStep2Pair;
import com.loree.knowledge.application.query.InspectionStep3Item;
import com.loree.knowledge.application.query.InspectionStep4Summary;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 知识巡检 REST 入站适配器（对齐 API 接口设计文档 §S3.4）。
 *
 * <h3>端点映射（Phase 3 / M2 块 E）</h3>
 * <table border="1">
 *   <tr><th>方法</th><th>路径</th><th>角色</th><th>说明</th></tr>
 *   <tr><td>GET</td><td>/api/v1/inspections/current</td><td>MIND</td><td>本周状态（isCompleted + lastInspectionAt）</td></tr>
 *   <tr><td>GET</td><td>/api/v1/inspections/step1</td><td>MIND</td><td>本周新增知识点</td></tr>
 *   <tr><td>GET</td><td>/api/v1/inspections/step2</td><td>MIND</td><td>共同标签推荐对（排除已关联）</td></tr>
 *   <tr><td>GET</td><td>/api/v1/inspections/step3</td><td>MIND</td><td>孤岛知识点</td></tr>
 *   <tr><td>GET</td><td>/api/v1/inspections/step4</td><td>MIND</td><td>网络健康摘要</td></tr>
 *   <tr><td>POST</td><td>/api/v1/inspections/complete</td><td>MIND</td><td>完成本周巡检（幂等）</td></tr>
 * </table>
 *
 * <h3>角色选择</h3>
 * 全部端点仅 {@link Role#MIND} 可访问——巡检是精神侧的结构整理流程，身体侧不参与。
 *
 * <h3>"周"的定义</h3>
 * 统一由 {@code InspectionWeek} 按 UTC 推算（ISO 周一起点），避免时区歧义。
 * 后续若需支持用户时区，只需在 Handler 注入处替换 {@code Clock}（例如 {@code Clock.system(userZone)}）。
 *
 * <h3>POST /complete 的幂等性</h3>
 * 同一周重复 POST 不会产生新事件：{@code InspectionSession.complete(weekOf)} 比较
 * {@code lastCompletedWeek} 相等则跳过 raiseEvent——响应依然 {@code 200}，调用方无需感知。
 */
@RestController
@RequestMapping("/api/v1/inspections")
@Tag(name = "Inspection（知识巡检）", description = "KnowledgeNetwork BC 的每周巡检 4 步流程")
public class InspectionController {

    private final GetInspectionStatusQueryHandler statusHandler;
    private final GetInspectionStep1QueryHandler step1Handler;
    private final GetInspectionStep2QueryHandler step2Handler;
    private final GetInspectionStep3QueryHandler step3Handler;
    private final GetInspectionStep4QueryHandler step4Handler;
    private final CompleteInspectionCommandHandler completeHandler;

    public InspectionController(GetInspectionStatusQueryHandler statusHandler,
                                GetInspectionStep1QueryHandler step1Handler,
                                GetInspectionStep2QueryHandler step2Handler,
                                GetInspectionStep3QueryHandler step3Handler,
                                GetInspectionStep4QueryHandler step4Handler,
                                CompleteInspectionCommandHandler completeHandler) {
        this.statusHandler = statusHandler;
        this.step1Handler = step1Handler;
        this.step2Handler = step2Handler;
        this.step3Handler = step3Handler;
        this.step4Handler = step4Handler;
        this.completeHandler = completeHandler;
    }

    // -------------------------------------------------------------------- Query

    @GetMapping("/current")
    @RequireRole(Role.MIND)
    @Operation(summary = "获取当前巡检状态", description = "返回本周 ISO 周一日期、是否已完成、最近完成时刻。")
    public ApiResponse<InspectionStatusView> getStatus() {
        return ApiResponse.ok(statusHandler.handle(new GetInspectionStatusQuery()));
    }

    @GetMapping("/step1")
    @RequireRole(Role.MIND)
    @Operation(summary = "Step 1：本周新增知识点",
            description = "活跃知识点中 created_at ≥ 本周一 00:00 UTC 的行，created_at DESC。")
    public ApiResponse<List<InspectionStep1Item>> getStep1() {
        return ApiResponse.ok(step1Handler.handle(new GetInspectionStep1Query()));
    }

    @GetMapping("/step2")
    @RequireRole(Role.MIND)
    @Operation(summary = "Step 2：关联推荐对",
            description = "本周新增知识点与任意活跃知识点的共同标签对；已关联的对在 SQL 侧过滤。")
    public ApiResponse<List<InspectionStep2Pair>> getStep2() {
        return ApiResponse.ok(step2Handler.handle(new GetInspectionStep2Query()));
    }

    @GetMapping("/step3")
    @RequireRole(Role.MIND)
    @Operation(summary = "Step 3：孤岛知识点",
            description = "活跃且 link_count=0 的知识点，按 created_at ASC 排序（最老浮出）。")
    public ApiResponse<List<InspectionStep3Item>> getStep3() {
        return ApiResponse.ok(step3Handler.handle(new GetInspectionStep3Query()));
    }

    @GetMapping("/step4")
    @RequireRole(Role.MIND)
    @Operation(summary = "Step 4：网络健康摘要",
            description = "active/archived/link/orphan 来自投影，week_new_* 按 Query 时计算。")
    public ApiResponse<InspectionStep4Summary> getStep4() {
        return ApiResponse.ok(step4Handler.handle(new GetInspectionStep4Query()));
    }

    // ------------------------------------------------------------------ Command

    @PostMapping("/complete")
    @RequireRole(Role.MIND)
    @Operation(summary = "完成本周巡检",
            description = "同一周重复调用幂等，不会产生额外事件；响应统一 200。")
    public ApiResponse<Void> complete() {
        completeHandler.handle(new CompleteInspectionCommand());
        return ApiResponse.ok(null);
    }
}
