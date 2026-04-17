package com.loree.shared.security;

/**
 * 角色枚举。
 *
 * <p>本系统采用「精神 / 身体」双人格模型：
 * <ul>
 *   <li>{@link #MIND} —— 精神：规划、验收、知识沉淀、标签维护、巡检等决策动作</li>
 *   <li>{@link #BODY} —— 身体：执行任务、提交验收、完成复习等执行动作</li>
 * </ul>
 *
 * <p>所有写操作 Controller 必须通过 {@link RequireRole} 注解声明允许的角色。
 */
public enum Role {
    MIND,
    BODY
}
