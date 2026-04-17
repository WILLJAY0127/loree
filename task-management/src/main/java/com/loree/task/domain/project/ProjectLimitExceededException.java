package com.loree.task.domain.project;

import com.loree.shared.domain.DomainException;

/**
 * 项目数量超过系统上限时抛出。
 *
 * <p>Loree 对 MIND 角色用户限制同时进行中的项目数量（默认 5 个），防止精力分散。
 * 该约束是 <b>跨聚合</b> 的——Project 聚合自身无法感知"当前已存在多少其它 Project"，
 * 因此由 Application 层的命令处理器在创建前查询读模型验证，
 * 违反时抛出本异常。
 *
 * <p>映射错误码：{@code 40901}（HTTP 409 Conflict）。
 */
public class ProjectLimitExceededException extends DomainException {

    private final int limit;
    private final int currentCount;

    public ProjectLimitExceededException(int limit, int currentCount) {
        super("项目数量已达上限 %d（当前 %d），请先删除不再使用的项目".formatted(limit, currentCount));
        this.limit = limit;
        this.currentCount = currentCount;
    }

    public int limit() {
        return limit;
    }

    public int currentCount() {
        return currentCount;
    }
}
