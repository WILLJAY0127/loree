package com.loree.knowledge.application.command;

import com.loree.shared.cqrs.Command;

/**
 * "完成本周巡检"命令。
 *
 * <p>服务器基于 {@link java.time.Clock} 自行推算当前周，客户端不传 {@code weekOf}，
 * 避免前后端时区 / 日期解析差异。命令无字段，仅作为意图的标记。
 */
public record CompleteInspectionCommand() implements Command {
}
