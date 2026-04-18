package com.loree.knowledge.infrastructure.web;

import com.loree.infra.web.ApiResponse;
import com.loree.knowledge.application.query.ListTagsQuery;
import com.loree.knowledge.application.query.ListTagsQueryHandler;
import com.loree.knowledge.application.query.TagView;
import com.loree.shared.security.RequireRole;
import com.loree.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 全局标签列表 REST 入站适配器（对齐 API 接口设计文档 §S3.3 GET /api/v1/tags）。
 *
 * <h3>为什么独立于 {@code KnowledgeController}</h3>
 * API 路径 {@code /api/v1/tags} 是顶层资源，不挂在 {@code /api/v1/knowledge} 下；
 * 独立 Controller 让 Swagger 分组与 URL 结构一致，避免把标签塞进 Knowledge 的分组
 * 让前端查阅困惑。KnowledgeNetwork BC 内部依然共享同一 BC 的 {@code tag_view} 读模型。
 *
 * <h3>角色</h3>
 * {@code @ALL}（MIND / BODY 皆可）—— 标签用于创建表单推荐下拉，双侧都会用到；
 * 读模型无状态变更，不需要按角色做差异化响应。
 *
 * <h3>限流与防滥用</h3>
 * {@code limit} 上限 {@value ListTagsQuery#MAX_LIMIT}，由 {@link ListTagsQuery} 构造器校验；
 * 非法值抛 {@link IllegalArgumentException} → {@code GlobalExceptionHandler} 映射为 400。
 */
@RestController
@RequestMapping("/api/v1/tags")
@Tag(name = "Tag（标签云）", description = "KnowledgeNetwork BC 的全局标签词典，用于输入推荐")
public class TagController {

    private final ListTagsQueryHandler handler;

    public TagController(ListTagsQueryHandler handler) {
        this.handler = handler;
    }

    @GetMapping
    @RequireRole({Role.MIND, Role.BODY})
    @Operation(summary = "查询全局标签列表",
            description = "按 usage_count 降序返回；可用 keyword 做前缀模糊匹配（ILIKE，不区分大小写）。")
    public ApiResponse<List<TagView>> listTags(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "20") int limit) {
        ListTagsQuery query = new ListTagsQuery(keyword, limit);
        return ApiResponse.ok(handler.handle(query));
    }
}
