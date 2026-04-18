package com.loree.task.application.command;

import com.loree.shared.cqrs.Command;

import java.time.Instant;
import java.util.UUID;

/**
 * 创建任务命令。
 *
 * <p>承载 API 边界传入的原始字段，仅做"必填项不为 null"的最浅层前置条件检查；
 * 深度语义校验分散在：
 * <ul>
 *   <li>聚合值对象构造器（{@code TaskTitle} / {@code EstimatedDuration} /
 *       {@code AcceptanceCriteria}）—— 长度 / 取值范围</li>
 *   <li>聚合 {@code Task.create} —— {@code subModule} 规整（trim / 空白归 null / 长度 ≤ 200）</li>
 *   <li>{@code CreateTaskCommandHandler} —— 项目存在性、{@code dueAt > now}</li>
 * </ul>
 *
 * <p>{@code subModule} / {@code dueAt} 允许为 {@code null}（可选字段）。
 */
public record CreateTaskCommand(
        UUID projectId,
        String title,
        int estimatedMinutes,
        String acceptanceCriteria,
        String subModule,
        Instant dueAt
) implements Command {

    public CreateTaskCommand {
        if (projectId == null) {
            throw new IllegalArgumentException("CreateTaskCommand.projectId 不可为 null");
        }
        if (title == null) {
            throw new IllegalArgumentException("CreateTaskCommand.title 不可为 null");
        }
        if (acceptanceCriteria == null) {
            throw new IllegalArgumentException("CreateTaskCommand.acceptanceCriteria 不可为 null");
        }
    }
}
