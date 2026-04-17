/**
 * Loree 共享内核（Shared Kernel）。
 *
 * <p>这里放置跨 BC 的通用抽象：基础域原语（{@code domain}）、Event Sourcing 契约
 * （{@code eventsourcing}）、CQRS 契约（{@code cqrs}）、角色/权限契约（{@code security}）。
 *
 * <h3>模块边界</h3>
 * 声明为 {@link org.springframework.modulith.ApplicationModule.Type#OPEN OPEN} 模块：
 * 子包内所有类型对其它模块可见；这些类型本身就是整条架构的公共契约，需要被所有 BC 引用。
 */
@org.springframework.modulith.ApplicationModule(
        displayName = "Shared Kernel",
        type = org.springframework.modulith.ApplicationModule.Type.OPEN
)
package com.loree.shared;
