/**
 * 知鹿共享内核（Shared Kernel）。
 *
 * <p>提供所有限界上下文共用的基础构建块，包括：
 * <ul>
 *   <li>{@code domain} —— 聚合根基类、领域事件接口、值对象标记接口、领域异常基类</li>
 *   <li>{@code cqrs} —— Command / Query / CommandHandler / QueryHandler 标记接口</li>
 *   <li>{@code eventsourcing} —— EventStore 端口、乐观锁冲突异常</li>
 *   <li>{@code security} —— 角色枚举、{@literal @RequireRole} 注解、角色上下文 ThreadLocal</li>
 * </ul>
 *
 * <p><b>约束</b>：本模块不得引入任何框架依赖（Spring / JPA / Jackson 等），
 * 仅使用 JDK 标准库，以保证领域核心的纯粹性与可测试性。
 */
package com.loree.shared;
