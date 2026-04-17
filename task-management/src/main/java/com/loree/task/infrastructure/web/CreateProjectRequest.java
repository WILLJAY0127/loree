package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code POST /api/v1/projects} 请求体。
 *
 * <p>字段校验优先走 Jakarta Validation（在 REST 边界拦截非法输入），
 * 内层 Domain VO（{@code ProjectName} / {@code ProjectGoal} / {@code ProjectPeriod}）
 * 构造器是深防御再兜一层。
 *
 * <h3>校验规则（对齐 API 接口设计文档 §S2.1）</h3>
 * <ul>
 *   <li>{@code name} —— 必填、非空白、≤ 200 字符</li>
 *   <li>{@code goal} —— 可选、≤ 500 字符；{@code null} 或空白表示"未设置"</li>
 *   <li>{@code period} —— 可选、≤ 100 字符；{@code null} 或空白表示"未设置"</li>
 * </ul>
 */
public record CreateProjectRequest(

        @NotBlank(message = "项目名称不可为空白")
        @Size(max = 200, message = "项目名称长度不可超过 200 字符")
        String name,

        @Size(max = 500, message = "项目目标长度不可超过 500 字符")
        String goal,

        @Size(max = 100, message = "项目周期长度不可超过 100 字符")
        String period
) {
}
