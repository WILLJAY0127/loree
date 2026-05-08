package com.loree.infra.web;

import java.util.List;

/**
 * 通用分页结果信封（对齐 API 接口设计文档 §S1.2）。
 *
 * <p>所有 Query 端点的分页响应统一为：
 * <pre>{@code
 * {
 *   "content": [...],
 *   "page": 0,
 *   "size": 20,
 *   "totalElements": 123,
 *   "totalPages": 7
 * }
 * }</pre>
 *
 * <h3>设计选择</h3>
 * <ul>
 *   <li>不依赖 Spring Data {@code Page} / {@code PageImpl}：JDBC 栈无 data-jpa；
 *       且 {@code PageImpl} 的 Jackson 序列化历史上有警告</li>
 *   <li>字段固定 4 项 + content：与 API 文档一对一，避免 Jackson 误把 Pageable
 *       序列化进 JSON</li>
 * </ul>
 *
 * <p>各 BC 内已存在的同语义类型（如 {@code KnowledgePageView}）保留，便于
 * 模块内独立演进；新模块默认使用本类型。
 *
 * @param <T> 单项 DTO 类型
 */
public record PageView<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    /**
     * 由「当前页内容 + 分页元数据」构造。Repository 已按 page/size 切片。
     *
     * @param content       当前页条目
     * @param page          请求的页码（0-based）
     * @param size          请求的每页大小（&gt; 0）
     * @param totalElements 匹配筛选条件的总条数（来自 count 查询）
     */
    public static <T> PageView<T> of(List<T> content, int page, int size, long totalElements) {
        int totalPages = size <= 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PageView<>(content, page, size, totalElements, totalPages);
    }
}
