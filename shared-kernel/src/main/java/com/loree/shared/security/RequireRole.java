package com.loree.shared.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 角色鉴权注解。
 *
 * <p>标注在 Controller 方法上，声明允许访问该方法的角色集合。实际鉴权逻辑由
 * {@code RoleAuthorizationAspect}（位于 {@code infrastructure-common}）通过 AOP 实现。
 *
 * <h3>使用示例</h3>
 * <pre>{@code
 * @PostMapping("/{taskId}/approve")
 * @RequireRole(Role.MIND)                     // 只有精神可以验收
 * public ResponseEntity<Void> approveTask(...) { ... }
 *
 * @PostMapping("/{taskId}/start")
 * @RequireRole(Role.BODY)                     // 只有身体可以执行
 * public ResponseEntity<Void> startTask(...) { ... }
 *
 * @GetMapping
 * @RequireRole({Role.MIND, Role.BODY})        // 双角色都可查询
 * public List<TaskView> list(...) { ... }
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

    /**
     * 允许访问的角色列表，至少一个匹配即通过。
     */
    Role[] value();
}
