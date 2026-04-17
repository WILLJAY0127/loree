package com.loree.shared.cqrs;

/**
 * 查询处理器接口。
 *
 * <p>查询处理器只读取 CQRS 读模型投影表，不加载聚合、不触碰 EventStore。
 *
 * @param <Q> 查询类型
 * @param <R> 结果类型
 */
public interface QueryHandler<Q extends Query<R>, R> {

    R handle(Q query);
}
