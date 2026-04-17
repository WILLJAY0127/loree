package com.loree.task.application.command;

import com.loree.shared.cqrs.Command;

import java.util.UUID;

/**
 * Project 聚合修改命令的公共抽象：所有命令都需要定位目标聚合的 ID。
 *
 * <p>{@code CreateProjectCommand} 不继承本接口——创建时尚无项目 ID，由 Handler 生成。
 */
public interface ProjectCommand extends Command {

    UUID projectId();
}
