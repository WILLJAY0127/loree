/**
 * 知鹿公共基础设施。
 *
 * <p>所有限界上下文共用的技术适配器：
 * <ul>
 *   <li>{@code eventsourcing} —— PostgresEventStore（EventStore 端口的 PG 实现）</li>
 *   <li>{@code security} —— RoleAuthorizationAspect（AOP 切面）、RoleContextFilter（Servlet 过滤器）</li>
 *   <li>{@code config} —— Jackson、Flyway、全局异常处理器等配置</li>
 * </ul>
 *
 * <p>本模块是唯一被允许引入 Spring / JDBC / Flyway 等框架类型的"基础设施胶水层"，
 * 业务模块（task-management / knowledge-network / review-scheduling）不得跨界依赖本模块的内部实现，
 * 只能使用 shared-kernel 暴露的端口接口。
 */
package com.loree.infra;
