package com.loree.shared.cqrs;

/**
 * 命令（Command）标记接口。
 *
 * <p>命令表示一个改变系统状态的意图，由用户或外部系统发起。命令应使用不可变类型
 * （推荐 {@code record}）承载所有必要参数。
 *
 * <p>命名规范：动宾结构 + {@code Command} 后缀，例如 {@code CreateTaskCommand}、
 * {@code ApproveTaskCommand}。
 */
public interface Command {
}
