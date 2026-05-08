package com.loree.task.application.command;

import com.loree.shared.cqrs.Command;

import java.util.Objects;
import java.util.UUID;

/**
 * 更新项目命令（对齐 API 接口设计文档 §S2.1 {@code PUT /api/v1/projects/{id}}）。
 *
 * <h3>语义</h3>
 * <ul>
 *   <li>三个字段全部可选；{@code null} 表示「该字段不更新」</li>
 *   <li>{@code goal} / {@code period} 传空白字符串等价于「清空」（Handler 用
 *       {@code ofNullable} 规整为 {@code null}）</li>
 *   <li>{@code name} 传非空白字符串才会触发重命名；空字符串视为「不更新」而非「清空」
 *       （项目名不允许为空）</li>
 * </ul>
 *
 * <h3>实现</h3>
 * 不直接对应单一聚合方法，由 {@code UpdateProjectCommandHandler} 内部按字段拆成
 * {@link RenameProjectCommand} / {@link ChangeProjectGoalCommand} /
 * {@link ChangeProjectPeriodCommand} 三次调用，复用既有处理器。
 */
public record UpdateProjectCommand(
        UUID projectId,
        String name,
        String goal,
        String period
) implements Command {

    public UpdateProjectCommand {
        Objects.requireNonNull(projectId, "projectId 不可为 null");
    }
}
