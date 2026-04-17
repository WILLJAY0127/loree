package com.loree.shared.cqrs;

/**
 * 查询（Query）标记接口。
 *
 * <p>查询表示只读请求，不改变系统状态。查询应使用不可变类型承载筛选条件与分页参数。
 *
 * @param <R> 查询结果类型
 */
public interface Query<R> {
}
