package com.loree.task.infrastructure.web;

import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/v1/projects/{projectId}} 请求体（对齐 API 接口设计文档 §S2.1）。
 *
 * <p>三个字段全部可选；{@code null} = 不更新。
 *
 * <h3>语义差异</h3>
 * <ul>
 *   <li>{@code name} —— 项目名不允许为空；空白字符串视同「不更新」（不会触发 rename）</li>
 *   <li>{@code goal} / {@code period} —— 空白字符串视同「清空」，由聚合
 *       {@code ProjectGoal.ofNullable} / {@code ProjectPeriod.ofNullable} 规整为
 *       {@code null}</li>
 * </ul>
 */
public record UpdateProjectRequest(

        @Size(max = 200, message = "项目名称长度不可超过 200 字符")
        String name,

        @Size(max = 500, message = "项目目标长度不可超过 500 字符")
        String goal,

        @Size(max = 100, message = "项目周期长度不可超过 100 字符")
        String period
) {
}
