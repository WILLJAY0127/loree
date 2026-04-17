package com.loree.task.application.command;

import com.loree.shared.cqrs.Command;

/**
 * 创建项目命令。
 *
 * <p>承载 API 边界传入的原始字符串，不在此做深度校验——深度校验交给
 * {@code ProjectName / ProjectGoal / ProjectPeriod} 值对象构造器。
 * 此处仅检查"必填项不为 null"这类最浅层的前置条件。
 *
 * <p>空白 / 空串的 goal、period 允许直接传入，Handler 会用 {@code ofNullable}
 * 规整为 {@code null}，表达"未设置"。
 */
public record CreateProjectCommand(
        String name,
        String goal,
        String period
) implements Command {

    public CreateProjectCommand {
        if (name == null) {
            throw new IllegalArgumentException("CreateProjectCommand.name 不可为 null");
        }
    }
}
