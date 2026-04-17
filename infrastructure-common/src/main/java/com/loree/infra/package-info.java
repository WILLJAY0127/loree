/**
 * Loree 公共基础设施层（Infrastructure Common）。
 *
 * <p>包含跨 BC 共享的技术实现：PostgreSQL 事件存储（{@code eventsourcing}）、
 * 角色 AOP 切面（{@code security}）、统一 Web 响应与全局异常处理（{@code web}）、
 * Jackson/数据源等配置（{@code config}）。
 *
 * <h3>模块边界</h3>
 * 声明为 {@link org.springframework.modulith.ApplicationModule.Type#OPEN OPEN} 模块：
 * 子包内所有类型（例如 {@code ApiResponse}、{@code ApiError}、{@code ErrorCode}）对其它模块可见。
 * 这是"平台层"而非"业务模块"，需要被上层 Controller/Application 服务自由使用。
 */
@org.springframework.modulith.ApplicationModule(
        displayName = "Infrastructure Common",
        type = org.springframework.modulith.ApplicationModule.Type.OPEN
)
package com.loree.infra;
