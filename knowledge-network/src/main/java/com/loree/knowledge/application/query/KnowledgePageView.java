package com.loree.knowledge.application.query;

import java.util.List;

/**
 * 分页结果封装（对齐 API 接口设计文档 §S3.3 GET /api/v1/knowledge 的 response 结构）。
 *
 * <p>选择自造简易分页结构而非 Spring Data 的 {@code Page} / {@code PageImpl}，因为：
 * <ul>
 *   <li>Spring Data Commons 并非本项目的直接依赖（JDBC 栈不含 data-jpa）</li>
 *   <li>{@code PageImpl} Jackson 序列化历史上有警告，需要自定义 mixin</li>
 *   <li>字段可控：{@code content} / {@code page} / {@code size} / {@code totalElements}
 *       / {@code totalPages}，与 API 文档完全对齐</li>
 * </ul>
 *
 * @param <T> 单项类型
 */
public record KnowledgePageView<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    /**
     * 由列表 + 分页元数据构造。
     *
     * @param content        当前页的条目（Repository 已按 page/size 切片）
     * @param page           当前页码（0-based）
     * @param size           请求的每页大小
     * @param totalElements  匹配筛选条件的总数（来自 count 查询）
     */
    public static <T> KnowledgePageView<T> of(List<T> content, int page, int size, long totalElements) {
        int totalPages = size <= 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new KnowledgePageView<>(content, page, size, totalElements, totalPages);
    }
}
